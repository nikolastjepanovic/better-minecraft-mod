<div align="center">

<img src="docs/icon.png" width="96" alt="Better Minecraft Mod icon" />

# Better Minecraft Mod

**A survival economy for Minecraft: sell what you gather, buy what you need, save up for tools that dig 5x5 or cut down a whole tree, build a power grid that mines, farms and defends your base, fly your own helicopter, let drones build a castle, and furnish your house.**

Free and open source · Minecraft Java 26.4.1 and newer · Only needs Fabric Loader

[![Download](https://img.shields.io/github/v/release/nikolastjepanovic/better-minecraft-mod?style=for-the-badge&label=download&color=2ea44f)](https://github.com/nikolastjepanovic/better-minecraft-mod/releases/latest)

[![Downloads](https://img.shields.io/github/downloads/nikolastjepanovic/better-minecraft-mod/total)](https://github.com/nikolastjepanovic/better-minecraft-mod/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![VirusTotal](https://img.shields.io/badge/VirusTotal%201.4.0-no%20detections-2ea44f)](https://www.virustotal.com/gui/file/7f09a49321d98835018bb883c81967294e7678547f65392aace8f6a2bab556f8)
![Minecraft](https://img.shields.io/badge/minecraft-26.4.1%20and%20newer-3C8527)
![Loader](https://img.shields.io/badge/loader-Fabric-DBB69B)

**[Download](#download)** · [Installation](#installation) · [Commands](#commands) · [Super tools](#super-tools) · [Electricity](#electricity) · [Furniture and flags](#furniture-and-flags) · [Homes](#homes-and-the-way-back) · [Economy](#how-the-economy-works) · [Compatibility](#compatibility) · [License](#license)

| `/shop` | Super Tools | `/sell` |
| --- | --- | --- |
| ![The shop](docs/shop.png) | ![The super tools page](docs/tools.png) | ![The sell window](docs/sell.png) |

</div>

---

## Download

**[Download the newest version](https://github.com/nikolastjepanovic/better-minecraft-mod/releases/latest)**. Under *Assets*, click `better-minecraft-mod-x.y.z.jar`. You do not need the "Source code" files.

### Verify your download

Every release lists the **SHA-256** hash of the file in the release notes. VirusTotal scan of version 1.4.0: [no security vendors flagged it](https://www.virustotal.com/gui/file/7f09a49321d98835018bb883c81967294e7678547f65392aace8f6a2bab556f8).

To check the hash yourself, compare it with the one in the release notes. If yours is the same, you have the original file. On Windows, open PowerShell in your download folder:

```powershell
Get-FileHash .\better-minecraft-mod-1.17.0.jar -Algorithm SHA256
```

On Linux: `sha256sum better-minecraft-mod-1.17.0.jar`. On macOS: `shasum -a 256 better-minecraft-mod-1.17.0.jar`

## Installation

You need **Minecraft: Java Edition**. The mod does not work on Bedrock Edition, consoles or phones.

1. **Start Minecraft 26.4.1 once**, then close the game and the launcher.
2. **Install Fabric Loader.** Download the installer from [fabricmc.net](https://fabricmc.net/use/installer/), open it, choose Minecraft 26.4.1 and press **Install**.
3. **Open your Minecraft folder.**
   - Windows: press `Win + R`, type `%APPDATA%\.minecraft` and press Enter
   - macOS: in Finder press `Cmd + Shift + G` and enter `~/Library/Application Support/minecraft`
   - Linux: `~/.minecraft`
4. **Put the jar into the `mods` folder** there. Create the folder if it does not exist. Do not unpack the jar.
5. **Start the launcher**, choose the profile **fabric-loader** next to the Play button, and play.
6. Open a world and type `/shop`. If a window opens, everything works.

Existing worlds are fine, and cheats do not have to be on. Still, make a backup of a world you care about before you add any mod.

**Updating:** delete the old jar from `mods` and put the new one there. Your money and machines stay.

**Older Minecraft versions:** use [version 1.5.1](https://github.com/nikolastjepanovic/better-minecraft-mod/releases/tag/v1.5.1). It works on everything from 1.14 to 26.4.1.

### Which versions work

| Minecraft | Works |
| --- | --- |
| 26.4.1 | Yes |
| Newer than 26.4.1 | The mod tries to load, but may need an update |
| 1.14 to 26.3 | Only [version 1.5.1](https://github.com/nikolastjepanovic/better-minecraft-mod/releases/tag/v1.5.1) |
| 1.13 and older, snapshots | No |

| Also needed | |
| --- | --- |
| Fabric Loader | 0.15.0 or newer |
| Fabric API | Not needed |
| Forge, NeoForge | Not supported |

The mod is made for singleplayer worlds. It has not been tested on multiplayer servers.

### If something does not work

- **`/shop` is an unknown command:** the game was started without Fabric, or the jar is in the wrong folder. Check that the main menu says "Modded" or "Fabric" at the bottom left.
- **The game does not start:** remove your other mods and try again with only this one. If that helps, add them back one by one.
- **Black and purple blocks:** press `F3 + T` to reload the textures.
- **Still stuck?** [Open an issue](https://github.com/nikolastjepanovic/better-minecraft-mod/issues) with your Minecraft version and the file `logs/latest.log` from your Minecraft folder.

## First steps

1. Mine, chop and hunt as always. Type `/sell` and Shift-click what you do not need.
2. Type `/shop` to buy blocks, food and tools with the money.
3. Choose two careers in `/jobs`. They are free, and from then on you are also paid for the work itself, for example for every ore you mine. Do it early.
4. Save about $30,000 for a Water Turbine and a Grid Exporter from the **Electricity** group. They earn money for you day and night. The Handbook ($1,000) explains how every machine has to be placed. The Fuel Generator is cheaper and good for a first machine at home, and electricity from your own coal sells for more than twice as much as the coal itself.
5. From there on it is up to you: super tools, automatic mines and farms, a reactor, or a suit that flies.

## Commands

| Command | What it does |
| --- | --- |
| `/shop` | Opens the shop with its four groups |
| `/shop <words>` or `/search <words>` | Finds everything that is for sale, for example `/search solar` or `/shop oak stairs` |
| `/sell` | Opens a window to sell many items at once |
| `/sell hand` | Sells the stack you are holding |
| `/upgrade` | Buys enchantments for the item you are holding, beyond the normal maximum |
| `/repair` | Repairs the super tool you are holding |
| `/teleporter <x> <z>` | Sends you there, if you stand next to a charged teleporter |
| `/jobs` | Opens your careers and today's three missions |
| `/growth <times>` | Lets baby villagers grow up faster, for example `/growth 10` for 2 minutes instead of 20. `/growth 1` is as usual, 100 the fastest |
| `/loan` | Opens the bank, where you borrow and repay money |
| `/loan borrow <amount> <installments> <days>` | Borrows without the window, for example `/loan borrow 5000 10 7` for ten weekly installments. Without the last numbers it is 5 installments, one every 3 days |
| `/loan repay <amount>` | Repays without the window. `/loan repay all` repays everything |
| `/balance` or `/bal` | Shows your money and your debt |
| `/board` | Hides or shows the board at the right of the screen, with your money, what your power plants make and what selling it earns per second |
| `/history` | Shows what you earned and spent, and when |
| `/stocks` | Opens the stock exchange |
| `/sethome <name>`, `/delhome <name>` | Makes the place where you stand a home, or gives one up |
| `/home <name>`, `/homes` | Brings you to a home, or shows all of them |
| `/back` | Brings you to where you died last |

**In the shop:** left-click buys one, Shift+left-click buys a stack, right-click sells one, Shift+right-click sells all you have. Click an item in your own inventory to look up its price.

**In the sell window:** Shift-click items to move them in, or press the hopper to add everything except your hotbar. The emerald shows the total and completes the sale. Closing the window returns your items.

## Super tools

Black and green tools that are only sold in `/shop`, under **Super Tools**. They have twice the durability of netherite and come with Efficiency V and Unbreaking III.

| | Price | What it does |
| --- | --- | --- |
| Super Axe | $30,000 | Cuts down the whole tree, leaves included |
| Super Shovel | $20,000 / $30,000 / $50,000 / $90,000 | Digs 2x2 / 3x3 / 4x4 / 5x5 |
| Super Pickaxe | $30,000 / $60,000 / $120,000 / $250,000 | Digs 2x2 / 3x3 / 4x4 / 5x5 |

- **Sneak** to break a single block.
- The axe only fells real trees. Log houses, and leaves you placed yourself, stay. Take care if a log house touches the leaves or trunk of a natural tree: then the axe sees one big tree.
- Ores come along when you dig through stone. Harder blocks such as obsidian, and anything with contents, do not.
- **Only `/repair` repairs them.** A full repair costs 10% of what the tool would cost new, including its enchantments. Anvils, crafting and Mending do not work.
- They break when the durability runs out.

## Stronger enchantments

`/upgrade` sells enchantments level by level, for super tools and for ordinary tools, weapons and armor.

| | Highest level | Price |
| --- | --- | --- |
| Efficiency | **XXV** | $6,000 for VI, $191,700 for XXV, $1,125,000 for all levels together |
| Fortune | **VI** | $25,000 up to III, then $75,000, $150,000 and $300,000 |
| Silk Touch | I | $15,000 |
| Mending | I | $20,000 |
| Everything else | normal | $1,000, $4,000, $9,000, $16,000, $25,000 per level (Unbreaking: $1,000, $2,000, $4,000) |

Fortune ends at VI because VII would make it profitable to buy ore, mine it and sell the result.

For comparison: a player who sells the harvest of five good farms every Minecraft day earns about $16,000 an hour.

## Electricity

![The electricity page of the shop](docs/machines.png)

Open `/shop` and choose **Electricity**. You buy a blueprint once, and from then on you build that machine there: a left-click takes your own materials, a right-click pays the shop for all of them. Nothing electric can be made in a crafting table. Energy is measured in E.

| Produces | Blueprint | |
| --- | --- | --- |
| Fuel Generator | $2,500 | 15 E per second. Coal gives 150 E, charcoal 75 E, a coal block 1,350 E. Holds 18 stacks |
| Solar Panel | $12,000 | 10 E per second in daylight, half in rain |
| Wind Turbine | $15,000 | 2 to 12 E per second, more the higher it stands |
| Water Turbine | $15,000 | 4 E per second for every side with flowing water, up to 16 |
| Bioreactor | $20,000 | 30 E per second from crops, leaves and rotten flesh |
| Geothermal Plant | $40,000 | 3 E per second for every lava source in the 3x3 below it, up to 27. The Nether is full of lava |
| Lightning Collector | $80,000 | 100,000 E whenever lightning strikes it in a thunderstorm |
| Nuclear Reactor | $400,000 | 1,000 E per second from Uranium Rods ($40,000 each, for half an hour). Needs water on three sides, or it overheats and **explodes** |

| Stores and carries | Price | |
| --- | --- | --- |
| Small / Medium / Large / Huge Battery | $5,000 / $20,000 / $60,000 / $120,000 (blueprint) | 10,000 / 100,000 / 1,000,000 / 5,000,000 E |
| Power Vault | $250,000 (blueprint) | 21,600,000 E, as much as 40 double chests of portable batteries |
| Mega Vault | $600,000 (blueprint) | 100,000,000 E, the largest battery |
| Battery Station | $25,000 (blueprint) | Charges portable batteries, weapons and suits in the chests beside it and vehicles within 6 blocks, or empties batteries into the network |
| Portable Battery, also Large and Huge | $1,500 / $5,000 / $15,000, ready-made | 10,000 / 50,000 / 250,000 E in your inventory. Fill and empty it in the window of a battery |
| Power Conduit | $25, ready-made | A thin cable. It shines while electricity flows. Machines side by side need none |
| Wireless Hub | $25,000 (blueprint) | Powers everything within 16 blocks, without cables. Hubs reach each other over 64 blocks |
| Dimension Relay | $60,000 (blueprint) | All your relays are connected, at any distance and between dimensions |
| Portable Wireless Link | $5,000, ready-made | Powers one machine of your choice within 16 blocks. Holds 10,000 E, also while you carry it |

| Uses | Blueprint | |
| --- | --- | --- |
| Grid Exporter | $2,500 | Sells electricity at a fixed price |
| Electric Lamp | $100, ready-made | 1 E per second |
| Street Light | $1,500, ready-made | 3 E per second at night. 8 blocks high, with an arm over the street |
| Double Street Light | $2,500, ready-made | 6 E per second at night, with an arm on both sides |
| Park Light | $800, ready-made | 2 E per second at night. 5 blocks high, for paths and gardens |
| Electric Furnace | $8,000 | 20 E per item, five times as fast as a furnace, with the same experience. Collect it in its window |
| Auto Miner | $40,000 | 20 E per second. Every 10 seconds it has a chance to find the ore you chose |
| Laser Drill | $150,000 | 10 E per block. Digs a shaft of 3x3 to 31x31 blocks down to bedrock, into the chests beside it |
| Builder Station | $100,000 | 5 E per block. Drones build whole houses from [blueprints](#builder-drones) |
| Smart Storage | $50,000 | 5 E per second. Makes one sorted store of all chests that touch it or each other |
| Auto Farm | $30,000 | 12 E per second. Sows, grows and harvests the 9x9 field around it |
| Item Magnet | $30,000 | 3 E per second. Puts items within 8 blocks into the chests beside it |
| Repair Station | $60,000 | 10 E per second. Repairs worn items in a chest beside it or on players nearby, but not super tools |
| Defense Turret | $90,000 | 100 E per shot. Shoots monsters it can see within 12 blocks, but not named ones |
| Energy Shield | $250,000 | 50 E per second. Keeps monsters 24 blocks away and stops creepers near it from exploding |
| Radar | $30,000 | 5 E per second. Warns you of monsters within 48 blocks and makes them glow through walls |
| Control Screen | $15,000 | Shows everything in its network and switches it on or off |
| Electric Fence | $150, ready-made | 1 E per second. Hurts everything that touches it, you included |
| Elevator | $20,000 | 10 E per ride. One on every floor, above each other: jump to go up, sneak to go down |
| Teleporter | $150,000 | 1 E per block, stores 500,000 E. You get a remote; right-click it to return to the teleporter, once |

| Weapons | Price | |
| --- | --- | --- |
| Raygun | $150,000 | 12 damage at up to 40 blocks, 200 E per shot, holds 20,000 E |
| Stunner | $50,000 | Freezes the target for five seconds, 100 E per shot, holds 5,000 E |
| Electric Arrows | $400 for 16 | Stun what they hit for five seconds. For any bow or crossbow |

Charge weapons in the window of a battery. Right-click to shoot.

### Builder drones

Place a Builder Station with chests beside it and right-click it to choose a building: a cottage, a villa, a castle or one of four others. A frame shows where it will stand, and you can move, turn and mirror it. The list shows the material it takes. Put it into the chests or buy what is missing with one click, and press **Start**: up to eight drones clear the place and build it, block by block.

- **Copy your own buildings** with the Surveyor ($5,000): right-click two opposite corners, then sneak and right-click to give it a name.
- **Files from the internet** work, too: .nbt, .schem and .litematic. A button in the list opens the folder for them.
- If material or electricity runs out, the drones wait and go on later.

### Power suit

Buy the helmet ($60,000), chestplate ($120,000), leggings ($70,000) and boots ($50,000), and charge the chestplate in the window of a battery. It holds 100,000 E. With all four parts on you can fly (press jump twice), run faster, jump higher and fall without harm. Flying takes 40 E per second, so a full suit flies for about 40 minutes. The whole suit lets through 3.5 times less damage than a full set of netherite, prevents all fall damage even without energy, and never wears out. A single part is as strong as netherite. If the energy runs out in the air, you glide down.

**Repulsor.** With all four parts on, right-click with an empty hand to shoot a beam out of your palm: 10 damage at up to 40 blocks, also while flying. The hand holds 20 shots (6,000 E), apart from the energy for flying. When it is empty, the next click loads a portable battery from your inventory, which takes two seconds; a full one is good for 33 shots. You can also right-click with a portable battery, or charge the hand together with the chestplate. Chests, doors and machines open as always.

**Drone.** $40,000 and ready to use. Stand on the ground and right-click: you see through its camera and fly with W, A, S and D, up with Space, down with Shift, and faster with the sprint key. Your body stays behind with the controller in its hands. Another right-click brings you back to it, from any distance. A full drone (40,000 E) flies for 66 minutes; charge it in the window of a battery, or sneak and right-click to fill it from the portable batteries in your inventory. The drone cannot be hurt, but it cannot fight, dig or pick up anything either. Your body can be attacked: the first hit ends the flight and hurts you, so leave it in a safe place. When the drone runs out of energy, it returns by itself.

### Helicopter and boat

Both are ready to use and only sold on the electricity page. Right-click the ground or the water to place one, right-click it to get in, and hit it a few times to pick it up again. It keeps its energy.

| | Price | Battery | |
| --- | --- | --- | --- |
| Electric Helicopter | $350,000 | 200,000 E, 55 minutes | For two. Up with Space, down with Shift, W and S to fly, A and D to turn, faster with the sprint key |
| Electric Boat | $25,000 | 40,000 E, 66 minutes | For two. Twice as fast as other boats, and slow without energy |

- They take their energy from the portable batteries you carry, when you get in and when they run low. Or park them within 6 blocks of a Battery Station.
- Hold Shift to land the helicopter. You get out once it stands, not in the air.
- If its battery runs out, the helicopter sinks slowly and nobody is hurt.

### Good to know

- **Street lights** go on at night by themselves. They count as one machine: connect the bottom block with conduits, or put a hub near it. Breaking any part gives the whole light back.
- **What it does.** Right-click a machine to see what it makes or uses, how many of the same kind are connected, and what they do together. If a power plant makes nothing, its window says why.
- **Names and switches.** You can also give a machine a name there, or switch it off. The window of a hub lists everything around it, so you can switch it all from one place.
- **Chests.** Furnaces, miners and farms put what they make into a chest next to them. A furnace takes its input from a chest on top.
- **Breaking** a machine keeps its energy in the item. An explosion drops it with half.
- **Fuel.** Generators, bioreactors and reactors also take their fuel from a chest next to them. A hopper that points at a Fuel Generator fills it.
- **Electricity never sleeps.** Power plants, batteries and wireless links keep running wherever you are, in any dimension, and so does everything they power.
- Buying coal to sell the electricity does not pay. Mine it, or grow trees for charcoal.
- If you remove the mod, its blocks and items disappear from the world. Run `/forceload remove all` first in each dimension with machines, so that their chunks can unload.

The blueprint is the expensive part, so the first machine of a kind takes longest to pay for itself. The first Water Turbine with a Grid Exporter needs about 12 hours, and every further one about 5. For Wind Turbines on a mountain it is 14 and 4 hours, for Geothermal Plants 16 and 5, and for Solar Panels 25 and 4. An Auto Miner needs about 16 hours if you do not count its electricity, and an Auto Farm with a Bioreactor 23. A Nuclear Reactor costs about $770,000 with its material and earns about $71,000 an hour after paying for its rods: 11 hours for the first one, and 5 for every further one.

A Grid Exporter shows on its sides what it sells at this moment, and the board at the right adds it all up:

![A Grid Exporter with its screen, and the board](docs/exporter.png)

## Furniture and flags

![A kitchen](docs/kitchen.png)

![Flags in the wind](docs/flags.png)

**Home & Decoration** in `/shop` is a furniture store.

| | |
| --- | --- |
| Living room | Sofas in 16 colors join beside each other and around corners, and you can sit on them. Curtains open and close as a whole. The television has five channels |
| Kitchen | The stove cooks twice as fast as a furnace, sinks fill buckets and bottles, and fridges and wall cabinets hold 54 stacks. The range hood has a light |
| Bathroom | A bathtub that fills with water, a shower, a washbasin, a mirror with a light, and a toilet |
| Paintings | 14 of them, from a small creeper to an alpine lake 4 blocks wide. Each is sold as what it is |
| Flags | All 197 countries, $250 each. They wave in the wind, which slowly turns and gets strong in a storm. Right-click the pole to make it 3 to 18 blocks high |

Tables and wardrobes are sold there, too, in every wood of the game with the look of its planks and logs. Everything but paintings and flags can also be made in a crafting table. The recipe book shows how.

| | |
| --- | --- |
| Dining Table, Coffee Table | Grow together on all sides, to any size |
| Farmhouse Table, Console Table | Get longer with those beside them |
| Round Table, Desk, Nightstand, Kitchen Counter | Stand on their own, or as a row of counters |
| Wardrobe | As much room as a double chest in one block, behind a glass door that shows what is inside. Put them beside and on top of each other for one large wardrobe |

Hoppers work with wardrobes, as with chests. Every block keeps its own things.

## Homes and the way back

- **`/sethome`** makes the place where you stand a home. The first costs $100, more of them $2,500, $7,500, $15,000 and so on, up to nine. What you paid for stays yours: a home you give up can be set somewhere else.
- **`/home`** brings you there after you stood still for three seconds. To the first home it costs $10, to the others $25, and $1 more for every 20 blocks, up to $500.
- **`/back`** brings you to where you died last, once. It costs 10% of what the shop would pay for the things you lost there, at least $100. They wait for you, even in lava.

## Extra inventory

`/shop` sells more inventory slots under **Extra Inventory**: six columns of nine, for $50,000, $100,000, $150,000, $250,000, $400,000 and $600,000. They are to the right of your inventory and of every other window with it.

- What you pick up goes there when the rest is full, and Shift-click uses them as well.
- After a death their contents drop like everything else, but the slots stay yours.
- They need room on the screen. If the recipe book is open or the GUI scale is very large, some columns are hidden until there is room again; what is in them stays safe.
- `/sell` and the shop only look at your normal inventory. In creative mode the extra slots are hidden.
- Take everything out before you remove the mod.

## How the economy works

You start with $100.

- **Almost everything has a price.** That is over 1,500 items in the newest version. Creative-only things such as bedrock and spawn eggs are not traded.
- **Prices follow the recipes.** Raw materials have a set price, and a crafted item costs what its cheapest recipe costs, plus 5%.
- **Selling pays 35% of the buy price,** so trading supports your survival world instead of replacing it. It pays the same however much you sell. Diamond tools, diamond armor and chainmail only bring 5%, because villagers hand them out for a few emeralds.
- **Daily demand.** Three goods, and most things made from them, pay 50% more each day.
- **No money loops.** The price generator follows every recipe from every version and fails if buying, crafting and selling could make a profit.

Damaged items sell for less. Enchantments do not add value, and super tools cannot be sold. Containers with something inside cannot be sold, so you cannot lose their contents by accident. Enchanted books can be sold but not bought.

**Potions** have a page of their own in `/shop`: every one in the game, to drink, to throw, lingering, or as eight tipped arrows. They cost as much as the ingredients to brew a single bottle, so brewing three at a time stays cheaper.

Your balance is stored inside the world folder, in `better-minecraft-mod/economy.properties`. Machines and blueprints are in `electricity.tsv` next to it, and careers and missions in `careers.properties` and `missions.properties`.

### Careers

Choose up to two careers in `/jobs`. A career **pays at once for what you do anyway**: there is no fee, no deadline and nothing to hand in. You can change it whenever you like, and your level waits for you.

| Career | Pays for | Perk |
| --- | --- | --- |
| Miner | Stone and ores, for example $15 for iron and $120 for diamond | Haste with a pickaxe from level 10, Haste II from 30 |
| Hunter | Every monster, from $3 for a slime to $2,500 for a boss | A kill sometimes drops everything twice |
| Farmer | Ripe crops, wood, and bred or tamed animals | A harvest sometimes gives twice as much |
| Fisher | $20 for every catch | Luck while you hold a fishing rod |
| Builder | $0.50 for every building block | Reaches up to 3 blocks further |
| Explorer | New land, biomes, structures and treasure chests, up to $2,000 for a mansion | Runs up to 25% faster |

- **There are 50 levels.** Each one adds 3% to the pay, makes the perk better and brings a bonus of $50 times the level.
- Blocks that you placed yourself do not count as mined, and a block that you break and place again does not count as built.
- Monster farms pay the hunter in full for 40 kills at one place, and a fifth after that until it has been quiet for 10 minutes.
- The farmer is paid in full for 100 births a day, and a fifth after that. A Super Axe earns the full wage for the log you hit and a fifth for the others.
- Blocks that your Builder drones placed do not count as mined either.

### Missions

Every Minecraft day brings three missions: an easy one, a hard one and a deadly one.

| Mission | What happens |
| --- | --- |
| Bounty | Find an outlaw and end the hunt, although the gang disagrees |
| Beast hunt | A giant spider, a troll or an iron giant is out there |
| Dangerous delivery | Carry a parcel through one to three ambushes. If you die, it is lost |
| Treasure map | Follow the clues, beat the cursed guards and dig up the chest |
| Defend the village | Hold out against three to five waves and their chief. Only offered near a village |
| Heist | Take the stolen goods out of a bandit camp and bring them back |

- **They pay** about $1,500, $3,500 or $8,000, and an item on top, such as diamonds, a totem of undying or a netherite ingot.
- **Failing or giving up costs nothing,** and there is no time limit. You can have one mission at a time.
- A bar at the top of the screen shows the way, the health of the boss and how many are left.
- Missions start in the Overworld, and not on Peaceful. What bandits put up for their camp disappears again, and they never replace your blocks.
- A parcel cannot go through the Teleporter, but you may fly with it. The bandits then wait at the destination.

### Loans

`/loan` lends you up to $10,000 at first, and the next loan only after this one is repaid. The window shows what you pay back in total before you borrow.

- **You choose how often you pay:** every Minecraft day (20 minutes), every 3 days, or every 7 days. **And how many times:** 3, 5, 7 or 10. The bank takes the installments from your balance on its own.
- **Short loans cost little, long ones more:** 2%, plus 0.5% for every day the loan runs. For $10,000 that is $350 over 3 days, $950 over 15 days and $3,700 over 70 days.
- **Repaying early saves money.** Installments that have not started yet cost nothing. Paying a whole installment ahead also gives you more time. Only the total counts, not in how many parts you pay it.
- **Every loan you repay raises your limit** by as much as you borrowed: $20,000 after the first $10,000, then $40,000, up to $100,000. You may repay early, as long as the loan ran for 5 minutes and no installment was missed. `/loan` shows what you can borrow next.
- **Heroes can borrow more.** Every finished [mission](#missions) adds $3,000, $6,000 or $9,000 to the limit, depending on its level, up to $400,000. A loan you already have does not change.
- **If you die,** you can put off the next installment in `/loan`, once per loan.
- **If the money is not there on the day, it gets expensive.** The bank takes what you have, adds 10% interest to the whole debt, and does so again with every installment you miss. Half of every sale goes to the bank until you have caught up, including the electricity you sell and what careers and missions pay. That loan does not raise your limit.
- **A bar at the top of the screen counts down** to the next installment. It turns red if you do not have enough money. The clock in `/loan` hides it.
- You also get a warning five minutes before an installment you cannot pay.
- Time only counts while the world is open, and a debt stops growing at $1,000,000.

### Stock exchange

`/stocks` sells shares of nine made-up companies. Prices change every 50 seconds, with charts of the last ten Minecraft days. News move single companies, all of them follow the market a little, and they pay dividends every five days. The bank keeps 1% of every trade.

- **On average shares grow by 0.15% a day,** dividends included. That is slow: buying and selling costs as much as 13 days of it. Whoever trades every day loses almost everything in the long run.
- **Large trades move the price.** Buying 1,000 shares lifts it by 0.5% to 2%, depending on the company, and selling them lowers it again. Every share costs a little more than the one before, so nobody earns anything with their own push. The buttons show the average price and where the price goes.
- **They are a real risk.** In a simulation of 1,000 days, money that was spread over all nine companies, with every dividend put back in, usually came to about twice as much. But every fourth player had less than before, and after 100 days it was still two in five. The window shows how risky each company is.
- **A company can go bankrupt.** Its owners get the last price of their shares, which is about 4% of what they cost at first. The window warns you when a company is close to it.

## Compatibility

- **Loader:** Fabric. Forge and NeoForge are not supported.
- **Versions:** 26.4.1. The mod also tries to load on newer versions, which may or may not work until it is updated.
- **1.5.1 is the last version for Minecraft older than 26.4.1.** It stays available under [Releases](https://github.com/nikolastjepanovic/better-minecraft-mod/releases), but new features come only to 26.4.1 and newer.
- **Items from other mods** are not traded yet.

## Building

You need a JDK 25; Gradle downloads everything else.

```
./gradlew build
```

The finished file is `build/libs/better-minecraft-mod-<version>.jar`. See [CONTRIBUTING.md](CONTRIBUTING.md) for where things are and how to test them.

## License

[MIT](LICENSE)

The pictures of the flags are in the public domain and come from [Flagpedia](https://flagpedia.net).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
