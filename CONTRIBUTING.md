# Contributing

## How one jar covers every version

The source is compiled 16 times, once for each range of Minecraft versions that share the same API. The `universalJar` task packs all 16 results into one jar, and Fabric Loader loads only the one that matches the running game. The ranges are listed in `stonecutter.properties.toml`.

Code that differs between versions is switched by [Stonecutter](https://stonecutter.kikugie.dev) comments:

```java
//? if >=1.17 {
return player.getInventory();
//?} else {
/*return player.inventory;
*///?}
```

Please keep these in `Compat.java` where possible, so the rest of the code stays the same everywhere. Use Java 8 syntax: the oldest builds run on Java 8.

## Where things are

| Path | Content |
| --- | --- |
| `src/main/java/betterminecraft/economy` | Money, prices and markets. No Minecraft classes. |
| `src/main/java/betterminecraft/shop` | Commands and windows |
| `src/main/java/betterminecraft/Compat.java` | Everything that depends on the Minecraft version |
| `src/main/java/betterminecraft/tools` | Super tools and enchantments |
| `src/main/java/betterminecraft/power` | Electricity. Prices and strength of all machines are in `Machine.java`. |
| `src/pack` | Textures and names, as a resource pack that the mod loads by itself |
| `src/playtest` | A test that plays the real game |
| `src/universal` | Metadata and icon of the final jar |
| `tools` | Price generator and version test |

## Testing

| Command | What it checks |
| --- | --- |
| `./gradlew build` | Compiles everything and runs the unit tests |
| `./gradlew :1.16.5:playTest` | Opens that Minecraft version, creates a world, trades, builds machines and tries to cheat. The window stays hidden and leaves your mouse alone. |
| `PLAYTEST_QUICK=1 ./gradlew :1.16.5:playTest` | Only the newest part of it, for trying things out |
| `./gradlew playTest --max-workers=4` | The same for all 16 builds |
| `python tools/test_versions.py <folder>` | Loads the finished jar in all releases and checks every Minecraft method it uses. Downloads several GB into the folder. |

On Windows, keep the project in a folder with a short path. Old Minecraft versions cannot start from very long ones.

## Changing prices

Edit `tools/base_prices.txt`, then run

```
python tools/generate_prices.py <folder with the client jars>
```

`test_versions.py` puts the client jars into `<folder>/clients`. The generator stops with an error if an item has no price or if a profit loop appears, which includes mining bought ore with the best Fortune. Prices of tools and enchantments are in `ToolPrices.java`.

## Supporting a new Minecraft version

1. Run `python tools/test_versions.py <folder> <version>`. If it passes, the newest build already works.
2. If only prices are missing, add them and regenerate.
3. If methods are missing, add the version to `settings.gradle.kts` and `stonecutter.properties.toml`, end the previous range there, and fix the compile errors with Stonecutter comments.

## Releasing

Set `mod.version` in `stonecutter.properties.toml`, update `CHANGELOG.md`, and push a tag such as `v1.0.0`. Then build the jar with `./gradlew build` and attach it to a new release for that tag together with its SHA-256 hash and VirusTotal link (also in the README badge), or start the **Release** workflow on the Actions page and choose the tag there.
