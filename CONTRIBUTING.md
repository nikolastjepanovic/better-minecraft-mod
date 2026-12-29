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
| `src/main/java/betterminecraft/blueprint` | Buildings: the designs, the files they are read from, and their material |
| `src/main/java/betterminecraft/furniture`, `flag` | Furniture, paintings and flags |
| `src/main/resources/betterminecraft/handbook.txt` | The text and drawings of the Handbook. A test fails if a machine is not in it |
| `src/furniture` | Models, names and recipes of furniture. `${wood}`, `${color}` and `${flag}` in a file name stand for all of them |
| `src/pack` | Textures and names, as a resource pack that the mod loads by itself |
| `src/playtest` | A test that plays the real game |
| `tools` | Price generator and version test |

## Testing

| Command | What it checks |
| --- | --- |
| `./gradlew build` | Compiles the mod and runs the unit tests |
| `./gradlew playTest` | Opens the game, creates a world, trades, builds machines and tries to cheat. The window stays hidden and leaves your mouse alone. |
| `PLAYTEST_PART=newest ./gradlew playTest` | Only one part of it: `trade`, `power`, `newest`, `jobs`, `home`, `slots`, `buttons`, `travel`, `vehicles`, `workers`, `house`, `windows`, or one of those below |
| `python tools/test_versions.py <folder>` | Loads the finished jar in 26.4.1 and every newer release and checks every Minecraft method it uses. Downloads the games into the folder. |

These parts try everything in every situation. Each takes two to seven minutes, and the pictures are in `build/playtest/screenshots`:

| Part | What it checks |
| --- | --- |
| `money`, `homes2`, `saves` | Shop, `/sell`, loans, shares, ways home, and every save file: old, broken, or impossible to write |
| `mobs`, `mobs2`, `raids`, `village`, `missions2` | Every kind of mob against every device, careers, missions, trading and raids. `village-delivery` plays only the scene `delivery` |
| `network`, `machines` | Every machine, large networks and their speed. `PLAYTEST_STEP=wind,farm` plays only these steps |
| `elements`, `elements2`, `dimensions` | Every block against fire, lava, water, explosions, pistons and weather, vehicles, the Nether and the End. `PLAYTEST_STEPS=seats,old` plays only these steps |
| `items`, `exploits` | Super tools, blueprints, Builder Station, Laser Drill, and ways to double things. `PLAYTEST_ONLY` plays only the sections it names |

## Simulating the economy

`src/test/java/betterminecraft/simulation` plays 1,000 Minecraft days in seconds, without the game but with the real prices, wages, loans, shares and machines. How much somebody mines or harvests in an hour are assumptions, and stand in `Activity.java`. The classes ending in `Table` in `src/test/java/betterminecraft/strategies` print what investors, day traders, normal players, builders of power plants and cheaters end up with; run their `main` from your editor. `BalanceTest` keeps the most important results.

Run the tables before and after you change a price, a wage or a machine.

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
