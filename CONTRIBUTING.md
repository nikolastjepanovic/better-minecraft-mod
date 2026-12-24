# Contributing

## Which versions

The mod is made for Minecraft 26.4.1 and newer. Version 1.5.1 is the last one for older games; its code is under the tag `v1.5.1`.

Please keep everything that may change with the next Minecraft version in `Compat.java` where possible.

## Where things are

| Path | Content |
| --- | --- |
| `src/main/java/betterminecraft/economy` | Money, prices and markets. No Minecraft classes. |
| `src/main/java/betterminecraft/shop` | Commands and windows |
| `src/main/java/betterminecraft/Compat.java` | Everything that is likely to change with the next Minecraft version |
| `src/main/java/betterminecraft/tools` | Super tools and enchantments |
| `src/main/java/betterminecraft/power` | Electricity. Prices and strength of all machines are in `Machine.java`. |
| `src/pack` | Textures and names, as a resource pack that the mod loads by itself |
| `src/playtest` | A test that plays the real game |
| `tools` | Price generator and version test |

## Testing

| Command | What it checks |
| --- | --- |
| `./gradlew build` | Compiles the mod and runs the unit tests |
| `./gradlew playTest` | Opens the game, creates a world, trades, builds machines and tries to cheat. The window stays hidden and leaves your mouse alone. |
| `PLAYTEST_PART=newest ./gradlew playTest` | Only one part of it: `trade`, `power`, `newest`, `jobs`, `home`, `slots` or `vehicles` |
| `python tools/test_versions.py <folder>` | Loads the finished jar in 26.4.1 and every newer release and checks every Minecraft method it uses. Downloads the games into the folder. |

## Changing prices

Edit `tools/base_prices.txt`, then run

```
python tools/generate_prices.py <folder with the client jars>
```

`test_versions.py` puts the client jars into `<folder>/clients`. The generator stops with an error if an item has no price or if a profit loop appears, which includes mining bought ore with the best Fortune. Prices of tools and enchantments are in `ToolPrices.java`.

## Supporting a new Minecraft version

1. Run `python tools/test_versions.py <folder> <version>`. If it passes, the mod already works.
2. If only prices are missing, add them and regenerate.
3. If methods are missing, change `minecraft_version` and `minecraft_range` in `gradle.properties` and fix the compile errors.

## Releasing

Set `mod_version` in `gradle.properties`, update `CHANGELOG.md`, and push a tag such as `v1.0.0`. Then build the jar with `./gradlew build` and attach it to a new release for that tag together with its SHA-256 hash and VirusTotal link (also in the README badge), or start the **Release** workflow on the Actions page and choose the tag there.
