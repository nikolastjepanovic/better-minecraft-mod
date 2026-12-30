# Changelog

## 1.17.0

- **Stock exchange:** buying many shares now lifts their price, and selling many lowers it. The buttons show the average price for each share and where the price goes, and the chart shows it at once
- **Charging in the window of a battery** takes from all connected batteries, not only from that one. Emptying a portable battery fills all of them, too
- **Shares that you already have** are paid back when you open the world: all that you paid for them, with the fees, or what they are worth if that is more. Then everybody starts again under the new rules

## 1.16.0

- **Bigger batteries:** the Huge Battery stores 5,000,000 E and the Mega Vault 100,000,000 E
- **Bigger portable batteries:** the Large one carries 50,000 E and the Huge one 250,000 E

## 1.15.1

- **Fuel Generator:** makes 15 E per second instead of 10, and gets half as much more out of its fuel: coal gives 150 E, charcoal 75 E, a coal block 1,350 E. Coal that is already in your generators counts, too

## 1.15.0

- **Fuel Generator:** holds 18 stacks of coal instead of 100 pieces. One button puts in all the coal you carry, and you can take it out again. The window shows how long the fuel lasts, and coal that is still inside drops when you break the generator
- **Hoppers** that point at a Fuel Generator fill it as long as there is room, not only when it has run out
- **Power plants show what their own kind earns,** such as all your solar panels together, and below it what the whole network earns

## 1.14.0

Everything in the mod was tried out in every situation we could think of, and more than 70 mistakes are corrected. The economy was played through for 1,000 Minecraft days in a simulation, by investors, builders of power plants, normal players and cheaters, and is balanced anew. Your money, shares, loans and machines stay as they are.

**Loans**

- **Every loan you repay raises your limit by as much as you borrowed,** also when you repay it early. Before, only installments that fell due counted, and only by half. A loan has to run for 5 minutes, and no installment may be missed
- **Missions raise it three times as much:** by $3,000, $6,000 or $9,000
- **Loans you repaid before this version count too,** as far as `/history` goes back
- `/loan` shows how much you can borrow when the loan of now is repaid

**Economy**

- **Stock Exchange:** when a company goes bankrupt, its owners get the last price instead of nothing. `/stocks` counts the dividends you got, shows the risk of every company, and warns of a bankruptcy
- **Nuclear Reactor:** a Uranium Rod costs $40,000 instead of $3,500, and a reactor takes more diamonds and some netherite. It paid for itself in 4 hours and then earned more than twice as much as the best player. Now it takes 11 hours, and one reactor earns a little more than the best player. Rods you have keep working
- **Wind Turbine, Water Turbine and Geothermal Plant** take more material. Further ones paid for themselves in 2 hours, now in about 5
- **Auto Farm** uses 12 E per second instead of 20
- **Selling:** diamond tools, diamond armor and chainmail bring 5% of their price, because villagers sell them for emeralds. Wart blocks, packed ice, sniffer eggs, armadillo scutes and ender pearls are cheaper, because farms make any number of them
- **Farmer:** the first 100 births a day are paid in full, and a fifth after that. Of a tree felled by a Super Axe, the first log is paid in full and the others with a fifth
- **Miner:** ores that you or your Builder drones placed are never paid
- Poplar logs, cinnabar and sulfur pay like other wood and stone, and a job that is worth several levels pays the bonus of each

**Nothing gets lost**

- Save files that are empty, cut off or damaged are left alone and reported, instead of being replaced by new ones
- Goods in the `/sell` window are no longer lost when you die or leave the game
- Laser Drill and Builder Station lose nothing when a chest beside them is broken, and machines no longer put items into bookshelves, where they disappeared
- Things that a window gives back go to your extra slots before they fall on the ground
- Wardrobes, cabinets, fridges, stoves, paintings, helicopters and boats keep the name you gave them on an anvil

**Missions, travel and mobs**

- Turning the game to Peaceful during a mission no longer crashes it. The mission ends instead
- `/home` and `/teleporter` no longer put you down on torches or vines, and `/teleporter` uses the teleporter with the most energy
- Raygun, stunner and repulsor do not hit the horse you ride
- Hoglins, zoglins and piglin brutes also attack your body while you fly the drone, and a drone no longer flies into the exit portal of the End
- No ambush while you fly over it in a helicopter

**Machines and building**

- Rain, snow and lightning no longer go through machines and furniture, in existing worlds as well
- Broken or huge blueprint files are refused instead of stopping the game
- The Builder Station no longer walls in players and animals, and the villa can be finished
- Generators no longer burn fuel for a machine that needs more than there is, and Defense Turrets no longer waste energy on monsters that stand still
- Full furnaces, miners and farms go on once there is room
- Solar panels, wind turbines and lightning collectors say why they make nothing in the Nether and the End
- Water below a street light is no longer deleted in the morning
- The super axe takes the whole hat of huge fungi, and super tools respect the world border and the protected spawn
- Large networks with many wireless links are faster, and so is selling many things at once

## 1.13.1

- **The search of the shop finds everything:** machines, vehicles, the suit, furniture, paintings, flags and super tools too, and you buy them right there. `/search <words>` does the same as `/shop <words>`
- **Machines without collecting materials:** when you have the blueprint, a right-click pays the shop for all materials and builds the machine at once. A left-click takes your own materials as before
- **A clearer start page:** `/shop` shows four groups, Blocks & Materials, Tools & Equipment, Home & Decoration, and Electricity. Their pages are inside
- **A board at the right of the screen** shows your money, what your power plants make, and how many dollars a second you get for it. `/board` hides it
- **Screens on the Grid Exporter** show what it sells at this moment, in E and in dollars
- **The window of a power plant or Grid Exporter** says how many dollars a second the electricity earns

## 1.13.0

- **The shop is sorted anew.** Every row of `/shop` has one subject: blocks and materials, tools and equipment, home and decoration, electricity, and today's demand. Electricity has seven pages, from power plants to the suit
- **The Handbook** ($1,000) explains every machine on 120 pages with drawings: what it does, and how it has to be placed to work. Click a line in its contents to go there
- **Laser Drill** ($150,000) digs a shaft from 3x3 to 31x31 blocks straight down to bedrock and puts everything into the chests beside it
- **Builder Station** ($100,000): up to eight drones build whole houses from blueprints, block by block, from the material in the chests beside it. There are seven designs, from a cottage to a castle. It also builds .nbt, .schem and .litematic files
- **Surveyor** ($5,000) copies any building of your world into a blueprint
- **Smart Storage** ($50,000) makes one sorted store of all chests that touch each other, with one window for all of it
- **Stock Exchange** with `/stocks`: shares of nine companies, with charts, news, dividends and bankruptcies
- **Homes:** `/sethome`, `/home`, `/homes` and `/delhome`. The first costs $100, and there are up to nine
- **`/back`** brings you to where you died, for 10% of what the things you lost there are worth
- **Furniture store:** sofas that join around corners, curtains, a television with five channels, a kitchen with stove, sink, fridge, cabinets and range hood, and a bathroom with bathtub, shower, washbasin, mirror and toilet. Almost all of it does something
- **14 paintings,** each sold as what it is
- **Flags of all 197 countries** that wave in the wind, and more in a storm. Right-click the pole to make it up to 18 blocks high
- **The window of a machine is about its kind:** what this one makes or uses, how many of the same kind are connected, and what they do together. It also names what is wrong, such as still water beside a Water Turbine. Totals of the whole network are on the Control Screen
- **Conduits shine and pulse** while electricity flows through them, and are dark otherwise
- The furniture for the crafting table is also sold ready-made

## 1.12.2

- **The recipe book opens again.** Since 1.10.0, its button did nothing in the inventory, at crafting tables and at furnaces. The text field of the anvil did not react to clicks either

## 1.12.1

- **The Electric Furnace gives experience,** as much as a normal furnace. You get it when you take something out or break the furnace. If it fills a chest, click the bottle in its window
- **Loans:** after repaying a lot ahead, `/loan` and the countdown named less than the bank took on the day. Now it is the same amount. `/loan` also says how much gives you more time: only the total counts, not the number of payments

## 1.12.0

- **Careers and missions** replace the 700 jobs in `/jobs`, with their fees, deadlines and paydays
- **Six careers:** miner, hunter, farmer, fisher, builder and explorer. Choose two, and you are paid at once for what you do anyway. There are 50 levels with better pay and a perk for each career, such as faster digging or double drops
- **Six kinds of missions,** three new ones every Minecraft day: hunt an outlaw or a giant beast, carry a parcel through ambushes, follow a treasure map, defend a village, or rob a bandit camp. They pay money and an item, and failing costs nothing
- **`/growth 10`** lets baby villagers grow up in 2 minutes instead of 20. Any number from 1 to 100 works, in all your worlds. It stays as usual until you change it
- Finished missions raise your loan limit. What you could borrow for finished jobs stays
- Wages from old jobs that were still held back are paid out when you open your world. Jobs that were under way are gone

## 1.11.0

- **`/history`** shows where your money came from and where it went: every purchase, sale, job, payday and loan installment, with the time and what was left afterwards. It is also in `/shop`
- It keeps the last 450 entries, and can show only what you got or only what you spent. It starts empty: what happened before this version was not written down
- **The shop always pays the same,** however much you sell. Until now, prices fell the more you sold of one material, and took days to recover. This also makes large farms, miners and power plants worth more
- **The power suit is 3.5 times as strong as netherite** when you wear all four parts, and there is no fall damage in it, even without energy

## 1.10.0

- **Street lights** on the electricity page: a tall one with one or two arms, and a lower one for parks. They go on at night and take electricity
- **Electric Helicopter** ($350,000) for two and **Electric Boat** ($25,000), twice as fast as other boats. Charge them with portable batteries or beside a Battery Station
- **Furniture** in every wood, made in a crafting table: dining, farmhouse, coffee, round and console tables, desks, nightstands and kitchen counters
- **Wardrobes** hold as much as a double chest per block, show what is inside through the glass, and become one large piece beside and on top of each other
- **Extra inventory:** up to 54 more slots for your inventory in `/shop`, from $50,000 for the first nine
- Battery Stations also charge vehicles that stand within 6 blocks
- Fixed a crash when a crop broke while the Auto Farm was harvesting beside it, for example because it had too little light

## 1.9.0

- **Jobs** with `/jobs`: more than 700 of them in nine types: hunting, mining, farming, supplies, courier, exploring, travelling, building and challenges
- Choose a type and get three new offers every Minecraft day. No job comes back before you have seen all others of its type
- An entry fee gets you the job. Finish it and the fee comes back with the pay; fail and only the fee is lost
- Half of the pay comes at once, the other half every seven Minecraft days, with a bonus of up to 30% for many jobs
- Goods for a job cannot be bought in the shop, and always cost more there than the job pays
- Good workers can borrow more: up to $400,000 on top of the old limit
- Loans can be repaid every day, every 3 days or every week right after payday. Short loans cost little, long ones more, and repaying early saves money. The window shows the total before you borrow
- After a death, one installment per loan can be put off
- A loan that is open already keeps its old terms

## 1.8.0

- **Drone**, $40,000 on the electricity page of the shop: right-click and you are the drone, with its camera, battery and speed on the screen. Your body stays where it is and looks at the controller
- A full drone flies for 66 minutes. Charge it at a battery, or sneak and right-click to put portable batteries in
- All potions are in the shop, also as splash and lingering potions and as tipped arrows. The price follows from the ingredients
- Potions have a page of their own in `/shop`, and `/shop swiftness` finds them

## 1.7.0

- The power suit shoots: right-click with an empty hand fires a beam out of the palm. 10 damage at up to 40 blocks
- The hand holds 20 shots and has a charge of its own, so shooting does not shorten the flight
- An empty hand loads a portable battery from the inventory by itself. Or right-click with the battery, or charge the suit at a battery or Battery Station
- The arm of the suit shows in first person

## 1.6.1

- Machines that run on batteries or on a wireless link keep working wherever you are, like those connected to a power plant

## 1.6.0

- Only for Minecraft 26.4.1 and newer. 1.5.1 stays available for older versions
- The jar is much smaller, because it no longer contains 16 builds

## 1.5.1

- A bar at the top of the screen counts down to the next loan installment and warns you if money is missing
- Paying an installment ahead moves the countdown to the one after it
- The clock in `/loan` counts down as well, and hides or shows the bar

## 1.5.0

- Bank loans with `/loan`: up to $10,000 at first, repaid in 3, 5, 7 or 10 daily installments
- Loans repaid on time raise the limit, up to $100,000
- Missing an installment costs 10% interest on the whole debt every day, and half of every sale goes to the bank

## 1.4.0

- Bioreactor, Geothermal Plant, Lightning Collector and Nuclear Reactor
- Everything connected to a power plant keeps running wherever you are, in any dimension
- Dimension Relay, which connects networks at any distance and between dimensions
- Power Vault for 21,600,000 E, and a Battery Station that charges or empties batteries in chests
- Energy Shield, Radar and Control Screen
- A power suit that flies
- Generators take fuel from a chest beside them

## 1.3.0

- Auto Farm, Item Magnet, Repair Station, Defense Turret, Electric Fence and Elevator
- Raygun, Stunner and Electric Arrows
- Cheaper Fuel Generator, Grid Exporter and Auto Miner, because they took too long to pay for themselves

## 1.2.0

- Electricity: generators, batteries, conduits, lamps, an electric furnace, an auto miner and a Grid Exporter that sells power
- Blueprints in `/shop`: buy once, then build from materials
- Wireless Hub for everything around it, and a Portable Wireless Link for one machine
- Machines can be named and switched on and off
- Teleporter with a remote that brings you back, and `/teleporter <x> <z>`

## 1.1.0

- Super tools in `/shop`: an axe that cuts down whole trees, and shovels and pickaxes that dig 2x2 to 5x5
- `/upgrade` sells enchantments, with Efficiency up to XXV and Fortune up to VI
- `/repair` repairs super tools for up to 10% of their price
- Flint is cheaper, because buying gravel and digging it with Fortune made a profit

## 1.0.0

First release.

- `/shop` with 12 categories, search, buying and selling
- `/sell` window with Shift-click, "Add everything" and a total before you confirm
- `/sell hand` and `/balance`
- Prices for almost every item, derived from the vanilla recipes
- Markets that react to what you sell, and three daily demands
- One jar for Minecraft 1.14 to 26.4.1 on Fabric
