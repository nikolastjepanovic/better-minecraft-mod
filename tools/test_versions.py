#!/usr/bin/env python3
"""Tests the finished universal jar against real Minecraft releases, without opening a window.

usage: python test_versions.py <work folder> [version ...]     (default: every release since 1.14)

For each version this downloads the official client and Fabric Loader into the work folder, then
  1. starts the game's production launcher with the jar in the mods folder and runs SelfTest, and
  2. checks that every Minecraft class, method and field used by the mod exists in that version.
Set JAVA_25 and JAVA_17 to JDK folders, or have both "java" 25+ on the path.
"""
import collections
import concurrent.futures as cf
import glob
import io
import json
import os
import platform
import re
import shutil
import struct
import subprocess
import sys
import threading
import time
import urllib.request
import zipfile

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
FABRIC = "https://meta.fabricmc.net/v2/versions/loader"
OLDEST = "2019-04-23"  # 1.14, the first version with Fabric
OS = {"Windows": "windows", "Darwin": "osx"}.get(platform.system(), "linux")
# Creative-only and technical items. Anything else without a price is a mistake.
UNTRADED = re.compile(
    r"air|barrier|bedrock|light|jigsaw|structure_(block|void)|.*command_block.*|debug_stick|knowledge_book|.*_spawn_egg|spawner"
    r"|trial_spawner|vault|end_portal_frame|budding_amethyst|reinforced_deepslate|petrified_oak_slab|player_head|infested_.*"
    r"|farmland|dirt_path|grass_path|chorus_plant|test_block|test_instance_block")


def retry(action):
    for attempt in range(4):
        try:
            return action()
        except OSError:
            if attempt == 3:
                raise
            time.sleep(2 ** attempt)


def get_json(url):
    def read():
        with urllib.request.urlopen(url, timeout=60) as r:
            return json.load(r)
    return retry(read)


LOCKS = collections.defaultdict(threading.Lock)


def fetch(url, path):
    with LOCKS[path]:  # versions share libraries
        if not os.path.exists(path):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            retry(lambda: urllib.request.urlretrieve(url, path + ".part"))
            os.replace(path + ".part", path)
    return path


def allowed(library):
    result = "rules" not in library
    for rule in library.get("rules", ()):
        if rule.get("os", {}).get("name", OS) == OS and "arch" not in rule.get("os", {}):
            result = rule["action"] == "allow"
    return result


# --- 1. run the game

def launch(version, work, jar, loader):
    game = os.path.join(work, "run", version["id"])
    shutil.rmtree(game, ignore_errors=True)
    mods = os.path.join(game, "mods")
    os.makedirs(mods)
    shutil.copy(jar, mods)
    with zipfile.ZipFile(os.path.join(mods, "selftest.jar"), "w") as z:
        z.writestr("fabric.mod.json", json.dumps({
            "schemaVersion": 1, "id": "selftest", "version": "1",
            "entrypoints": {"preLaunch": ["betterminecraft.SelfTest"]}}))

    info = get_json(version["url"])
    client = fetch(info["downloads"]["client"]["url"], os.path.join(work, "clients", version["id"] + ".jar"))
    path = {}
    for lib in info["libraries"]:
        artifact = lib.get("downloads", {}).get("artifact")
        if artifact and allowed(lib):
            path[":".join(lib["name"].split(":")[:2] + lib["name"].split(":")[3:])] = fetch(
                artifact["url"], os.path.join(work, "libraries", artifact["path"]))
    for lib in get_json(f"{FABRIC}/{version['id']}/{loader}/profile/json")["libraries"]:
        group, name, ver = lib["name"].split(":")
        rel = f"{group.replace('.', '/')}/{name}/{ver}/{name}-{ver}.jar"
        path[f"{group}:{name}"] = fetch(lib["url"].rstrip("/") + "/" + rel, os.path.join(work, "libraries", rel))

    needs = info.get("javaVersion", {}).get("majorVersion", 8)
    home = os.environ.get("JAVA_17" if needs <= 17 else "JAVA_25")
    java = os.path.join(home, "bin", "java") if home else "java"
    args = [java, "-Xmx1G", "-cp", os.pathsep.join([*path.values(), client]),
            "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "--gameDir", game, "--version", version["id"], "--accessToken", "0"]
    run = subprocess.run(args, cwd=game, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=180)
    with open(os.path.join(game, "output.txt"), "w", encoding="utf-8") as f:
        f.write(run.stdout + run.stderr)
    remapped = glob.glob(os.path.join(game, ".fabric", "remappedJars", "**", "*intermediary*.jar"), recursive=True)
    return run.stdout + run.stderr, remapped[0] if remapped else client


# --- 2. check references

class ClassFile:
    """Just enough of a class file parser to see members and references."""

    def __init__(self, data):
        d = io.BytesIO(data)
        u2 = lambda: struct.unpack(">H", d.read(2))[0]
        u4 = lambda: struct.unpack(">I", d.read(4))[0]
        d.read(8)
        cp = [None] * u2()
        i = 1
        while i < len(cp):
            t = d.read(1)[0]
            if t == 1:
                cp[i] = d.read(u2()).decode("utf-8", "replace")
            elif t in (3, 4, 17, 18):
                cp[i] = (t, u4())
            elif t in (5, 6):
                cp[i] = (t, d.read(8))
                i += 1
            elif t in (7, 8, 16, 19, 20):
                cp[i] = (t, u2())
            elif t in (9, 10, 11, 12):
                cp[i] = (t, u2(), u2())
            elif t == 15:
                cp[i] = (t, d.read(1)[0], u2())
            else:
                raise ValueError(f"constant type {t}")
            i += 1
        name = lambda n: cp[cp[n][1]]
        d.read(2)
        self.name = name(u2())
        parent = u2()
        self.parents = ([name(parent)] if parent else []) + [name(u2()) for _ in range(u2())]
        self.members = set()
        for _ in range(2):
            for _ in range(u2()):
                d.read(2)
                self.members.add((cp[u2()], cp[u2()]))
                for _ in range(u2()):
                    d.read(2)
                    d.read(u4())
        self.classes = {cp[c[1]] for c in cp if isinstance(c, tuple) and c[0] == 7}
        self.refs = {(name(c[1]), cp[cp[c[2]][1]], cp[cp[c[2]][2]]) for c in cp if isinstance(c, tuple) and c[0] in (9, 10, 11)}


# RepairItemRecipe was added in 1.14.3. Its mixin is skipped before that.
OPTIONAL = {(v, "class net/minecraft/class_4317") for v in ("1.14", "1.14.1", "1.14.2")}


def check_references(own_jar, game_jar):
    own = {}
    for n in own_jar.namelist():
        if n.endswith(".class"):
            c = ClassFile(own_jar.read(n))
            own[c.name] = c
    cache = {}
    with zipfile.ZipFile(game_jar) as game:
        def find(name):
            if name in own:
                return own[name]
            if name not in cache:
                try:
                    cache[name] = ClassFile(game.read(name + ".class"))
                except KeyError:
                    cache[name] = None
            return cache[name]

        def has(owner, member):
            c = find(owner)
            if c is None:
                # Library and JDK classes are not checked; Object's methods exist everywhere.
                return owner != "java/lang/Object" and not owner.startswith("net/minecraft/") or member[0] in (
                    "getClass", "equals", "hashCode", "toString", "<init>")
            return member in c.members or any(has(p, member) for p in c.parents)

        problems, checked = set(), 0
        for c in own.values():
            for name in c.classes:
                if name.startswith("net/minecraft/") and find(name) is None:
                    problems.add(f"class {name}")
            for owner, *member in c.refs:
                if owner.startswith(("net/minecraft/", "betterminecraft/")):
                    checked += 1
                    if not has(owner, tuple(member)):
                        problems.add(f"{owner}.{member[0]}{member[1]} (used by {c.name.split('/')[-1]})")
            if c.name.endswith("Menu"):  # these must really override, or clicks would move icons around
                for member in c.members:
                    if re.fullmatch(r"method_\d+|clicked|quickMoveStack|removed", member[0]):
                        checked += 1
                        if not any(has(p, member) for p in c.parents if p != "java/lang/Object"):
                            problems.add(f"{c.name}.{member[0]}{member[1]} overrides nothing")
        return checked, problems


# --- both

def test(version, work, jar, loader):
    try:
        out, game_jar = launch(version, work, jar, loader)
    except Exception as e:
        return version["id"], [f"{type(e).__name__}: {e}"], ""
    problems = []
    if "SELFTEST OK" not in out:
        problems.append("self-test failed, see run/" + version["id"] + "/output.txt")
    chosen = re.search(r"better-minecraft-mod-mc([\d-]+) ", out)
    if not chosen:
        return version["id"], problems + ["Fabric loaded none of the nested builds"], ""
    build = chosen[1].replace("-", ".")
    with zipfile.ZipFile(jar) as z:
        nested = next(n for n in z.namelist() if f"-mc{build}-" in n)
        checked, missing = check_references(zipfile.ZipFile(io.BytesIO(z.read(nested))), game_jar)
    problems += sorted("missing: " + m for m in missing if (version["id"], m) not in OPTIONAL)
    untraded = re.search(r"SELFTEST UNTRADED(.*)", out)
    problems += ["no price: " + i for i in (untraded[1].split() if untraded else []) if not UNTRADED.fullmatch(i)]
    priced = re.search(r"SELFTEST PRICED (\d+)", out)
    return version["id"], problems, f"build {build}, {priced[1] if priced else '?'} items priced, {checked} references"


def main():
    work, wanted = os.path.abspath(sys.argv[1]), sys.argv[2:]
    jar = max(glob.glob(os.path.join(ROOT, "build", "libs", "better-minecraft-mod-*.jar")), key=os.path.getmtime)
    versions = [v for v in get_json(MANIFEST)["versions"] if v["type"] == "release" and v["releaseTime"][:10] >= OLDEST]
    if wanted:
        versions = [v for v in versions if v["id"] in wanted]
    loader = next(v["version"] for v in get_json(FABRIC) if v["stable"])
    print(f"Testing {os.path.basename(jar)} with Fabric Loader {loader} on {len(versions)} versions")
    failed = 0
    with cf.ThreadPoolExecutor(int(os.environ.get("TEST_JOBS", "4"))) as pool:
        for name, problems, summary in pool.map(lambda v: test(v, work, jar, loader), versions):
            failed += bool(problems)
            print(f"{'FAIL' if problems else 'ok  '} {name:8} {summary}", *("       " + p for p in problems), sep="\n" if problems else "", flush=True)
    print(f"{len(versions) - failed} of {len(versions)} versions passed")
    sys.exit(bool(failed))


if __name__ == "__main__":
    main()
