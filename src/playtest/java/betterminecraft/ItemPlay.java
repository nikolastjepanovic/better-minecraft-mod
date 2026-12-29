package betterminecraft;

import betterminecraft.blueprint.Blueprint;
import betterminecraft.blueprint.Designs;
import betterminecraft.blueprint.Library;
import betterminecraft.blueprint.Materials;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import betterminecraft.economy.ToolPrices;
import betterminecraft.furniture.Furniture;
import betterminecraft.inventory.ExtraSlots;
import betterminecraft.power.Builder;
import betterminecraft.power.Device;
import betterminecraft.power.Drill;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Potions;
import betterminecraft.tools.Enchants;
import betterminecraft.tools.SuperTool;
import betterminecraft.vehicle.ElectricVehicle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Tools, enchantments, potions, extra slots, furniture with contents and recipes (part items), and every way to get something for nothing (part exploits). */
final class ItemPlay extends MorePlay {
    private final List<String> failures = new ArrayList<>();
    private Random random = new Random(26);

    @Override
    void play(String part) throws Exception {
        boolean all = part.equals("all");
        if (all || part.equals("items")) {
            floorAbove(70, 24);
            section("digging", this::digging);
            section("digging near other things", this::diggingAround);
            section("trees", this::trees);
            section("repairs", this::repairs);
            section("upgrades", this::upgrades);
            section("potions", this::potionsWork);
            section("windows with extra slots", this::windows);
            section("size of the windows", this::scales);
            section("extra slots", this::moreSlots);
            section("wardrobes", this::wardrobes);
            section("corners of wardrobes", this::corners);
            section("recipes", this::recipes);
            section("building far away", this::buildingFarAway);
            section("damaged settings", () -> damaged(false));
            section("damaged contents", () -> damaged(true));
            deleteFiles();
        }
        if (all || part.equals("exploits")) {
            floorAbove(70, 24);
            section("what blocks are made of", this::materials);
            section("builder", this::builderMixture);
            section("builder in trouble", this::builderTrouble);
            section("builder at special places", this::builderPlaces);
            section("designs", this::builderDesigns);
            section("surveyor", this::surveyor);
            section("drills", this::drills);
            section("speed of the drill, leaving and coming back", this::leaving);
            section("storages", this::storages);
            section("money", this::money);
            section("all windows", this::allWindows);
            section("machines", this::machines);
            section("weapons and suit", this::weapons);
            section("closing windows", this::closing);
            deleteFiles();
        }
        noFailures();
    }

    // --- helpers

    interface Section {
        void run() throws Exception;
    }

    /** One part that goes wrong does not hide the others. */
    private void section(String name, Section work) {
        String only = System.getenv("PLAYTEST_ONLY"); // names with commas, to look at a few of them
        if (only != null && !List.of(only.split(",")).contains(name)) {
            return;
        }
        long start = System.nanoTime();
        int before = failures.size();
        try {
            tidy();
            work.run();
        } catch (Throwable e) {
            e.printStackTrace(System.out);
            expect(false, name + " stopped: " + e);
        }
        try {
            close();
            onServer(() -> {
                player().setGameMode(GameType.SURVIVAL);
                clean();
                return null;
            });
        } catch (Throwable e) {
            expect(false, name + " did not clean up: " + e);
        }
        System.out.println("PLAYTEST-ITEMS " + name + ": " + (failures.size() == before ? "good" : failures.size() - before + " wrong") + ", " + (System.nanoTime() - start) / 1_000_000 + " ms");
    }

    private void revive() throws Exception {
        onClient(() -> {
            client.player.respawn();
            client.gui.setScreen(null);
            return null;
        });
        waitFor("a new life", 20, () -> client.player.isAlive() && onServer(() -> player().isAlive()));
        onServer(() -> {
            Compat.teleport(player(), client.getSingleplayerServer().overworld(), lab.getX() + 4.5, lab.getY(), lab.getZ() + 4.5);
            return null;
        });
    }

    /** Nothing is left of the last section, wherever the player is now, and the grid knows it. */
    private void tidy() throws Exception {
        if (!onServer(() -> player().isAlive())) {
            expect(false, "the player has died in the last section");
            revive();
        }
        onServer(() -> {
            Compat.teleport(player(), client.getSingleplayerServer().overworld(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        waitFor("the way back", 30, () -> onServer(() -> level().isPositionEntityTicking(lab)));
        onServer(() -> {
            for (BlockPos pos : containers()) {
                ((Container) level().getBlockEntity(pos)).clearContent();
                set(pos, Blocks.AIR.defaultBlockState());
            }
            for (Device device : devices()) {
                device.in.clear();
                device.out.clear();
                set(device.pos, Blocks.AIR.defaultBlockState());
            }
            clean();
            return null;
        });
        waitFor("the grid to forget the machines", 20, () -> onServer(() -> devices().isEmpty()));
        onServer(() -> {
            clean();
            return null;
        });
    }

    private boolean expect(boolean good, String what) {
        if (!good) {
            System.out.println("PLAYTEST-ITEMS WRONG " + what);
            failures.add(what);
        }
        return good;
    }

    private static void note(String text) {
        System.out.println("PLAYTEST-ITEMS " + text);
    }

    private void noFailures() {
        check(failures.isEmpty(), failures.size() + " wrong: " + String.join(" | ", failures));
    }

    private ServerLevel level() {
        return (ServerLevel) Compat.level(player());
    }

    /** A platform in the sky, with the chunks around it. */
    private void floorAbove(int up, int size) throws Exception {
        platform(up, -size, size, -size, size, Blocks.SMOOTH_STONE);
        console("time set noon");
        console("gamerule minecraft:spawn_mobs false");
        console("weather clear 1000000");
    }

    private void fill(BlockPos from, BlockPos to, BlockState state) {
        BlockPos.betweenClosed(from, to).forEach(pos -> set(pos.immutable(), state));
    }

    /** Takes everything off the platform, and everything out of the player. */
    private void clean() {
        fill(lab.offset(-12, 0, -12), lab.offset(12, 20, 12), Blocks.AIR.defaultBlockState());
        fill(lab.offset(-24, -1, -24), lab.offset(24, -1, 24), Blocks.SMOOTH_STONE.defaultBlockState());
        entities(net.minecraft.world.entity.animal.chicken.Chicken.class).forEach(net.minecraft.world.entity.Entity::discard); // they lay eggs
        entities(ItemEntity.class).forEach(ItemEntity::discard);
        player().getInventory().clearContent();
        ExtraSlots.of(player()).clearContent();
        player().setPos(lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
    }

    private <T extends net.minecraft.world.entity.Entity> List<T> entities(Class<T> type) {
        return level().getEntitiesOfClass(type, new AABB(lab).inflate(60));
    }

    /** What lies around, by item. */
    private Map<Item, Integer> loot(boolean take) {
        Map<Item, Integer> all = new HashMap<>();
        for (ItemEntity entity : level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(25).expandTowards(0, 40, 0))) { // giant trees are higher
            if (entity.isAlive()) {
                all.merge(entity.getItem().getItem(), entity.getItem().getCount(), Integer::sum);
                if (take) {
                    entity.discard();
                }
            }
        }
        return all;
    }

    private void hand(ItemStack stack) {
        player().getInventory().setItem(player().getInventory().getSelectedSlot(), stack);
    }

    /** Places the eyes two blocks in front of one side of a block and looks at it. */
    private void lookAt(BlockPos pos, Direction side) {
        double x = pos.getX() + 0.5 + side.getStepX() * 2.5;
        double y = pos.getY() + 0.5 + side.getStepY() * 2.5;
        double z = pos.getZ() + 0.5 + side.getStepZ() * 2.5;
        player().setPos(x, y - player().getEyeHeight(), z);
        float yaw = side == Direction.NORTH ? 0 : side == Direction.SOUTH ? 180 : side == Direction.WEST ? -90 : side == Direction.EAST ? 90 : 0;
        player().setYRot(yaw);
        player().setYHeadRot(yaw);
        player().setXRot(side == Direction.UP ? 90 : side == Direction.DOWN ? -90 : 0);
        player().yRotO = yaw;
        player().xRotO = player().getXRot();
        player().yHeadRotO = yaw;
        player().setOldPosAndRot();
    }

    private ItemStack tool(SuperTool.Kind kind, int size) {
        return new SuperTool(kind, size).create(player());
    }

    // --- 5.01

    private void digging() throws Exception {
        for (SuperTool.Kind kind : new SuperTool.Kind[] {SuperTool.Kind.PICKAXE, SuperTool.Kind.SHOVEL}) {
            Block block = kind == SuperTool.Kind.PICKAXE ? Blocks.STONE : Blocks.DIRT;
            Item drop = kind == SuperTool.Kind.PICKAXE ? Items.COBBLESTONE : Items.DIRT;
            for (int size = SuperTool.MIN_SIZE; size <= SuperTool.MAX_SIZE; size++) {
                for (Direction side : Direction.values()) {
                    int wanted = size;
                    onServer(() -> {
                        BlockPos middle = lab.offset(0, 8, 0);
                        BlockPos low = middle.offset(-4, -4, -4);
                        BlockPos high = middle.offset(4, 4, 4);
                        fill(low, high, block.defaultBlockState());
                        BlockPos hit = middle.relative(side, 4);
                        hand(tool(kind, wanted));
                        lookAt(hit, side);
                        String what = kind.key + " " + wanted + " on the side " + side;
                        expect(player().gameMode.destroyBlock(hit), what + " digs");
                        int gone = 0;
                        int lowest = 99;
                        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
                            if (isAir(pos)) {
                                gone++;
                                lowest = Math.min(lowest, pos.getY() - hit.getY());
                                expect(side.getAxis().choose(pos.getX() - hit.getX(), pos.getY() - hit.getY(), pos.getZ() - hit.getZ()) == 0, what + ": " + pos.subtract(hit) + " is behind");
                            }
                        }
                        expect(gone == wanted * wanted, what + " digs " + gone);
                        expect(side.getAxis() == Direction.Axis.Y || lowest == -1, what + " begins " + lowest + " below");
                        Map<Item, Integer> loot = loot(true);
                        expect(loot.equals(Map.of(drop, wanted * wanted)), what + " drops " + loot);
                        // Sneaking
                        player().setShiftKeyDown(true);
                        BlockPos other = middle.relative(side.getOpposite(), 4);
                        lookAt(other, side.getOpposite());
                        player().gameMode.destroyBlock(other);
                        player().setShiftKeyDown(false);
                        expect(loot(true).equals(Map.of(drop, 1)), what + " takes one while sneaking");
                        fill(low, high, Blocks.AIR.defaultBlockState());
                        return null;
                    });
                }
            }
        }
    }

    /** A plate of stone five blocks wide with other things in it, and the player above. */
    private Map<BlockPos, BlockState> plate(Block block, Object... others) {
        Map<BlockPos, BlockState> placed = new HashMap<>();
        BlockPos middle = lab.offset(0, 3, 0);
        fill(middle.offset(-3, 0, -3), middle.offset(3, 0, 3), block.defaultBlockState());
        int i = 0;
        for (Object other : others) {
            BlockPos pos = middle.offset(i % 5 - 2, 0, i / 5 - 2);
            if (pos.equals(middle)) {
                i++;
                pos = pos.east();
            }
            i++;
            BlockState state = other instanceof Block b ? b.defaultBlockState() : (BlockState) other;
            set(pos, state);
            placed.put(pos, state);
        }
        lookAt(middle, Direction.UP);
        return placed;
    }

    private void diggingAround() throws Exception {
        BlockPos middle = lab.offset(0, 3, 0);
        // What stays, and what comes along
        onServer(() -> {
            hand(tool(SuperTool.Kind.PICKAXE, 5));
            Map<BlockPos, BlockState> placed = plate(Blocks.STONE, Blocks.BEDROCK, Blocks.OBSIDIAN, Blocks.CHEST, Blocks.SPAWNER, Blocks.REINFORCED_DEEPSLATE, Blocks.BARRIER,
                Blocks.END_PORTAL_FRAME, Blocks.ENDER_CHEST, Blocks.FURNACE, Blocks.OAK_PLANKS, Blocks.DIRT, Blocks.CRYING_OBSIDIAN, Blocks.WATER, Blocks.ANCIENT_DEBRIS);
            chest(middle.offset(0, 0, -2)).setItem(3, new ItemStack(Items.DIAMOND, 9));
            player().gameMode.destroyBlock(middle);
            placed.forEach((pos, state) -> expect(level().getBlockState(pos).getBlock() == state.getBlock(), "a pickaxe leaves " + state));
            expect(chest(middle.offset(0, 0, -2)).getItem(3).getCount() == 9, "and what is in a chest");
            Map<Item, Integer> loot = loot(true);
            expect(loot.equals(Map.of(Items.COBBLESTONE, 25 - placed.size())), "only the stone drops: " + loot);
            return null;
        });
        onServer(() -> {
            clean();
            hand(tool(SuperTool.Kind.PICKAXE, 5));
            BlockState stairs = Blocks.STONE_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
            plate(Blocks.STONE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.COAL_ORE, stairs, Blocks.INFESTED_STONE, Blocks.NETHERRACK, Blocks.BRICKS, Blocks.RAIL);
            player().gameMode.destroyBlock(middle);
            Map<Item, Integer> loot = loot(true);
            expect(loot.getOrDefault(Items.DIAMOND, 0) == 1 && loot.getOrDefault(Items.COAL, 0) == 1 && loot.getOrDefault(Items.STONE_STAIRS, 0) == 1
                && loot.getOrDefault(Items.BRICKS, 0) == 1 && loot.getOrDefault(Items.NETHERRACK, 0) == 1, "ores and other stone come along: " + loot);
            List<net.minecraft.world.entity.monster.Silverfish> fish = entities(net.minecraft.world.entity.monster.Silverfish.class);
            expect(fish.size() == 1, "an infested stone in the area sets one silverfish free, not " + fish.size());
            fish.forEach(net.minecraft.world.entity.Entity::discard);
            return null;
        });
        // Machines, street lights and furniture
        pause(300);
        onServer(() -> {
            clean();
            fill(middle.offset(-3, -1, -3), middle.offset(3, -1, 3), Blocks.STONE.defaultBlockState());
            fill(middle.offset(-3, 0, -3), middle.offset(3, 0, 3), Blocks.STONE.defaultBlockState());
            return null;
        });
        BlockPos battery = place(Machine.SMALL_BATTERY, 1, 3, 0, 1000);
        BlockPos wardrobe = middle.west();
        BlockPos stove = middle.north();
        BlockPos toilet = middle.south();
        onServer(() -> {
            set(wardrobe, Furniture.block("oak", Furniture.Kind.WARDROBE).defaultBlockState());
            chest(wardrobe).setItem(0, new ItemStack(Items.EMERALD, 5));
            set(stove, Furniture.home().get("stove").defaultBlockState());
            set(toilet, Furniture.home().get("toilet").defaultBlockState());
            hand(tool(SuperTool.Kind.PICKAXE, 3));
            lookAt(middle, Direction.UP);
            player().gameMode.destroyBlock(middle);
            return null;
        });
        pause(1500);
        onServer(() -> {
            expect(!isAir(battery) && device(battery) != null, "a machine in the area stays");
            expect(!isAir(wardrobe) && chest(wardrobe).getItem(0).getCount() == 5, "a wardrobe in the area stays");
            expect(!isAir(stove), "a stove in the area stays");
            note("a toilet in the area " + (isAir(toilet) ? "comes along" : "stays"));
            expect(!isAir(toilet) || items().containsKey(Furniture.home().get("toilet").asItem()), "furniture that comes along is not lost: " + items()); // the player may have it by now
            set(battery, Blocks.AIR.defaultBlockState());
            loot(true);
            return null;
        });
        streetLightInTheWay();
        // Silk touch and fortune
        onServer(() -> {
            clean();
            ItemStack silk = tool(SuperTool.Kind.PICKAXE, 5);
            Enchants.set(player(), silk, "silk_touch", 1);
            hand(silk);
            plate(Blocks.STONE);
            player().gameMode.destroyBlock(middle);
            Map<Item, Integer> loot = loot(true);
            expect(loot.equals(Map.of(Items.STONE, 25)), "silk touch works for the whole area: " + loot);
            ItemStack fortune = tool(SuperTool.Kind.PICKAXE, 5);
            Enchants.set(player(), fortune, "fortune", ToolPrices.MAX_FORTUNE);
            hand(fortune);
            plate(Blocks.COAL_ORE);
            player().gameMode.destroyBlock(middle);
            loot = loot(true);
            expect(loot.getOrDefault(Items.COAL, 0) > 60, "fortune works for the whole area: " + loot);
            return null;
        });
        // The shovel
        onServer(() -> {
            clean();
            hand(tool(SuperTool.Kind.SHOVEL, 5));
            plate(Blocks.SAND, Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL, Blocks.STONE, Blocks.SCULK, Blocks.CLAY, Blocks.GRASS_BLOCK, Blocks.SNOW_BLOCK);
            fill(middle.offset(-3, -1, -3), middle.offset(3, -1, 3), Blocks.STONE.defaultBlockState());
            player().gameMode.destroyBlock(middle);
            expect(!isAir(middle.offset(-2, 0, -2)) && !isAir(middle.offset(-1, 0, -2)), "a shovel leaves suspicious sand and gravel");
            expect(!isAir(middle.offset(0, 0, -2)) && !isAir(middle.offset(1, 0, -2)), "and stone and sculk");
            Map<Item, Integer> loot = loot(true);
            expect(loot.equals(Map.of(Items.SAND, 18, Items.CLAY_BALL, 4, Items.DIRT, 1, Items.SNOWBALL, 4)), "a shovel digs " + loot);
            return null;
        });
        durability(middle);
        borders(middle);
    }

    private void streetLightInTheWay() throws Exception {
        Machine[] lights = java.util.Arrays.stream(Machine.values()).filter(Machine::isStreetLight).toArray(Machine[]::new);
        BlockPos foot = place(lights[0], 2, 0, 0, 500);
        pause(300);
        onServer(() -> {
            BlockPos pole = foot.above(1);
            fill(lab.offset(-1, 0, 0), lab.offset(1, 3, 0), Blocks.STONE.defaultBlockState());
            boolean there = !isAir(pole);
            hand(tool(SuperTool.Kind.PICKAXE, 3));
            lookAt(lab.offset(1, 1, 0), Direction.SOUTH);
            player().gameMode.destroyBlock(lab.offset(1, 1, 0));
            expect(there && !isAir(pole) && !isAir(foot), "a street light in the area stays like every other machine");
            return null;
        });
        pause(1200);
        onServer(() -> {
            set(foot, Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1200);
    }

    /** The last bit of durability, without unbreaking so that it is certain. */
    private void durability(BlockPos middle) throws Exception {
        onServer(() -> {
            for (int left = 1; left <= 6; left++) {
                clean();
                ItemStack stack = tool(SuperTool.Kind.PICKAXE, 5);
                stack.set(DataComponents.ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                stack.setDamageValue(stack.getMaxDamage() - left);
                hand(stack);
                plate(Blocks.STONE);
                player().gameMode.destroyBlock(middle);
                int stone = loot(true).getOrDefault(Items.COBBLESTONE, 0);
                ItemStack now = held();
                expect(left == 1 ? now.isEmpty() && stone == 1 : !now.isEmpty() && stone == 25 && now.getDamageValue() < now.getMaxDamage() && now.getDamageValue() > now.getMaxDamage() - left,
                    "with " + left + " left it digs " + stone + " and has " + now + " " + now.getDamageValue() + " of " + now.getMaxDamage());
            }
            // Creative takes nothing and drops nothing
            clean();
            player().setGameMode(GameType.CREATIVE);
            hand(tool(SuperTool.Kind.PICKAXE, 5));
            plate(Blocks.STONE);
            player().gameMode.destroyBlock(middle);
            expect(held().getDamageValue() == 0 && loot(true).isEmpty() && isAir(middle.east()), "in creative mode it digs for free");
            player().setGameMode(GameType.ADVENTURE);
            hand(tool(SuperTool.Kind.PICKAXE, 5));
            plate(Blocks.STONE);
            player().gameMode.destroyBlock(middle);
            expect(!isAir(middle) && !isAir(middle.east()), "in adventure mode it digs nothing");
            player().setGameMode(GameType.SURVIVAL);
            return null;
        });
    }

    private void borders(BlockPos middle) throws Exception {
        onServer(() -> {
            clean();
            net.minecraft.world.level.border.WorldBorder border = level().getWorldBorder();
            double x = border.getCenterX();
            double z = border.getCenterZ();
            double size = border.getSize();
            border.setCenter(lab.getX() + 500, lab.getZ());
            border.setSize(1000);
            hand(tool(SuperTool.Kind.PICKAXE, 5));
            plate(Blocks.STONE);
            expect(level().mayInteract(player(), middle) && !level().mayInteract(player(), middle.west()), "the border is beside the middle");
            player().gameMode.destroyBlock(middle);
            expect(isAir(middle.east()) && isAir(middle), "inside of the world border it digs");
            expect(!isAir(middle.west()) && !isAir(middle.west(2)), "but not beyond it, where a hand cannot dig either");
            border.setCenter(x, z);
            border.setSize(size);
            loot(true);
            return null;
        });
    }

    // --- 5.02

    private record Wood(String feature, Block log, Block ground) {
    }

    private void trees() throws Exception {
        List<Wood> woods = List.of(new Wood("oak", Blocks.OAK_LOG, Blocks.DIRT), new Wood("fancy_oak", Blocks.OAK_LOG, Blocks.DIRT), new Wood("birch", Blocks.BIRCH_LOG, Blocks.DIRT),
            new Wood("spruce", Blocks.SPRUCE_LOG, Blocks.DIRT), new Wood("mega_spruce", Blocks.SPRUCE_LOG, Blocks.DIRT), new Wood("jungle_tree", Blocks.JUNGLE_LOG, Blocks.DIRT),
            new Wood("mega_jungle_tree", Blocks.JUNGLE_LOG, Blocks.DIRT), new Wood("acacia", Blocks.ACACIA_LOG, Blocks.DIRT), new Wood("dark_oak", Blocks.DARK_OAK_LOG, Blocks.DIRT),
            new Wood("pale_oak", Blocks.PALE_OAK_LOG, Blocks.DIRT), new Wood("cherry", Blocks.CHERRY_LOG, Blocks.DIRT), new Wood("mangrove", Blocks.MANGROVE_LOG, Blocks.DIRT),
            new Wood("tall_mangrove", Blocks.MANGROVE_LOG, Blocks.DIRT), new Wood("azalea_tree", Blocks.OAK_LOG, Blocks.DIRT), new Wood("swamp_oak", Blocks.OAK_LOG, Blocks.DIRT),
            new Wood("crimson_fungus_planted", Blocks.CRIMSON_STEM, Blocks.CRIMSON_NYLIUM), new Wood("warped_fungus_planted", Blocks.WARPED_STEM, Blocks.WARPED_NYLIUM));
        for (Wood wood : woods) {
            boolean grown = false;
            for (int attempt = 0; attempt < 12 && !grown; attempt++) {
                onServer(() -> {
                    fill(lab.offset(-14, 0, -14), lab.offset(14, 45, 14), Blocks.AIR.defaultBlockState());
                    fill(lab.offset(-14, -1, -14), lab.offset(14, -1, 14), wood.ground.defaultBlockState());
                    player().setPos(lab.getX() + 16, lab.getY(), lab.getZ() + 16);
                    return null;
                });
                console("place feature minecraft:" + wood.feature + " " + lab.getX() + " " + lab.getY() + " " + lab.getZ());
                grown = onServer(() -> !find(wood.log).isEmpty());
            }
            if (!expect(grown, wood.feature + " grows")) {
                continue;
            }
            onServer(() -> {
                List<BlockPos> logs = find(wood.log);
                int leaves = foliage();
                BlockPos start = logs.get(0); // the lowest
                ItemStack axe = tool(SuperTool.Kind.AXE, 1);
                hand(axe);
                lookAt(start, Direction.SOUTH);
                long begin = System.nanoTime();
                player().gameMode.destroyBlock(start);
                long took = (System.nanoTime() - begin) / 1000;
                int logsLeft = find(wood.log).size();
                int leavesLeft = foliage();
                int dropped = loot(true).getOrDefault(wood.log.asItem(), 0);
                note("tree " + wood.feature + ": " + logs.size() + " logs, " + leaves + " leaves, left " + logsLeft + " and " + leavesLeft + ", dropped " + dropped + ", wear " + held().getDamageValue()
                    + ", " + took / 1000.0 + " ms");
                expect(logsLeft == 0, wood.feature + " leaves " + logsLeft + " of " + logs.size() + " logs");
                expect(dropped == logs.size(), wood.feature + " drops " + dropped + " of " + logs.size() + " logs");
                if (!expect(leavesLeft <= leaves / 10, wood.feature + " leaves " + leavesLeft + " of " + leaves + " leaves")) {
                    StringBuilder where = new StringBuilder();
                    for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-14, 0, -14), lab.offset(14, 45, 14))) {
                        where.append(isAir(pos) ? "" : pos.subtract(lab).toShortString() + " " + Compat.id(level().getBlockState(pos).getBlock()) + "; ");
                    }
                    note("trunk " + logs.stream().map(pos -> pos.subtract(lab).toShortString()).toList() + ", left " + where);
                }
                return null;
            });
        }
        treesWithOthers();
    }

    private List<BlockPos> find(Block block) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-14, 0, -14), lab.offset(14, 45, 14))) {
            if (level().getBlockState(pos).getBlock() == block) {
                found.add(pos.immutable());
            }
        }
        found.sort(java.util.Comparator.comparingInt(BlockPos::getY));
        return found;
    }

    private int foliage() {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-14, 0, -14), lab.offset(14, 45, 14))) {
            BlockState state = level().getBlockState(pos);
            count += state.getBlock() instanceof LeavesBlock || state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.WARPED_WART_BLOCK) || state.is(Blocks.SHROOMLIGHT) ? 1 : 0;
        }
        return count;
    }

    /** A trunk of oak with a round crown. */
    private void tree(BlockPos root, int height, int thick) {
        fill(root.offset(-2, height - 2, -2), root.offset(1 + thick, height + 1, 1 + thick), Blocks.OAK_LEAVES.defaultBlockState());
        fill(root, root.offset(thick - 1, height - 1, thick - 1), Blocks.OAK_LOG.defaultBlockState());
    }

    private void treesWithOthers() throws Exception {
        onServer(() -> {
            clean();
            fill(lab.offset(-14, 0, -14), lab.offset(14, 45, 14), Blocks.AIR.defaultBlockState());
            // A trunk of 2 x 2 with a beehive, vines and cocoa on it
            tree(lab, 6, 2);
            set(lab.offset(-1, 2, 0), Blocks.BEE_NEST.defaultBlockState());
            set(lab.offset(2, 2, 0), Blocks.VINE.defaultBlockState().setValue(BlockStateProperties.WEST, true));
            hand(tool(SuperTool.Kind.AXE, 1));
            lookAt(lab, Direction.SOUTH);
            player().gameMode.destroyBlock(lab);
            expect(find(Blocks.OAK_LOG).isEmpty(), "a trunk of 2 x 2 falls as one");
            expect(!isAir(lab.offset(-1, 2, 0)), "the bees keep their nest");
            loot(true);
            // Sneaking, and an ordinary axe
            clean();
            tree(lab, 6, 1);
            hand(tool(SuperTool.Kind.AXE, 1));
            player().setShiftKeyDown(true);
            player().gameMode.destroyBlock(lab);
            player().setShiftKeyDown(false);
            expect(find(Blocks.OAK_LOG).size() == 5, "sneaking takes one log");
            // Stripped logs and wood that somebody has built with do not belong to a tree
            clean();
            fill(lab.offset(14, 0, 14).offset(-28, 0, -28), lab.offset(14, 20, 14), Blocks.AIR.defaultBlockState());
            tree(lab, 6, 1);
            fill(lab.offset(1, 0, 0), lab.offset(5, 0, 0), Blocks.STRIPPED_OAK_LOG.defaultBlockState());
            hand(tool(SuperTool.Kind.AXE, 1));
            player().gameMode.destroyBlock(lab);
            expect(find(Blocks.STRIPPED_OAK_LOG).size() == 5, "stripped logs stay");
            loot(true);
            // Another wood
            clean();
            tree(lab, 6, 1);
            fill(lab.offset(1, 0, 0), lab.offset(4, 3, 0), Blocks.SPRUCE_LOG.defaultBlockState());
            hand(tool(SuperTool.Kind.AXE, 1));
            player().gameMode.destroyBlock(lab);
            note("a wall of 16 spruce logs that touches an oak: " + find(Blocks.SPRUCE_LOG).size() + " are left");
            loot(true);
            // As large as it gets: 640 logs, and more leaves than anybody can count
            clean();
            fill(lab.offset(-9, 3, -9), lab.offset(10, 41, 10), Blocks.OAK_LEAVES.defaultBlockState());
            fill(lab.offset(-1, 0, -1), lab.offset(2, 39, 2), Blocks.OAK_LOG.defaultBlockState());
            int crown = foliage();
            hand(tool(SuperTool.Kind.AXE, 1));
            long start = System.nanoTime();
            player().gameMode.destroyBlock(lab);
            long took = (System.nanoTime() - start) / 1_000_000;
            int left = find(Blocks.OAK_LOG).size();
            note("640 logs and " + crown + " leaves: " + left + " and " + foliage() + " are left, " + took + " ms, wear " + held().getDamageValue());
            expect(left > 0 && left <= 640 - 500, "about 512 logs at once, " + left + " are left");
            expect(took < 2000, "the largest tree takes " + took + " ms");
            player().gameMode.destroyBlock(find(Blocks.OAK_LOG).get(0));
            expect(find(Blocks.OAK_LOG).isEmpty(), "the second time takes the rest");
            loot(true);
            fill(lab.offset(-14, 0, -14), lab.offset(14, 45, 14), Blocks.AIR.defaultBlockState());
            return null;
        });
    }

    // --- 5.03

    private void repairs() throws Exception {
        onServer(() -> {
            List<ItemStack> tools = new ArrayList<>();
            for (SuperTool.Kind kind : SuperTool.Kind.values()) {
                tools.add(tool(kind, 3));
            }
            for (ItemStack fresh : tools) {
                ItemStack worn = fresh.copy();
                worn.setDamageValue(2000);
                String name = worn.getHoverName().getString();
                List<ItemStack> others = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    others.add(new ItemStack(item, Math.min(64, new ItemStack(item).getMaxStackSize())));
                }
                others.addAll(books());
                others.add(worn.copy());
                others.add(fresh.copy());
                for (ItemStack other : others) {
                    if (other.isEmpty()) {
                        continue;
                    }
                    expect(anvil(worn.copy(), other.copy()).isEmpty(), "an anvil takes " + name + " and " + other);
                    ItemStack result = anvil(other.copy(), worn.copy());
                    expect(result.isEmpty(), "an anvil takes " + other + " and " + name + " for " + result);
                    result = crafted(worn.copy(), other.copyWithCount(1));
                    expect(SuperTool.of(result) == null && (result.isEmpty() || result.getItem() != worn.getItem()), "crafting " + name + " and " + other + " makes " + result);
                }
                // The other tables
                for (ItemStack other : new ItemStack[] {ItemStack.EMPTY, worn.copy(), new ItemStack(worn.getItem())}) {
                    for (boolean first : new boolean[] {true, false}) {
                        GrindstoneMenu menu = new GrindstoneMenu(99, player().getInventory());
                        menu.getSlot(first ? 0 : 1).set(worn.copy());
                        menu.getSlot(first ? 1 : 0).set(other.copy());
                        expect(menu.getSlot(2).getItem().isEmpty(), "a grindstone takes " + name + " and " + other + " for " + menu.getSlot(2).getItem());
                    }
                }
                for (Item template : BuiltInRegistries.ITEM) {
                    if (Compat.id(template).endsWith("_smithing_template")) {
                        for (Item addition : new Item[] {Items.NETHERITE_INGOT, Items.DIAMOND, Items.EMERALD}) {
                            SmithingMenu menu = new SmithingMenu(99, player().getInventory());
                            menu.getSlot(0).set(new ItemStack(template));
                            menu.getSlot(1).set(worn.copy());
                            menu.getSlot(2).set(new ItemStack(addition));
                            expect(menu.getSlot(3).getItem().isEmpty(), "a smithing table takes " + name + " with " + template);
                        }
                    }
                }
                expect(!worn.isEnchantable() && !fresh.isEnchantable(), "an enchanting table takes " + name);
                // Renaming is allowed, but keeps what it is
                net.minecraft.world.inventory.AnvilMenu anvil = new net.minecraft.world.inventory.AnvilMenu(99, player().getInventory());
                anvil.getSlot(0).set(worn.copy());
                anvil.setItemName("Digger");
                ItemStack renamed = anvil.getSlot(2).getItem();
                expect(renamed.isEmpty() || SuperTool.of(renamed) != null && renamed.getDamageValue() == 2000 && Enchants.get(renamed).equals(Enchants.get(worn)), "renaming changes " + name + " to " + renamed);
            }
            player().getInventory().clearContent();
            return null;
        });
        // Experience orbs with mending, and /repair without money
        onServer(() -> {
            ItemStack stack = tool(SuperTool.Kind.PICKAXE, 5);
            stack.setDamageValue(4000);
            hand(stack);
            long before = BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID());
            BetterMinecraftMod.economy(client.getSingleplayerServer()).pay(player().getUUID(), before, "Test", "paper");
            run("repair");
            expect(held().getDamageValue() == 4000, "/repair without money does nothing");
            return null;
        });
        earn(2_000_000_00L);
        onServer(() -> {
            run("repair");
            expect(held().getDamageValue() == 0, "/repair with money works");
            hand(new ItemStack(Items.NETHERITE_PICKAXE));
            held().setDamageValue(500);
            run("repair");
            expect(held().getDamageValue() == 500, "/repair is only for super tools");
            hand(ItemStack.EMPTY);
            run("repair");
            run("upgrade");
            expect(player().containerMenu == player().inventoryMenu, "/upgrade with an empty hand opens nothing");
            return null;
        });
    }

    /** As the player, at once. */
    private void run(String command) {
        client.getSingleplayerServer().getCommands().performPrefixedCommand(player().createCommandSourceStack(), command);
    }

    /** One enchanted book of the highest level for every enchantment. */
    private List<ItemStack> books() {
        List<ItemStack> books = new ArrayList<>();
        level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).listElements().forEach(holder -> {
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            net.minecraft.world.item.enchantment.EnchantmentHelper.updateEnchantments(book, levels -> levels.set(holder, holder.value().getMaxLevel()));
            books.add(book);
        });
        return books;
    }

    // --- 5.04

    private void upgrades() throws Exception {
        earn(900_000_000_00L);
        int items = 0;
        int levels = 0;
        List<Item> all = new ArrayList<>();
        BuiltInRegistries.ITEM.forEach(all::add);
        for (Item item : all) {
            int bought = onServer(() -> upgrade(new ItemStack(item)));
            items += bought >= 0 ? 1 : 0;
            levels += Math.max(0, bought);
        }
        note("/upgrade: " + items + " items, " + levels + " levels bought");
        expect(items > 60, "many items can be upgraded: " + items);
        onServer(() -> {
            // The tools of the shop, and one with a name
            for (SuperTool.Kind kind : SuperTool.Kind.values()) {
                ItemStack stack = tool(kind, 2);
                upgrade(stack);
                expect(SuperTool.of(stack) != null && !Enchants.get(stack).containsKey("mending"), "a super tool stays one, without mending: " + Enchants.get(stack));
            }
            ItemStack named = named(new ItemStack(Items.DIAMOND_SWORD));
            upgrade(named);
            expect(named.getHoverName().getString().equals("Keep me"), "the name stays");
            for (Item item : new Item[] {Items.BOOK, Items.ENCHANTED_BOOK, Items.DIRT, Items.ARROW}) {
                hand(new ItemStack(item));
                run("upgrade");
                expect(player().containerMenu == player().inventoryMenu, "nothing to upgrade on " + item);
                player().closeContainer();
            }
            // More than one at once
            hand(new ItemStack(Items.CARVED_PUMPKIN, 2));
            run("upgrade");
            expect(player().containerMenu == player().inventoryMenu, "only one at a time");
            player().closeContainer();
            return null;
        });
        // What the high levels do
        onServer(() -> {
            clean();
            ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
            hand(pickaxe);
            return null;
        });
        BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
        pause(300);
        float slow = onServer(() -> player().getDestroySpeed(obsidian));
        onServer(() -> {
            ItemStack pickaxe = held().copy();
            Enchants.set(player(), pickaxe, "efficiency", ToolPrices.MAX_EFFICIENCY);
            hand(pickaxe);
            return null;
        });
        pause(300);
        onServer(() -> {
            ItemStack pickaxe = held();
            float fast = player().getDestroySpeed(obsidian);
            expect(Math.abs(fast - slow - 626) < 1, "efficiency XXV digs " + fast + " instead of " + slow + " fast");
            player().addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.HASTE, 200, 1));
            float faster = player().getDestroySpeed(obsidian);
            expect(faster > fast * 1.3 && faster < fast * 1.5, "with haste " + faster);
            player().removeAllEffects();
            // Saved and sent as it is
            net.minecraft.nbt.Tag saved = ItemStack.CODEC.encodeStart(level().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), pickaxe).getOrThrow();
            ItemStack read = ItemStack.CODEC.parse(level().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), saved).getOrThrow();
            expect(Enchants.get(read).get("efficiency") == ToolPrices.MAX_EFFICIENCY, "level XXV is saved: " + Enchants.get(read));
            return null;
        });
        waitFor("the client to know the pickaxe", 60, () -> client.player.getMainHandItem().getItem() == Items.DIAMOND_PICKAXE); // it got thousands of updates above
        String shown = onClient(() -> {
            ItemStack stack = client.player.getMainHandItem();
            return stack.getTooltipLines(Item.TooltipContext.of(client.level), client.player, net.minecraft.world.item.TooltipFlag.NORMAL).stream()
                .map(net.minecraft.network.chat.Component::getString).reduce("", (a, b) -> a + "/" + b);
        });
        expect(shown.contains("Efficiency XXV"), "the client shows " + shown);
        // The window while the item goes away
        onServer(() -> {
            hand(new ItemStack(Items.DIAMOND_PICKAXE));
            run("upgrade");
            AbstractContainerMenu menu = player().containerMenu;
            ItemStack stack = held();
            hand(ItemStack.EMPTY);
            level().addFreshEntity(new ItemEntity(level(), lab.getX(), lab.getY(), lab.getZ(), stack));
            long before = BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID());
            for (int slot = 9; slot < 20; slot++) {
                menu.clicked(slot, 0, ContainerInput.PICKUP, player());
            }
            expect(Enchants.get(stack).isEmpty() && BetterMinecraftMod.economy(client.getSingleplayerServer()).balance(player().getUUID()) == before, "nothing is bought for an item that is gone");
            player().closeContainer();
            return null;
        });
    }

    /** Buys everything there is for an item, and looks at the price and the result. Returns the number of levels, or -1 if there is nothing. */
    private int upgrade(ItemStack stack) throws Exception {
        hand(stack);
        run("upgrade");
        AbstractContainerMenu menu = player().containerMenu;
        if (menu == player().inventoryMenu) {
            return -1;
        }
        betterminecraft.economy.Economy economy = BetterMinecraftMod.economy(client.getSingleplayerServer());
        Map<String, Integer> before = Enchants.get(stack);
        long money = economy.balance(player().getUUID());
        List<Enchants.Kind> kinds = Enchants.possible(player(), stack);
        expect(kinds.size() <= 36, stack + " has " + kinds.size() + " enchantments, more than fit");
        for (int i = 0; i < kinds.size(); i++) {
            for (int click = 0; click < 30; click++) {
                menu.clicked(9 + i, 0, ContainerInput.PICKUP, player());
            }
        }
        player().closeContainer();
        Map<String, Integer> after = Enchants.get(stack);
        long price = 0;
        int levels = 0;
        for (Map.Entry<String, Integer> e : after.entrySet()) {
            price += ToolPrices.total(e.getKey(), e.getValue()) - ToolPrices.total(e.getKey(), before.getOrDefault(e.getKey(), 0));
            levels += e.getValue() - before.getOrDefault(e.getKey(), 0);
        }
        for (Enchants.Kind kind : kinds) {
            int highest = ToolPrices.maxLevel(kind.id, kind.vanillaMax());
            int now = after.getOrDefault(kind.id, 0);
            expect(now == highest || now == 0 && (Enchants.blocked(player(), stack, kind) || kind.id.equals("mending")), stack + " has " + kind.id + " " + now + " of " + highest);
        }
        List<Enchants.Kind> on = kinds.stream().filter(kind -> after.containsKey(kind.id)).toList();
        for (Enchants.Kind kind : on) {
            expect(!Enchants.blocked(player(), stack, kind), stack + " has things together that do not belong together: " + after);
        }
        long paid = money - economy.balance(player().getUUID());
        expect(paid == price, stack + " costs " + paid + " instead of " + price);
        return levels;
    }

    // --- 5.05

    private void potionsWork() throws Exception {
        onServer(() -> {
            int drunk = 0;
            for (Potions.Offer offer : Potions.all(client.getSingleplayerServer())) {
                ItemStack stack = offer.stack.copy();
                PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
                String name = stack.getHoverName().getString();
                ItemStack usual = PotionContents.createItemStack(stack.getItem(), contents.potion().orElseThrow());
                expect(ItemStack.isSameItemSameComponents(stack, usual), name + " is the same as one from a brewing stand");
                expect(stack.getCount() <= stack.getMaxStackSize(), name + " is one stack");
                if (stack.getItem() == Items.POTION) {
                    player().removeAllEffects();
                    player().setHealth(20);
                    ItemStack left = stack.finishUsingItem(level(), player());
                    for (MobEffectInstance effect : contents.getAllEffects()) {
                        expect(effect.getEffect().value().isInstantaneous() || player().hasEffect(effect.getEffect()), name + " gives " + effect);
                    }
                    expect(left.getItem() == Items.GLASS_BOTTLE, name + " leaves " + left);
                    drunk++;
                }
            }
            player().removeAllEffects();
            player().setHealth(20);
            note(drunk + " potions drunk");
            return null;
        });
        // Thrown and shot at a pig
        for (Item form : new Item[] {Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW}) {
            onServer(() -> {
                clean();
                player().getInventory().clearContent();
                net.minecraft.world.entity.LivingEntity pig = (net.minecraft.world.entity.LivingEntity) Compat.create(level(), "pig");
                ((net.minecraft.world.entity.Mob) pig).setNoAi(true);
                pig.setPos(lab.getX() + 0.5, lab.getY(), lab.getZ() + 3.5);
                pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100); // a good shot would kill it
                pig.setHealth(100);
                level().addFreshEntity(pig);
                ItemStack stack = Potions.all(client.getSingleplayerServer()).stream().map(offer -> offer.stack)
                    .filter(offer -> offer.getItem() == form && offer.get(DataComponents.POTION_CONTENTS).is(net.minecraft.world.item.alchemy.Potions.SLOWNESS)).findFirst().orElseThrow().copy();
                player().setPos(lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
                player().setYRot(0);
                player().setYHeadRot(0);
                if (form == Items.TIPPED_ARROW) {
                    ItemStack bow = new ItemStack(Items.BOW);
                    hand(bow);
                    player().getInventory().setItem(20, stack);
                    player().setXRot(20);
                    bow.releaseUsing(level(), player(), bow.getUseDuration(player()) - 30);
                    expect(stack.getCount() == 7, "one arrow is used, " + stack.getCount() + " are left");
                } else {
                    hand(stack);
                    player().setXRot(25);
                    player().gameMode.useItem(player(), level(), stack, net.minecraft.world.InteractionHand.MAIN_HAND);
                    expect(held().isEmpty(), form + " is used up");
                }
                return null;
            });
            pause(form == Items.LINGERING_POTION ? 2500 : 1500);
            onServer(() -> {
                List<net.minecraft.world.entity.animal.pig.Pig> pigs = level().getEntitiesOfClass(net.minecraft.world.entity.animal.pig.Pig.class, new AABB(lab).inflate(8)); // others may live below
                expect(pigs.size() == 1 && pigs.get(0).hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS), form + " of slowness makes a pig slow: " + pigs + " " + pigs.stream().map(pig -> pig.getHealth() + " " + pig.getActiveEffects()).toList());
                entities(net.minecraft.world.entity.LivingEntity.class).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(net.minecraft.world.entity.Entity::discard);
                entities(net.minecraft.world.entity.AreaEffectCloud.class).forEach(net.minecraft.world.entity.Entity::discard);
                entities(net.minecraft.world.entity.projectile.Projectile.class).forEach(net.minecraft.world.entity.Entity::discard);
                player().removeAllEffects();
                return null;
            });
        }
        // A bought potion in a brewing stand
        onServer(() -> {
            set(lab.offset(2, 0, 0), Blocks.BREWING_STAND.defaultBlockState());
            Container stand = chest(lab.offset(2, 0, 0));
            ItemStack swiftness = Potions.all(client.getSingleplayerServer()).stream().map(offer -> offer.stack)
                .filter(offer -> offer.getItem() == Items.POTION && offer.get(DataComponents.POTION_CONTENTS).is(net.minecraft.world.item.alchemy.Potions.SWIFTNESS)).findFirst().orElseThrow();
            stand.setItem(0, swiftness.copy());
            stand.setItem(3, new ItemStack(Items.REDSTONE));
            stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
            return null;
        });
        client.getSingleplayerServer().tickRateManager().requestGameToSprint(450);
        waitFor("the potion to brew", 40, () -> onServer(() -> chest(lab.offset(2, 0, 0)).getItem(3).isEmpty()));
        onServer(() -> {
            ItemStack brewed = chest(lab.offset(2, 0, 0)).getItem(0);
            expect(brewed.get(DataComponents.POTION_CONTENTS).is(net.minecraft.world.item.alchemy.Potions.LONG_SWIFTNESS), "a bought potion can be brewed on: " + brewed.getHoverName().getString());
            return null;
        });
    }

    // --- everything that is in the test area

    /** Something with its data. */
    private record Thing(ItemStack one, int hash) {
        Thing(ItemStack stack) {
            this(stack.copyWithCount(1), ItemStack.hashItemAndComponents(stack.copyWithCount(1)));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Thing thing && thing.hash == hash && ItemStack.isSameItemSameComponents(one, thing.one);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public String toString() {
            return Compat.id(one.getItem()).replace("minecraft:", "") + (one.getComponentsPatch().isEmpty() ? "" : "*");
        }
    }

    /** Everything the player has, in the hand of the mouse, in the open window, in the blocks around and on the ground. */
    private Map<Thing, Integer> everything(BlockPos... containers) {
        Map<Thing, Integer> all = new HashMap<>();
        Set<Container> counted = new HashSet<>();
        ServerPlayer player = player();
        count(all, counted, player.getInventory());
        count(all, counted, ExtraSlots.of(player));
        add(all, player.containerMenu.getCarried());
        for (AbstractContainerMenu menu : new AbstractContainerMenu[] {player.containerMenu, player.inventoryMenu}) {
            for (Slot slot : menu.slots) {
                if (slot.container instanceof net.minecraft.world.inventory.ResultContainer || isPicture(menu, slot)) {
                    continue;
                }
                if (menu.getClass().getSimpleName().equals("SellMenu") && slot.index < 54) {
                    add(all, slot.getItem()); // the last row of the same container are buttons
                } else if (counted.add(slot.container)) {
                    count(all, slot.container);
                }
            }
        }
        for (BlockPos pos : containers) {
            if (level().getBlockEntity(pos) instanceof Container container && !level().getBlockEntity(pos).isRemoved()) {
                count(all, counted, container);
            }
        }
        for (ItemEntity entity : entities(ItemEntity.class)) {
            if (entity.isAlive()) {
                add(all, entity.getItem());
            }
        }
        return all;
    }

    /** The buttons of our own windows are pictures. The sell window is the only one with real things in it. */
    private static boolean isPicture(AbstractContainerMenu menu, Slot slot) {
        String name = menu.getClass().getSimpleName();
        return menu.getClass().getName().startsWith("betterminecraft") && slot.index < 54 && (!name.equals("SellMenu") || slot.index >= 45) || name.equals("TextMenu") && slot.index < 3;
    }

    private static void count(Map<Thing, Integer> all, Set<Container> counted, Container container) {
        if (counted.add(container)) {
            count(all, container);
        }
    }

    private static void count(Map<Thing, Integer> all, Container container) {
        for (int i = 0; i < container.getContainerSize(); i++) {
            add(all, container.getItem(i));
        }
    }

    private static void add(Map<Thing, Integer> all, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle == null || bundle.isEmpty()) {
            all.merge(new Thing(stack), stack.getCount(), Integer::sum);
        } else { // counts as an empty one and as what is in it, because things may be moved in and out
            ItemStack empty = stack.copy();
            empty.remove(DataComponents.BUNDLE_CONTENTS);
            empty.set(DataComponents.BUNDLE_CONTENTS, net.minecraft.world.item.component.BundleContents.EMPTY);
            all.merge(new Thing(empty), stack.getCount(), Integer::sum);
            bundle.itemCopies().forEach(inside -> add(all, inside));
        }
    }

    private static Map<String, Integer> names(Map<Thing, Integer> things) {
        Map<String, Integer> names = new TreeMap<>();
        things.forEach((thing, count) -> names.merge(thing.one + " " + thing.one.getComponentsPatch(), count, Integer::sum));
        return names;
    }

    private static String difference(Map<Thing, Integer> before, Map<Thing, Integer> after) {
        Map<String, Integer> changes = new TreeMap<>();
        after.forEach((thing, count) -> changes.merge(thing.toString(), count, Integer::sum));
        before.forEach((thing, count) -> changes.merge(thing.toString(), -count, Integer::sum));
        changes.values().removeIf(count -> count == 0);
        if (changes.isEmpty() && !before.equals(after)) { // the same things with other data
            before.keySet().stream().filter(thing -> !before.get(thing).equals(after.get(thing))).forEach(thing -> changes.merge("was " + thing.one + thing.one.getComponentsPatch(), 1, Integer::sum));
            after.keySet().stream().filter(thing -> !after.get(thing).equals(before.get(thing))).forEach(thing -> changes.merge("is " + thing.one + thing.one.getComponentsPatch(), 1, Integer::sum));
        }
        return changes.toString();
    }

    private static final Item[] THINGS = {Items.DIAMOND, Items.COBBLESTONE, Items.ENDER_PEARL, Items.IRON_SWORD, Items.OAK_LOG, Items.BUNDLE, Items.BUCKET, Items.EMERALD, Items.LEATHER_BOOTS,
        Items.SHULKER_BOX};

    /** Fills the player with things, some places free. */
    private void stock(int columns) {
        ExtraSlots extra = ExtraSlots.of(player());
        while (extra.columns() < columns) {
            extra.buy();
        }
        for (Container container : new Container[] {player().getInventory(), extra}) {
            int size = container == extra ? extra.size() : 36;
            for (int i = 0; i < size; i++) {
                container.setItem(i, random.nextInt(4) == 0 ? ItemStack.EMPTY : thing());
            }
        }
        player().getInventory().setItem(40, thing());
    }

    private ItemStack thing() {
        ItemStack stack = new ItemStack(THINGS[random.nextInt(THINGS.length)]);
        stack.setCount(1 + random.nextInt(stack.getMaxStackSize()));
        return random.nextInt(6) == 0 && stack.getMaxStackSize() > 1 ? named(stack) : stack;
    }

    /** One of all clicks that a client can send, sensible or not. */
    private void anyClick(AbstractContainerMenu menu) {
        ContainerInput[] types = ContainerInput.values();
        ContainerInput type = types[random.nextInt(types.length)];
        int slots = menu.slots.size();
        if (type == ContainerInput.QUICK_CRAFT) {
            int button = random.nextInt(2);
            menu.clicked(-999, button * 4, type, player());
            for (int i = 1 + random.nextInt(5); i > 0; i--) {
                menu.clicked(random.nextInt(slots), 1 + button * 4, type, player());
            }
            menu.clicked(-999, 2 + button * 4, type, player());
            return;
        }
        int slot = random.nextInt(20) == 0 ? -999 : random.nextInt(slots);
        int button = type == ContainerInput.SWAP ? random.nextInt(10) == 0 ? 40 : random.nextInt(9) : random.nextInt(2);
        if (slot < 0 && type != ContainerInput.PICKUP && type != ContainerInput.THROW) {
            return;
        }
        menu.clicked(slot, button, type, player());
    }

    // --- 5.06

    private void windows() throws Exception {
        List<MenuType<?>> types = new ArrayList<>();
        BuiltInRegistries.MENU.forEach(types::add);
        onServer(() -> {
            clean();
            stock(6);
            return null;
        });
        for (MenuType<?> type : types) {
            String name = String.valueOf(BuiltInRegistries.MENU.getKey(type)).replace("minecraft:", "");
            onServer(() -> {
                player().openMenu(new SimpleMenuProvider((id, inventory, p) -> type.create(id, inventory), Compat.text(name)));
                AbstractContainerMenu menu = player().containerMenu;
                long extra = menu.slots.stream().filter(slot -> slot instanceof ExtraSlots.Place).count();
                expect(extra == (name.equals("lectern") ? 0 : 54), "the window " + name + " has " + extra + " extra slots");
                return null;
            });
            pause(250);
            String wrong = onClient(() -> {
                AbstractContainerMenu menu = client.player.containerMenu;
                return menu.containerId == 0 ? "is not open" : menu.slots.size() != player().containerMenu.slots.size() ? menu.slots.size() + " slots instead of " + player().containerMenu.slots.size() : "";
            });
            expect(wrong.isEmpty() || name.equals("merchant"), "on the client, " + name + " " + wrong);
            if (Set.of("generic_9x6", "anvil", "crafting", "beacon", "loom").contains(name)) {
                screenshot("window-" + name);
            }
            onServer(() -> {
                Map<Thing, Integer> before = everything();
                AbstractContainerMenu menu = player().containerMenu;
                // Crafting and the like really turn things into others, so only slots that do not make anything are clicked
                for (int i = 0; i < 400; i++) {
                    fairClick(menu);
                }
                expect(everything().equals(before), "clicks in " + name + " change " + difference(before, everything()));
                List<Container> own = menu.slots.stream().map(slot -> slot.container).distinct()
                    .filter(container -> !(container instanceof net.minecraft.world.entity.player.Inventory) && !(container instanceof ExtraSlots) && !(container instanceof net.minecraft.world.inventory.ResultContainer)).toList();
                player().closeContainer();
                Map<Thing, Integer> after = everything();
                own.forEach(container -> count(after, container));
                expect(after.equals(before), "closing " + name + " changes " + difference(before, after));
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                stock(6);
                return null;
            });
        }
    }

    /** Any click, but never one that makes something out of something else. */
    private void fairClick(AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (slot.container instanceof net.minecraft.world.inventory.ResultContainer && slot.hasItem()) {
                for (Slot other : menu.slots) { // take the ingredients away again
                    if (!(other.container instanceof net.minecraft.world.entity.player.Inventory) && !(other instanceof ExtraSlots.Place) && other.container != slot.container && other.hasItem()) {
                        ItemStack stack = other.getItem().copy();
                        other.set(ItemStack.EMPTY);
                        player().drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
                    }
                }
                break;
            }
        }
        anyClick(menu);
    }

    /** With every size that the options allow, all slots of the inventory and of a large chest are on the screen. */
    private void scales() throws Exception {
        onServer(() -> {
            stock(6);
            set(lab.offset(1, 0, 1), Blocks.CHEST.defaultBlockState());
            return null;
        });
        int old = onClient(() -> client.options.guiScale().get());
        int most = onClient(() -> client.getWindow().calculateScale(0, false));
        for (int scale = 1; scale <= most; scale++) {
            int now = scale;
            onClient(() -> {
                client.options.guiScale().set(now);
                client.resizeGui();
                return null;
            });
            for (boolean chest : new boolean[] {false, true}) {
                if (chest) {
                    onServer(() -> {
                        player().openMenu((net.minecraft.world.MenuProvider) level().getBlockEntity(lab.offset(1, 0, 1)));
                        return null;
                    });
                } else {
                    onClient(() -> {
                        client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
                        return null;
                    });
                }
                pause(400);
                onClient(() -> {
                    net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) client.gui.screen();
                    int[] at = new int[2];
                    for (int i = 0; i < 2; i++) {
                        java.lang.reflect.Field field = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField(i == 0 ? "leftPos" : "topPos");
                        field.setAccessible(true);
                        at[i] = field.getInt(screen);
                    }
                    int outside = 0;
                    int shown = 0;
                    for (Slot slot : screen.getMenu().slots) {
                        if (slot.isActive()) {
                            shown++;
                            outside += at[0] + slot.x < 0 || at[1] + slot.y < 0 || at[0] + slot.x + 16 > screen.width || at[1] + slot.y + 16 > screen.height ? 1 : 0;
                        }
                    }
                    expect(outside == 0 && shown >= 36 + 54, "size " + now + (chest ? ", chest" : ", inventory") + ": " + outside + " of " + shown + " slots are outside of " + screen.width + "x" + screen.height);
                    return null;
                });
                screenshot("slots-size-" + scale + (chest ? "-chest" : ""));
                close();
            }
        }
        onClient(() -> {
            client.options.guiScale().set(old);
            client.resizeGui();
            return null;
        });
        note("sizes of the windows: 1 to " + most);
    }

    private void moreSlots() throws Exception {
        // Q, the number keys, the off-hand and a double click
        onServer(() -> {
            clean();
            ExtraSlots extra = ExtraSlots.of(player());
            AbstractContainerMenu menu = player().inventoryMenu;
            int first = -1;
            for (Slot slot : menu.slots) {
                if (slot instanceof ExtraSlots.Place && first < 0) {
                    first = slot.index;
                }
            }
            extra.setItem(0, new ItemStack(Items.DIAMOND, 10));
            menu.clicked(first, 0, ContainerInput.THROW, player());
            menu.clicked(first, 1, ContainerInput.THROW, player());
            expect(extra.getItem(0).isEmpty() && loot(true).equals(Map.of(Items.DIAMOND, 10)), "Q throws one, and with Ctrl the rest");
            extra.setItem(0, new ItemStack(Items.DIAMOND, 10));
            menu.clicked(first, 4, ContainerInput.SWAP, player());
            expect(player().getInventory().getItem(4).getCount() == 10 && extra.getItem(0).isEmpty(), "a number key moves it to the hotbar");
            menu.clicked(first, 4, ContainerInput.SWAP, player());
            menu.clicked(first, 40, ContainerInput.SWAP, player());
            expect(player().getOffhandItem().getCount() == 10, "F moves it to the off-hand");
            for (int i = 0; i < 5; i++) {
                extra.setItem(10 + i, new ItemStack(Items.DIAMOND, 7));
            }
            menu.setCarried(new ItemStack(Items.DIAMOND, 1));
            menu.clicked(first, 0, ContainerInput.PICKUP_ALL, player());
            expect(menu.getCarried().getCount() == 46, "a double click collects " + menu.getCarried().getCount());
            menu.setCarried(ItemStack.EMPTY);
            // A bundle takes things there, too
            extra.clearContent();
            player().getInventory().clearContent();
            extra.setItem(3, new ItemStack(Items.DIAMOND, 20));
            menu.setCarried(new ItemStack(Items.BUNDLE));
            menu.clicked(first + 3, 0, ContainerInput.PICKUP, player());
            expect(extra.getItem(3).isEmpty() && everything().getOrDefault(new Thing(new ItemStack(Items.DIAMOND)), 0) == 20, "a bundle takes things out of an extra slot: " + everything());
            menu.setCarried(ItemStack.EMPTY);
            return null;
        });
        // Pick up, /give, /clear, creative
        onServer(() -> {
            clean();
            for (int i = 0; i < 36; i++) {
                player().getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            }
            ItemEntity lying = new ItemEntity(level(), lab.getX() + 0.5, lab.getY() + 0.2, lab.getZ() + 0.5, new ItemStack(Items.GOLD_INGOT, 64));
            lying.setNoPickUpDelay();
            level().addFreshEntity(lying);
            return null;
        });
        pause(1000);
        console("give @a minecraft:lapis_lazuli 130");
        onServer(() -> {
            Map<Thing, Integer> all = everything();
            expect(all.getOrDefault(new Thing(new ItemStack(Items.GOLD_INGOT)), 0) == 64 && loot(false).isEmpty(), "what lies around goes into the extra slots: " + all + " " + loot(false));
            expect(all.getOrDefault(new Thing(new ItemStack(Items.LAPIS_LAZULI)), 0) == 130, "/give, too: " + all);
            return null;
        });
        int shown = onClient(() -> ExtraSlots.of(client.player).getItem(0).getCount());
        expect(shown == 64, "the client knows it, " + shown);
        onServer(() -> {
            player().setGameMode(GameType.CREATIVE);
            return null;
        });
        pause(400);
        onClient(() -> {
            client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(client.player, client.level.enabledFeatures(), true));
            return null;
        });
        pause(500);
        screenshot("slots-creative");
        close();
        onServer(() -> {
            player().setGameMode(GameType.SURVIVAL);
            expect(everything().getOrDefault(new Thing(new ItemStack(Items.LAPIS_LAZULI)), 0) == 130, "creative mode takes nothing away");
            player().getInventory().clearContent();
            return null;
        });
        // Back from the End, and a death with a curse
        Map<Thing, Integer> before = onServer(() -> {
            ExtraSlots.of(player()).setItem(7, named(new ItemStack(Items.NETHERITE_INGOT, 3)));
            Map<Thing, Integer> now = everything();
            net.minecraft.server.network.ServerGamePacketListenerImpl connection = player().connection; // as it does when a client has seen the credits
            connection.player = client.getSingleplayerServer().getPlayerList().respawn(player(), true, net.minecraft.world.entity.Entity.RemovalReason.CHANGED_DIMENSION);
            return now;
        });
        pause(1500);
        onServer(() -> {
            expect(everything().equals(before), "the way back from the End changes " + difference(before, everything()));
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(500);
        onServer(() -> {
            clean();
            ItemStack cursed = new ItemStack(Items.IRON_HELMET);
            Enchants.set(player(), cursed, "vanishing_curse", 1);
            ExtraSlots.of(player()).setItem(2, cursed.copy());
            player().getInventory().setItem(12, cursed.copy());
            ExtraSlots.of(player()).setItem(3, new ItemStack(Items.IRON_BOOTS));
            return null;
        });
        die();
        onServer(() -> {
            Map<Item, Integer> loot = loot(true);
            expect(loot.equals(Map.of(Items.IRON_BOOTS, 1)), "a curse of vanishing makes things vanish in the extra slots, too: " + loot);
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        pause(500);
    }

    // --- 5.07

    /** Three in the shape of an L, in each of its four directions: the corner is broken while its window or the one of a neighbor is open. */
    private void corners() throws Exception {
        List<Block> kinds = List.of(Furniture.block("oak", Furniture.Kind.WARDROBE), Furniture.home().get("fridge"), Furniture.home().get("oak_wall_cabinet"));
        int number = 0;
        for (Block kind : kinds) {
            for (int across : new int[] {-1, 1}) {
                for (int above : new int[] {-1, 1}) {
                    for (boolean own : new boolean[] {true, false}) {
                        String name = Compat.id(kind) + " " + across + " " + above + (own ? "" : " of the neighbor");
                        BlockPos corner = lab.offset(0, 2, 0);
                        BlockPos side = corner.east(across);
                        BlockPos tall = corner.above(above);
                        BlockPos opened = own ? corner : number++ % 2 == 0 ? side : tall;
                        onServer(() -> {
                            clean();
                            BlockState state = kind.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
                            for (BlockPos pos : new BlockPos[] {side, tall, corner}) {
                                level().setBlock(pos, state, 3);
                                set(pos.north(), Blocks.STONE.defaultBlockState());
                                for (int i = 0; i < 54; i++) {
                                    chest(pos).setItem(i, i % 3 == 0 ? thing() : ItemStack.EMPTY);
                                }
                                chest(pos).setItem(pos == corner ? 1 : pos == side ? 4 : 7, new ItemStack(Items.NETHERITE_INGOT, pos == corner ? 11 : pos == side ? 12 : 13));
                            }
                            BlockState there = level().getBlockState(corner);
                            expect(!there.hasProperty(BlockStateProperties.UP) || there.getValue(above > 0 ? BlockStateProperties.UP : BlockStateProperties.DOWN)
                                && !there.getValue(above > 0 ? BlockStateProperties.DOWN : BlockStateProperties.UP), name + ": the corner is joined: " + there);
                            return null;
                        });
                        face(0.5 + 0.5 * across, 0, 3.0, 180, -15);
                        select(5);
                        clickBlock(opened);
                        waitFor(name, 10, () -> client.player.containerMenu.containerId != 0);
                        if (own && kind == kinds.get(0)) {
                            close();
                            screenshot("corner" + across + above);
                            clickBlock(opened);
                            waitFor(name, 10, () -> client.player.containerMenu.containerId != 0);
                        }
                        onServer(() -> {
                            AbstractContainerMenu menu = player().containerMenu;
                            menu.clicked(own ? 1 : opened.equals(side) ? 4 : 7, 0, ContainerInput.PICKUP, player());
                            expect(menu.getCarried().is(Items.NETHERITE_INGOT), name + ": something is in the hand of the mouse: " + menu.getCarried());
                            for (int i = 0; i < 40; i++) {
                                anyClick(menu);
                            }
                            Map<Thing, Integer> before = everything(corner, side, tall);
                            Map<Thing, Integer> others = own ? everything(side, tall) : null;
                            level().destroyBlock(corner, true);
                            before.merge(new Thing(new ItemStack(kind)), 1, Integer::sum);
                            expect(everything(corner, side, tall).equals(before), name + ": breaking the corner changes " + difference(before, everything(corner, side, tall)));
                            expect(menu.stillValid(player()) == !own, name + ": the window " + (own ? "closes" : "stays"));
                            for (int i = 0; i < 100; i++) {
                                if (menu == player().containerMenu && menu.stillValid(player())) {
                                    anyClick(menu);
                                }
                            }
                            player().closeContainer();
                            expect(everything(corner, side, tall).equals(before), name + ": clicking afterwards changes " + difference(before, everything(corner, side, tall)));
                            for (BlockPos pos : new BlockPos[] {side, tall}) {
                                BlockState rest = level().getBlockState(pos);
                                expect(rest.is(kind) && rest == kind.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)
                                    .setValue(BlockStateProperties.OPEN, rest.getValue(BlockStateProperties.OPEN)), name + ": the others stand alone now: " + rest);
                                if (own) {
                                    expect(chest(pos).getItem(pos == side ? 4 : 7).getCount() == (pos == side ? 12 : 13), name + ": the others keep their things");
                                }
                            }
                            return null;
                        });
                        pause(400);
                        onServer(() -> {
                            expect(!level().getBlockState(side).getValue(BlockStateProperties.OPEN) && !level().getBlockState(tall).getValue(BlockStateProperties.OPEN), name + ": no door stays open");
                            clean();
                            return null;
                        });
                    }
                }
            }
        }
    }

    private void wardrobes() throws Exception {
        List<Block> kinds = List.of(Furniture.block("oak", Furniture.Kind.WARDROBE), Furniture.home().get("fridge"), Furniture.home().get("oak_wall_cabinet"));
        for (Block kind : kinds) {
            String name = Compat.id(kind);
            Item item = kind.asItem();
            BlockPos left = lab.offset(0, 1, 0);
            BlockPos right = lab.offset(1, 1, 0);
            BlockPos up = lab.offset(0, 2, 0);
            onServer(() -> {
                clean();
                BlockState state = kind.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
                for (BlockPos pos : new BlockPos[] {left, right, up}) { // in the shape of an L
                    level().setBlock(pos, state, 3);
                }
                set(left.north(), Blocks.STONE.defaultBlockState());
                set(right.north(), Blocks.STONE.defaultBlockState());
                set(up.north(), Blocks.STONE.defaultBlockState());
                expect(chest(left).getContainerSize() == 54 && chest(left) != chest(right), name + " keeps its own things, joined or not");
                for (int i = 0; i < 54; i++) {
                    chest(left).setItem(i, new ItemStack(Items.DIAMOND, 64));
                }
                chest(right).setItem(0, new ItemStack(Items.EMERALD, 7));
                chest(up).setItem(0, new ItemStack(Items.EMERALD, 5));
                expect(level().getBlockState(left).getAnalogOutputSignal(level(), left, Direction.UP) == 15, name + " that is full gives a signal of 15");
                expect(level().getBlockState(right).getAnalogOutputSignal(level(), right, Direction.UP) == 1, "and with a little in it 1");
                return null;
            });
            face(0.5, 1, 2.5, 180);
            select(5);
            clickBlock(left);
            waitFor(name, 10, () -> client.player.containerMenu.containerId != 0);
            onServer(() -> {
                expect(player().containerMenu.slots.size() == 54 + 36 + 54, name + " has the window of a double chest");
                expect(level().getBlockState(left).getValue(BlockStateProperties.OPEN) && !level().getBlockState(right).getValue(BlockStateProperties.OPEN), "only the one that was opened is open");
                // Broken while its window is open, with something in the hand of the mouse
                player().containerMenu.clicked(3, 0, ContainerInput.PICKUP, player());
                Map<Thing, Integer> before = everything(left, right, up);
                level().destroyBlock(left, true);
                AbstractContainerMenu menu = player().containerMenu;
                for (int i = 0; i < 100; i++) {
                    if (menu == player().containerMenu && menu.stillValid(player())) {
                        anyClick(menu);
                    }
                }
                expect(!menu.stillValid(player()), name + " that is gone closes its window");
                before.merge(new Thing(new ItemStack(item)), 1, Integer::sum);
                player().closeContainer();
                expect(everything(left, right, up).equals(before), "breaking " + name + " with an open window changes " + difference(before, everything(left, right, up)));
                expect(chest(right).getItem(0).getCount() == 7 && chest(up).getItem(0).getCount() == 5, "the others keep their things");
                BlockState rest = level().getBlockState(up);
                expect(!rest.hasProperty(BlockStateProperties.DOWN) || !rest.getValue(BlockStateProperties.DOWN), "and are no longer joined");
                clean();
                return null;
            });
            hoppers(kind, name);
        }
        // Different directions and woods do not join
        onServer(() -> {
            clean();
            Block oak = Furniture.block("oak", Furniture.Kind.WARDROBE);
            level().setBlock(lab, oak.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 3);
            level().setBlock(lab.east(), oak.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 3);
            level().setBlock(lab.above(), Furniture.block("birch", Furniture.Kind.WARDROBE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 3);
            BlockState state = level().getBlockState(lab);
            expect(!state.getValue(BlockStateProperties.UP) && state == oak.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), "only equal ones join: " + state);
            // A name from an anvil
            ItemStack stack = named(new ItemStack(oak));
            hand(stack);
            return null;
        });
        placeByHand(named(new ItemStack(Furniture.block("oak", Furniture.Kind.WARDROBE))), 4, 0, 0, 180);
        clickBlock(lab.offset(4, 0, 0));
        pause(300);
        expect(title().equals("Keep me"), "a wardrobe with a name shows it: " + title());
        close();
        onServer(() -> {
            level().destroyBlock(lab.offset(4, 0, 0), true);
            expect(entities(ItemEntity.class).stream().anyMatch(entity -> entity.getItem().getHoverName().getString().equals("Keep me")), "and keeps it: "
                + entities(ItemEntity.class).stream().map(entity -> entity.getItem().getHoverName().getString()).toList());
            return null;
        });
    }

    private void hoppers(Block kind, String name) throws Exception {
        BlockPos upper = lab.offset(-4, 3, 0);
        BlockPos lower = lab.offset(-4, 1, 0);
        onServer(() -> {
            set(upper.above(), Blocks.CHEST.defaultBlockState());
            chest(upper.above()).setItem(0, new ItemStack(Items.GOLD_INGOT, 9));
            set(upper, Blocks.HOPPER.defaultBlockState());
            set(lab.offset(-4, 2, 0), kind.defaultBlockState());
            set(lower, Blocks.HOPPER.defaultBlockState());
            return null;
        });
        for (int i = 0; i < 100 && onServer(() -> chest(lower).countItem(Items.GOLD_INGOT)) < 9; i++) {
            pause(200);
        }
        onServer(() -> {
            expect(chest(lower).countItem(Items.GOLD_INGOT) == 9, "hoppers put things into " + name + " and take them out: " + chest(lower).countItem(Items.GOLD_INGOT));
            return null;
        });
    }

    // --- 5.08

    private void recipes() throws Exception {
        onServer(() -> {
            int own = 0;
            List<String> profitable = new ArrayList<>();
            Set<Item> made = new HashSet<>();
            for (RecipeHolder<?> holder : client.getSingleplayerServer().getRecipeManager().getRecipes()) {
                if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.isSpecial()) {
                    continue;
                }
                String id = holder.id().identifier().toString();
                List<ItemStack> grid = grid(recipe);
                if (grid == null) {
                    expect(!id.startsWith("bmm:"), id + " cannot be put into a grid");
                    continue;
                }
                CraftingInput input = CraftingInput.of(3, 3, grid);
                if (!recipe.matches(input, level())) {
                    expect(!id.startsWith("bmm:"), id + " does not match its own ingredients " + grid);
                    continue;
                }
                ItemStack result = recipe.assemble(input);
                if (id.startsWith("bmm:")) {
                    own++;
                    made.add(result.getItem());
                    expect(Compat.id(result.getItem()).equals(id), id + " makes " + result);
                    expect(client.getSingleplayerServer().getAdvancements().get(net.minecraft.resources.Identifier.parse(id.replace("bmm:", "bmm:recipes/"))) != null, id + " is not learned by anything");
                    crafting(id, recipe, grid, result);
                }
                Long cost = cost(recipe);
                long worth = worth(result);
                if (cost != null && worth > cost) {
                    profitable.add(id + " costs " + cost + " and sells for " + worth);
                }
            }
            note(own + " recipes of our own, " + profitable.size() + " of all recipes pay: " + profitable);
            for (Block block : Furniture.blocks()) {
                if (!made.contains(block.asItem())) {
                    note("no recipe for " + Compat.id(block));
                }
            }
            return null;
        });
    }

    /** The first thing that fits for every place, or null if there is something else about it. */
    private static List<ItemStack> grid(CraftingRecipe recipe) {
        List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        List<Ingredient> ingredients = recipe.placementInfo().ingredients();
        it.unimi.dsi.fastutil.ints.IntList places = recipe.placementInfo().slotsToIngredientIndex();
        if (recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped) {
            for (int i = 0; i < places.size(); i++) {
                if (places.getInt(i) >= 0) {
                    grid.set(i / shaped.getWidth() * 3 + i % shaped.getWidth(), first(ingredients.get(places.getInt(i))));
                }
            }
            return grid;
        }
        for (int i = 0; i < places.size(); i++) {
            if (places.getInt(i) >= 0) {
                grid.set(i, first(ingredients.get(places.getInt(i))));
            }
        }
        return ingredients.isEmpty() ? null : grid;
    }

    private static ItemStack first(Ingredient ingredient) {
        return new ItemStack(ingredient.items().findFirst().orElseThrow().value());
    }

    /** The cheapest way to buy the ingredients, or null if one is not for sale. */
    private static Long cost(CraftingRecipe recipe) {
        long cost = 0;
        for (int index : recipe.placementInfo().slotsToIngredientIndex()) {
            if (index >= 0) {
                long cheapest = recipe.placementInfo().ingredients().get(index).items().map(item -> PriceTable.get(Compat.id(item.value())))
                    .filter(price -> price != null && price.buyable).mapToLong(price -> price.buyCents).min().orElse(-1);
                if (cheapest < 0) {
                    return null;
                }
                cost += cheapest;
            }
        }
        return cost;
    }

    /** What the shop pays at most: the whole price, without the loss of selling. */
    private static long worth(ItemStack stack) {
        betterminecraft.economy.Price price = PriceTable.get(Compat.id(stack.getItem()));
        return price == null ? 0 : Math.round(price.buyCents * betterminecraft.economy.Economy.SOLD_SHARE) * stack.getCount();
    }

    /** At a crafting table by hand, and by a crafter. */
    private void crafting(String id, CraftingRecipe recipe, List<ItemStack> grid, ItemStack result) {
        player().getInventory().clearContent();
        player().openMenu(new SimpleMenuProvider((number, inventory, p) -> new net.minecraft.world.inventory.CraftingMenu(number, inventory,
            net.minecraft.world.inventory.ContainerLevelAccess.create(level(), lab)), Compat.text("Crafting")));
        AbstractContainerMenu menu = player().containerMenu;
        for (int i = 0; i < 9; i++) {
            menu.getSlot(1 + i).set(grid.get(i).isEmpty() ? ItemStack.EMPTY : grid.get(i).copyWithCount(2));
        }
        expect(ItemStack.matches(menu.getSlot(0).getItem(), result), id + " at a table makes " + menu.getSlot(0).getItem());
        menu.clicked(0, 0, ContainerInput.PICKUP, player());
        expect(ItemStack.matches(menu.getCarried(), result), id + " gives " + menu.getCarried());
        for (int i = 0; i < 9; i++) {
            expect(menu.getSlot(1 + i).getItem().getCount() == (grid.get(i).isEmpty() ? 0 : 1), id + " uses one of each");
        }
        for (int i = 0; i < 9; i++) {
            menu.getSlot(1 + i).set(ItemStack.EMPTY);
        }
        menu.setCarried(ItemStack.EMPTY);
        player().closeContainer();
        set(lab.offset(3, 0, 3), Blocks.CRAFTER.defaultBlockState());
        net.minecraft.world.level.block.entity.CrafterBlockEntity crafter = (net.minecraft.world.level.block.entity.CrafterBlockEntity) level().getBlockEntity(lab.offset(3, 0, 3));
        for (int i = 0; i < 9; i++) {
            crafter.setItem(i, grid.get(i).copy());
        }
        ItemStack automatic = net.minecraft.world.level.block.CrafterBlock.getPotentialResults(level(), crafter.asCraftInput()).map(found -> found.value().assemble(crafter.asCraftInput())).orElse(ItemStack.EMPTY);
        expect(ItemStack.matches(automatic, result), id + " in a crafter makes " + automatic);
        crafter.clearContent();
    }

    // --- part exploits: helpers

    /** Lets the server run as fast as it can until something has happened. Returns whether it has. */
    private boolean fast(int seconds, Callable<Boolean> done) throws Exception {
        net.minecraft.server.MinecraftServer server = client.getSingleplayerServer();
        onServer(() -> server.tickRateManager().requestGameToSprint(seconds * 20));
        long end = System.nanoTime() + 100_000_000_000L;
        boolean good = false;
        while (!(good = onServer(done)) && server.tickRateManager().isSprinting() && System.nanoTime() < end) {
            pause(20);
        }
        onServer(() -> server.tickRateManager().stopSprinting(server.createCommandSourceStack().withSuppressedOutput()));
        pause(100);
        return good;
    }

    /** How far around the middle is looked for chests and machines. */
    private int reach = 24;

    /** All containers in the test area. */
    private BlockPos[] containers() {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-reach, -Math.min(12, reach), -reach), lab.offset(reach, reach, reach))) {
            if (level().getBlockState(pos).hasBlockEntity() && level().getBlockEntity(pos) instanceof Container) {
                found.add(pos.immutable());
            }
        }
        return found.toArray(new BlockPos[0]);
    }

    private List<Device> devices() {
        List<Device> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(lab.offset(-reach, -Math.min(12, reach), -reach), lab.offset(reach, reach, reach))) {
            Device device = device(pos);
            if (device != null) {
                found.add(device);
            }
        }
        return found;
    }

    /** All items in the test area, by kind: with the player, in the hand of the mouse, in chests, in machines and on the ground. */
    private Map<Thing, Integer> area() {
        Map<Thing, Integer> all = everything(containers());
        for (Device device : devices()) {
            for (Map<String, Integer> inside : List.of(device.in, device.out)) {
                inside.forEach((name, count) -> all.merge(new Thing(new ItemStack(betterminecraft.shop.Goods.item(name))), count, Integer::sum));
            }
        }
        return all;
    }

    private Map<Item, Integer> items() {
        Map<Item, Integer> all = new HashMap<>();
        area().forEach((thing, count) -> all.merge(thing.one.getItem(), count, Integer::sum));
        return all;
    }

    /** What would come out of all blocks in a box if they were dug. Only right for blocks that always drop the same. */
    private Map<Item, Integer> blocks(BlockPos from, BlockPos to) {
        Map<Item, Integer> all = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            for (ItemStack stack : Compat.drops(level().getBlockState(pos), level(), pos)) {
                all.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
        }
        return all;
    }

    private static Map<Item, Integer> sum(Map<Item, Integer> a, Map<Item, Integer> b) {
        Map<Item, Integer> all = new HashMap<>(a);
        b.forEach((item, count) -> all.merge(item, count, Integer::sum));
        return all;
    }

    private static String change(Map<Item, Integer> before, Map<Item, Integer> after) {
        Map<String, Integer> changes = new TreeMap<>();
        after.forEach((item, count) -> changes.merge(Compat.id(item), count, Integer::sum));
        before.forEach((item, count) -> changes.merge(Compat.id(item), -count, Integer::sum));
        changes.values().removeIf(count -> count == 0);
        return changes.toString();
    }

    private final List<String> files = new ArrayList<>();

    private String save(Blueprint plan) throws Exception {
        String name = Library.save(plan, "Play test");
        files.add(name);
        return name;
    }

    /** A battery, a builder station and barrels on top of it. */
    private BlockPos station(int x, int z, int barrels) throws Exception {
        place(Machine.VAULT, x - 1, 0, z, 5_000_000);
        BlockPos pos = place(Machine.BUILDER, x, 0, z, 0);
        onServer(() -> {
            for (int i = 1; i <= barrels; i++) {
                set(pos.above(i), Blocks.BARREL.defaultBlockState());
            }
            return null;
        });
        return pos;
    }

    private Builder builder(BlockPos station) {
        return Builder.of(level(), device(station));
    }

    /** Chooses a blueprint and starts to build it with its lowest corner here. */
    private Builder build(BlockPos station, String name, BlockPos corner, boolean clearing, int turns, boolean mirrored) {
        Builder builder = builder(station);
        builder.choose(grid(), name, Direction.NORTH);
        expect(builder.plan() != null, "the station takes " + name + ": " + builder.status());
        builder.change(grid(), builder.settings().at(corner.getX(), corner.getY(), corner.getZ()).with(clearing, Builder.MOST_DRONES).turned(turns, mirrored));
        return builder;
    }

    private void go(BlockPos station) {
        builder(station).change(grid(), builder(station).settings().running(true));
    }

    private static void deliver(Builder builder, Item item, int count) {
        for (int left = count; left > 0; left -= new ItemStack(item).getMaxStackSize()) {
            builder.deliver(new ItemStack(item, Math.min(left, new ItemStack(item).getMaxStackSize())));
        }
    }

    /** Whether everything that can be placed is there, and how much is wrong. */
    private int wrong(Builder builder) {
        int wrong = 0;
        Builder.Settings at = builder.settings();
        Blueprint plan = builder.plan();
        for (int i = 0; i < plan.size(); i++) {
            BlockState wanted = Materials.clean(plan.get(i));
            int layer = plan.width * plan.length;
            BlockPos pos = new BlockPos(at.x() + i % plan.width, at.y() + i / layer, at.z() + i % layer / plan.width);
            boolean covered = wanted != null && wanted.is(Blocks.GRASS_BLOCK) && level().getBlockState(pos).is(Blocks.DIRT); // with time
            if (wanted != null && !covered && !Materials.matches(level().getBlockState(pos), wanted)) {
                if (wrong++ < 5) {
                    note("there is " + level().getBlockState(pos) + " instead of " + wanted + " at " + pos.subtract(lab).toShortString());
                }
            }
        }
        return wrong;
    }

    /** What a thing is worth at most today, in cents. */
    private double value(ItemStack one) throws Exception {
        Price price = PriceTable.get(Compat.id(one.getItem()));
        long energy = PowerItems.energy(one) + PowerItems.repulsor(one);
        double worth = 4.2 * energy;
        if (SuperTool.of(one) == null && price != null) {
            double condition = one.isDamaged() ? 1 - one.getDamageValue() / (double) one.getMaxDamage() : 1;
            return worth + economy().quote(Compat.now(client.getSingleplayerServer())).add(price, 1000, condition) / 1000.0;
        }
        return worth + betterminecraft.shop.Goods.worth(one);
    }

    /** Money, shares, things and energy together, minus debts. */
    private double wealth() throws Exception {
        java.util.UUID id = player().getUUID();
        double all = economy().balance(id) - economy().payoff(id) + BetterMinecraftMod.stocks(client.getSingleplayerServer()).value(id);
        for (Map.Entry<Thing, Integer> e : area().entrySet()) {
            all += value(e.getKey().one) * e.getValue();
        }
        for (Device device : devices()) {
            all += 4.2 * device.energy;
        }
        return all;
    }

    // --- 5.11, 5.18, 5.19: what blocks are made of

    /** These grow by themselves, and a part of them that drops nothing becomes one that does. */
    private static final Set<String> SMALL = Set.of("minecraft:mangrove_propagule", "minecraft:pale_moss_carpet");

    /** What comes out of a block when it is dug, on average. */
    private double worth(BlockState state, BlockPos pos, int rolls) throws Exception {
        double all = 0;
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : Compat.drops(state, level(), pos)) {
                all += value(stack.copyWithCount(1)) * stack.getCount();
            }
        }
        return all / rolls;
    }

    /** Every state of every block of the game, as the drones would place it: nothing that comes out may be worth more than what went in. */
    private void materials() throws Exception {
        onServer(() -> {
            BlockPos pos = lab.above(10);
            Map<String, Set<String>> strict = new TreeMap<>();
            Map<String, String> profit = new TreeMap<>();
            Map<String, String> turning = new TreeMap<>();
            int states = 0;
            for (Block block : BuiltInRegistries.BLOCK) {
                Map<BlockState, Double> worth = new java.util.LinkedHashMap<>();
                Set<BlockState> wanted = new java.util.LinkedHashSet<>();
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    BlockState clean = Materials.clean(state);
                    if (clean != null && !clean.isAir() && clean.getBlock() == block && Materials.base(pos, clean) == null) {
                        wanted.add(clean);
                    }
                    if (!state.isAir()) {
                        double first = worth(state, pos, 1);
                        boolean random = false;
                        for (int i = 0; i < 40 && !random; i++) {
                            random = worth(state, pos, 1) != first;
                        }
                        worth.put(state, random ? worth(state, pos, 1500) : first);
                    }
                }
                for (BlockState state : wanted) {
                    states++;
                    ItemStack cost = Materials.cost(state);
                    ItemStack second = Materials.second(state);
                    Price price = PriceTable.get(Compat.id(cost.getItem()));
                    if (price == null && !second.isEmpty()) {
                        continue;
                    }
                    double paid = price == null ? PowerItems.price(cost) : price.buyCents * (double) cost.getCount();
                    paid += second.isEmpty() ? 0 : PriceTable.get(Compat.id(second.getItem())).buyCents;
                    if (worth.getOrDefault(state, 0.0) > paid && worth.get(state) < 1.1 * paid) { // so close that luck decides, so look much longer
                        worth.put(state, worth(state, pos, 60_000));
                    }
                    Set<Item> in = new HashSet<>(List.of(cost.getItem(), second.getItem()));
                    for (int i = 0; i < 10; i++) {
                        Map<Item, Integer> out = new HashMap<>();
                        Compat.drops(state, level(), pos).forEach(stack -> out.merge(stack.getItem(), stack.getCount(), Integer::sum));
                        for (Map.Entry<Item, Integer> e : out.entrySet()) {
                            if (e.getKey() == cost.getItem() && e.getValue() > cost.getCount()) {
                                profit.put(Compat.id(block), cost.getCount() + " become " + e.getValue() + " " + state);
                            } else if (!in.contains(e.getKey()) && worth.getOrDefault(state, 0.0) > paid && (price != null || paid > 0)) {
                                if (worth.get(state) > paid) {
                                    profit.put(Compat.id(block), cost + " for " + paid + " becomes " + out + " for " + worth.get(state));
                                }
                            }
                        }
                    }
                }
                // Turning what is there into what is wanted costs nothing if both cost the same
                for (net.minecraft.world.level.block.state.properties.Property<?> property : block.getStateDefinition().getProperties()) {
                    for (BlockState state : wanted) {
                        BlockState other = state.cycle(property);
                        if (Materials.cost(other).getCount() == Materials.cost(state).getCount() && !Materials.matches(other, state)) {
                            Set<String> blocks = strict.computeIfAbsent(property.getName(), name -> new java.util.TreeSet<>());
                            if (blocks.size() < 5) {
                                blocks.add(Compat.id(block).replace("minecraft:", ""));
                            }
                            break;
                        }
                    }
                }
                if (new HashSet<>(worth.values()).size() > 1) {
                    for (BlockState there : worth.keySet()) {
                        for (BlockState state : wanted) {
                            if (worth.get(Materials.keep(there, state)) > 1.1 * worth.get(there) + 1 && !SMALL.contains(Compat.id(block)) && !halves(there, state, pos) && Materials.cost(there).getCount() == Materials.cost(state).getCount() && !Materials.matches(there, state)) {
                                turning.putIfAbsent(Compat.id(block), there + " " + worth.get(there) + " becomes " + state + " " + worth.get(state));
                            }
                        }
                    }
                }
            }
            note(states + " states of blocks looked at");
            note("properties that are set right for free: " + strict);
            profit.forEach((block, how) -> expect(false, "building and digging " + block + " pays: " + how));
            turning.forEach((block, how) -> expect(false, "turning " + block + " pays: " + how));
            return null;
        });
    }

    /** Whether these are not the same part of a door or bed. The drones do not turn one into the other, see {@link #halvesTurned}. */
    private static boolean halves(BlockState there, BlockState wanted, BlockPos pos) {
        return !java.util.Objects.equals(Materials.base(pos, there), Materials.base(pos, wanted)) || !java.util.Objects.equals(Materials.follower(pos, there), Materials.follower(pos, wanted));
    }

    // --- 5.10

    /** A small thing of everything that has two halves, a number or something inside. */
    private Blueprint mixture() {
        Blueprint plan = new Blueprint(9, 3, 3);
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 3; z++) {
                plan.set(x, 0, z, Blocks.GRASS_BLOCK.defaultBlockState());
                plan.set(x, 1, z, Blocks.AIR.defaultBlockState());
                plan.set(x, 2, z, Blocks.AIR.defaultBlockState());
            }
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        plan.set(0, 1, 0, door);
        plan.set(0, 2, 0, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockState bed = block("red_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        plan.set(1, 1, 0, bed.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        plan.set(2, 1, 0, bed.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        BlockState straw = block("straw_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        plan.set(6, 1, 1, straw.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        plan.set(7, 1, 1, straw.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        plan.set(3, 1, 0, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
        plan.set(4, 1, 0, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
        plan.set(5, 1, 0, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 4).setValue(BlockStateProperties.LIT, true));
        plan.set(6, 1, 0, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        plan.set(7, 1, 0, Blocks.POTTED_POPPY.defaultBlockState());
        plan.set(8, 1, 0, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        plan.set(0, 1, 2, Blocks.LAVA_CAULDRON.defaultBlockState());
        plan.set(1, 1, 2, Blocks.CHEST.defaultBlockState());
        plan.set(2, 1, 2, Blocks.SUNFLOWER.defaultBlockState());
        plan.set(2, 2, 2, Blocks.SUNFLOWER.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        plan.set(3, 1, 2, Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, 5));
        plan.set(4, 1, 2, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(BlockStateProperties.RESPAWN_ANCHOR_CHARGES, 4));
        plan.set(5, 1, 2, Blocks.JUKEBOX.defaultBlockState().setValue(BlockStateProperties.HAS_RECORD, true));
        plan.set(6, 1, 2, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HAS_BOOK, true));
        plan.set(7, 1, 2, Blocks.END_PORTAL_FRAME.defaultBlockState().setValue(BlockStateProperties.EYE, true));
        plan.set(8, 1, 2, Blocks.CAKE.defaultBlockState());
        plan.set(4, 1, 1, Blocks.PINK_PETALS.defaultBlockState());
        plan.set(4, 2, 0, Blocks.SPAWNER.defaultBlockState());
        plan.set(5, 2, 0, Blocks.COMMAND_BLOCK.defaultBlockState());
        plan.set(6, 2, 0, Blocks.BEDROCK.defaultBlockState());
        return plan;
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(id));
    }

    private void builderMixture() throws Exception {
        BlockPos station = station(-8, 10, 3);
        String name = save(mixture());
        for (int turn = 0; turn < 8; turn++) {
            int turns = turn & 3;
            boolean mirrored = turn >= 4;
            BlockPos corner = lab.offset(-5, 0, -6);
            Map<Item, Integer> needed = onServer(() -> {
                Builder builder = build(station, name, corner, true, turns, mirrored);
                Map<Item, Integer> all = new HashMap<>(builder.needed());
                all.keySet().removeAll(Set.of(Items.SPAWNER, Items.COMMAND_BLOCK, Items.BEDROCK, Items.END_PORTAL_FRAME));
                all.forEach((item, count) -> deliver(builder, item, count / 2)); // the rest comes later
                go(station);
                return all;
            });
            fast(15, () -> false);
            onServer(() -> {
                Builder builder = builder(station);
                expect(!builder.isDone() && builder.settings().running(), "it waits for what is missing: " + builder.status());
                needed.forEach((item, count) -> deliver(builder, item, count - count / 2));
                return null;
            });
            fast(40, () -> false);
            onServer(() -> {
                Map<Item, Integer> left = items();
                expect(left.isEmpty(), "turned " + turns + (mirrored ? " and mirrored" : "") + ", exactly the material is used up, left are " + left);
                int wrong = wrong(builder(station));
                expect(wrong == 4, "all but the four blocks nobody has is there, wrong are " + wrong);
                BlockPos.betweenClosed(corner, corner.offset(9, 3, 9)).forEach(pos -> {
                    BlockState state = level().getBlockState(pos);
                    expect(!state.is(Blocks.SPAWNER) && !state.is(Blocks.COMMAND_BLOCK) && !state.is(Blocks.BEDROCK), "there is " + state);
                    expect(!(level().getBlockEntity(pos) instanceof Container container) || container.isEmpty(), "something is in " + state);
                });
                // Everything comes down again, and gives back at most what was put in
                Builder builder = builder(station);
                builder.change(grid(), builder.settings().running(false));
                Map<Item, Integer> back = blocks(corner, corner.offset(8, 2, 8));
                back.forEach((item, count) -> expect(count <= needed.getOrDefault(item, item == Items.DIRT ? 99 : 0), "out come " + count + " " + item + ", in went " + needed.get(item)));
                fill(corner, corner.offset(9, 3, 9), Blocks.AIR.defaultBlockState());
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                return null;
            });
        }
    }

    /** Things that go wrong while the drones work. */
    private void builderTrouble() throws Exception {
        // The upper half of a door, the head of a bed: something is there already
        BlockPos station = station(-8, 10, 4);
        Blueprint plan = new Blueprint(5, 2, 1);
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        for (int x = 0; x < 2; x++) {
            plan.set(x * 4, 0, 0, door);
            plan.set(x * 4, 1, 0, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        }
        BlockState bed = block("red_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        plan.set(1, 0, 0, bed.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
        plan.set(2, 0, 0, bed.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        String halves = save(plan);
        BlockPos corner = lab.offset(0, 0, -5);
        BlockPos battery = place(Machine.SMALL_BATTERY, 4, 1, -5, 700);
        for (boolean clearing : new boolean[] {false, true}) {
            onServer(() -> {
                fill(corner, corner.offset(3, 1, 0), Blocks.AIR.defaultBlockState());
                set(corner.above(), Blocks.CHEST.defaultBlockState());
                chest(corner.above()).setItem(0, new ItemStack(Items.DIAMOND, 7));
                set(corner.east(2), Blocks.BARREL.defaultBlockState());
                chest(corner.east(2)).setItem(0, new ItemStack(Items.DIAMOND, 8));
                Builder builder = build(station, halves, corner, clearing, 0, false);
                deliver(builder, Items.OAK_DOOR, 2);
                deliver(builder, block("red_bed").asItem(), 1);
                go(station);
                return null;
            });
            fast(20, () -> builder(station).isDone());
            onServer(() -> {
                expect(level().getBlockState(corner.above()).is(Blocks.CHEST) && items().getOrDefault(Items.DIAMOND, 0) == 15,
                    "no half of a door or bed replaces a chest: " + level().getBlockState(corner.above()) + " " + items());
                expect(device(battery) != null && !isAir(battery), "or a machine");
                expect(items().getOrDefault(Items.OAK_DOOR, 0) == 2, "and no door is used up for that: " + items());
                note("halves: " + builder(station).status() + " " + builder(station).report());
                builder(station).change(grid(), builder(station).settings().running(false));
                for (BlockPos pos : new BlockPos[] {corner.above(), corner.east(2)}) {
                    if (chest(pos) != null) {
                        chest(pos).clearContent();
                    }
                }
                for (int i = 1; i <= 4; i++) {
                    chest(station.above(i)).clearContent();
                }
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                return null;
            });
        }
        onServer(() -> {
            fill(corner, corner.offset(4, 1, 0), Blocks.AIR.defaultBlockState());
            return null;
        });
        pause(1300);
        halvesTurned(station);
        // The barrel with the material is broken, the electricity is cut, the station is broken
        Blueprint cube = new Blueprint(8, 8, 8);
        for (int i = 0; i < 512; i++) {
            cube.set(i % 8, i / 64, i % 64 / 8, (i % 3 == 0 ? Blocks.BRICKS : Blocks.OAK_PLANKS).defaultBlockState());
        }
        String cubes = save(cube);
        BlockPos at = lab.offset(1, 0, -9);
        BlockPos end = at.offset(7, 7, 7);
        Map<Item, Integer> all = onServer(() -> {
            entities(ItemEntity.class).forEach(ItemEntity::discard);
            Builder builder = build(station, cubes, at, true, 0, false);
            builder.needed().forEach((item, count) -> deliver(builder, item, count));
            go(station);
            return sum(items(), blocks(at, end));
        });
        for (int i = 0; i < 4; i++) {
            int barrel = 4 - i;
            pause(1300);
            onServer(() -> {
                level().destroyBlock(station.above(barrel), true); // what was in it lies around
                Map<Item, Integer> now = sum(items(), blocks(at, end));
                now.merge(Items.BARREL, -4 + barrel - 1, Integer::sum);
                now.values().removeIf(count -> count == 0);
                expect(now.equals(all), "a barrel is broken while they build: " + change(all, now));
                return null;
            });
        }
        pause(1500);
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            now.remove(Items.BARREL);
            expect(now.equals(all), "without chests nothing goes on, and nothing is lost: " + change(all, now));
            expect(builder(station).status().startsWith("Put a chest"), "and the window says why: " + builder(station).status());
            for (int i = 1; i <= 4; i++) {
                set(station.above(i), Blocks.BARREL.defaultBlockState());
            }
            for (ItemEntity entity : entities(ItemEntity.class)) {
                if (entity.getItem().getItem() != Items.BARREL) {
                    builder(station).deliver(entity.getItem().copy());
                }
                entity.discard();
            }
            set(station.west(), Blocks.AIR.defaultBlockState()); // the battery
            return null;
        });
        pause(4000); // drones on their way still bring what they carry
        int stopped = onServer(() -> blocks(at, end).values().stream().mapToInt(count -> count).sum());
        pause(1500);
        onServer(() -> {
            int now = blocks(at, end).values().stream().mapToInt(count -> count).sum();
            expect(now == stopped, "without electricity they stop: " + stopped + " " + now);
            entities(ItemEntity.class).forEach(ItemEntity::discard);
            return null;
        });
        waitFor("the window to say that electricity is missing", 15, () -> onServer(() -> builder(station).status().equals("Not enough electricity")));
        place(Machine.VAULT, -9, 0, 10, 1_000_000);
        pause(2000);
        // Leave the world in the middle of it
        int before = onServer(() -> blocks(at, end).values().stream().mapToInt(count -> count).sum());
        rejoin();
        expect(fast(60, () -> builder(station).isDone()), "it goes on after the world was opened again");
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            expect(before < 512 && wrong(builder(station)) == 0 && now.equals(all), "with everything there: " + before + " " + change(all, now));
            return null;
        });
        // Two stations with the same chests build at the same place, and one is broken on the way
        BlockPos other = place(Machine.BUILDER, -8, 1, 11, 0);
        onServer(() -> {
            fill(at, end, Blocks.AIR.defaultBlockState());
            for (BlockPos one : new BlockPos[] {station, other}) {
                build(one, cubes, at, true, 0, false);
            }
            Builder builder = builder(station);
            builder.needed().forEach((item, count) -> deliver(builder, item, count));
            go(station);
            go(other);
            return null;
        });
        pause(4000);
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            expect(now.equals(all), "two at once: " + change(all, now));
            hand(tool(SuperTool.Kind.PICKAXE, 2));
            player().setPos(Compat.center(other).add(0, 1, 0));
            player().gameMode.destroyBlock(other);
            hand(ItemStack.EMPTY);
            return null;
        });
        expect(fast(60, () -> builder(station).isDone()), "the first one goes on alone");
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            expect(now.remove(PowerItems.item(Machine.BUILDER)) == 1, "a broken station is one item");
            expect(wrong(builder(station)) == 0 && now.equals(all), "and in the end everything is there: " + change(all, now));
            return null;
        });
        // Clearing: what is dug comes into the chests, chests and machines stay, and turning is free
        onServer(() -> {
            entities(ItemEntity.class).forEach(ItemEntity::discard);
            Blueprint empty = new Blueprint(8, 8, 8);
            for (int i = 0; i < 512; i++) {
                empty.set(i % 8, i / 64, i % 64 / 8, Blocks.AIR.defaultBlockState());
            }
            set(at.offset(3, 3, 3), Blocks.CHEST.defaultBlockState());
            chest(at.offset(3, 3, 3)).setItem(5, new ItemStack(Items.DIAMOND, 11));
            build(station, save(empty), at, true, 0, false);
            return null;
        });
        BlockPos inside = place(Machine.SMALL_BATTERY, 5, 4, -5, 900);
        Map<Item, Integer> full = onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            // Barrels that are nearly full, so that much has to wait
            for (int i = 1; i <= 4; i++) {
                for (int slot = 0; slot < 27; slot++) {
                    if (i > 1 || slot > 3) {
                        chest(station.above(i)).setItem(slot, new ItemStack(Items.STONE, 64));
                    }
                }
            }
            go(station);
            return now;
        });
        fast(20, () -> false);
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            now.remove(Items.STONE);
            expect(now.equals(full), "with full chests nothing is lost: " + change(full, now));
            expect(builder(station).status().equals("The chests are full"), "the window says " + builder(station).status());
            for (int i = 2; i <= 4; i++) {
                chest(station.above(i)).clearContent();
            }
            return null;
        });
        expect(fast(60, () -> builder(station).isDone()), "with room it goes on");
        onServer(() -> {
            Map<Item, Integer> now = sum(items(), blocks(at, end));
            now.remove(Items.STONE);
            expect(now.equals(full), "clearing gives back what was built: " + change(full, now));
            expect(chest(at.offset(3, 3, 3)).getItem(5).getCount() == 11 && device(inside) != null && !isAir(inside), "chests and machines stay");
            chest(at.offset(3, 3, 3)).clearContent();
            return null;
        });
    }

    /** Something of the same kind is there already: turning it is free, but it must not become more, or new again. */
    private void halvesTurned(BlockPos station) throws Exception {
        BlockPos at = lab.offset(0, 0, -5);
        BlockPos end = at.offset(9, 3, 3);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState();
        BlockState upper = door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        BlockState foot = block("red_bed").defaultBlockState().setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);
        BlockState head = foot.setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        BlockState shelf = Blocks.CHISELED_BOOKSHELF.defaultBlockState();
        Blueprint plan = new Blueprint(10, 4, 4);
        plan.set(0, 1, 0, door); // one higher than the door that is there
        plan.set(0, 2, 0, upper);
        plan.set(2, 0, 1, foot.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)); // was to the south
        plan.set(3, 0, 1, head.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        plan.set(5, 0, 0, door.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        plan.set(5, 1, 0, upper.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        plan.set(6, 0, 0, Blocks.CAKE.defaultBlockState());
        plan.set(7, 0, 0, shelf.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        for (int z = 0; z < 4; z++) {
            plan.set(9, 0, z, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        }
        plan.set(7, 0, 2, Blocks.POWDER_SNOW.defaultBlockState());
        plan.set(7, 0, 3, Blocks.POWDER_SNOW.defaultBlockState());
        String name = save(plan);
        for (boolean clearing : new boolean[] {false, true}) {
            String how = clearing ? "clearing" : "keeping";
            Map<Item, Integer> all = onServer(() -> {
                set(at, door);
                set(at.above(), upper);
                set(at.offset(2, 0, 1), foot.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
                set(at.offset(2, 0, 2), head.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
                set(at.offset(5, 0, 0), door);
                set(at.offset(5, 1, 0), upper);
                set(at.offset(6, 0, 0), Blocks.CAKE.defaultBlockState().setValue(BlockStateProperties.BITES, 4));
                set(at.offset(7, 0, 0), shelf.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
                chest(at.offset(7, 0, 0)).setItem(2, new ItemStack(Items.ENCHANTED_BOOK));
                for (int z = 0; z < 4; z++) {
                    set(at.offset(9, 0, z), Blocks.OAK_STAIRS.defaultBlockState());
                }
                Builder builder = build(station, name, at, clearing, 0, false);
                expect(!builder.needed().containsKey(Items.OAK_STAIRS) , how + ": what only has to be turned is not needed: " + builder.needed());
                deliver(builder, Items.IRON_DOOR, 3);
                deliver(builder, block("red_bed").asItem(), 3);
                deliver(builder, Items.CAKE, 1);
                deliver(builder, Items.POWDER_SNOW_BUCKET, 2);
                go(station);
                return sum(items(), blocks(at, end));
            });
            fast(20, () -> builder(station).isDone());
            onServer(() -> {
                note(how + " and turning: " + builder(station).status() + " " + builder(station).report());
                BlockState eaten = level().getBlockState(at.offset(6, 0, 0));
                expect(eaten.is(Blocks.CAKE) && eaten.getValue(BlockStateProperties.BITES) == 4, how + ": an eaten cake is not new again: " + eaten);
                BlockState books = level().getBlockState(at.offset(7, 0, 0));
                expect(books.is(Blocks.CHISELED_BOOKSHELF) && books.getValue(BlockStateProperties.SLOT_2_OCCUPIED) && chest(at.offset(7, 0, 0)).getItem(2).is(Items.ENCHANTED_BOOK), how + ": the book is still seen: " + books);
                expect(level().getBlockState(at.offset(9, 0, 3)).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST, how + ": stairs are turned");
                expect(level().getBlockState(at.offset(5, 1, 0)).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST, how + ": both halves of a door are turned");
                Map<Item, Integer> now = sum(items(), blocks(at, end));
                expect(now.getOrDefault(Items.POWDER_SNOW_BUCKET, 0) + now.getOrDefault(Items.BUCKET, 0) == 2, how + ": the buckets of powder snow come back: " + now);
                for (Item item : new Item[] {Items.BUCKET, Items.POWDER_SNOW_BUCKET, Items.ENCHANTED_BOOK}) {
                    now.remove(item);
                    all.remove(item);
                }
                now.forEach((item, count) -> expect(count <= all.getOrDefault(item, 0), how + ": there are " + count + " " + item + " and there were " + all.get(item)));
                note(how + " and turning changes " + change(all, now));
                Builder builder = builder(station);
                builder.change(grid(), builder.settings().running(false));
                chest(at.offset(7, 0, 0)).clearContent();
                fill(at, end, Blocks.AIR.defaultBlockState());
                for (int i = 1; i <= 4; i++) {
                    chest(station.above(i)).clearContent();
                }
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                return null;
            });
        }
    }

    /** In water, around a player and a cow who stand in the way, at the top of the world. */
    private void builderPlaces() throws Exception {
        BlockPos station = station(-8, 10, 2);
        Blueprint cube = new Blueprint(5, 4, 5);
        for (int i = 0; i < 100; i++) {
            int x = i % 5;
            int z = i % 25 / 5;
            cube.set(x, i / 25, z, x == 0 || x == 4 || z == 0 || z == 4 ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        String name = save(cube);
        BlockPos corner = lab.offset(0, 0, -5);
        net.minecraft.world.entity.animal.cow.Cow cow = onServer(() -> {
            fill(corner.offset(-1, 0, -1), corner.offset(5, 0, 5), Blocks.WATER.defaultBlockState());
            net.minecraft.world.entity.animal.cow.Cow one = net.minecraft.world.entity.EntityTypes.COW.create(level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            one.setPos(corner.getX() + 0.5, corner.getY(), corner.getZ() + 2.5);
            one.setNoAi(true);
            level().addFreshEntity(one);
            player().teleportTo(corner.getX() + 0.5, corner.getY(), corner.getZ() + 1.5); // so that the client knows it as well
            return one;
        });
        pause(700);
        onServer(() -> {
            expect(player().blockPosition().equals(corner.offset(0, 0, 1)), "the player stands in the way, at " + player().position());
            Builder builder = build(station, name, corner, true, 0, false);
            deliver(builder, Items.GLASS, 64);
            go(station);
            return null;
        });
        expect(fast(40, () -> builder(station).status().contains("Somebody stands in the way")), "it says that somebody stands in the way: " + onServer(() -> builder(station).status()));
        onServer(() -> {
            expect(!builder(station).isDone(), "it waits for the player and the cow");
            for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(4, 3, 4))) {
                BlockPos cell = pos.subtract(corner);
                boolean stands = cell.getX() == 0 && cell.getY() < 2 && (cell.getZ() == 1 || cell.getZ() == 2);
                boolean wall = cube.get(cell.getX(), cell.getY(), cell.getZ()).is(Blocks.GLASS);
                expect(!wall || level().getBlockState(pos).is(Blocks.GLASS) != stands, (stands ? "no glass where somebody stands, at " : "glass everywhere else, at ") + cell);
            }
            player().teleportTo(corner.getX() - 0.5, corner.getY(), corner.getZ() + 1.5);
            cow.setPos(corner.getX() - 0.5, corner.getY(), corner.getZ() + 2.5);
            return null;
        });
        expect(fast(40, () -> builder(station).isDone()), "it builds in water, and goes on when the player and the cow have stepped aside");
        onServer(() -> {
            expect(player().isAlive() && player().getHealth() > 10, "the player is not hurt: " + player().getHealth());
            note("in water: " + wrong(builder(station)) + " blocks are not as wanted (water stays where air is wanted), glass left " + items() + ", the cow " + (cow.isAlive() ? "lives" : "is dead"));
            for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(4, 3, 4))) {
                boolean wall = cube.get(pos.getX() - corner.getX(), pos.getY() - corner.getY(), pos.getZ() - corner.getZ()).is(Blocks.GLASS);
                expect(!wall || level().getBlockState(pos).is(Blocks.GLASS), "glass at " + pos.subtract(corner));
            }
            cow.discard();
            clean();
            return null;
        });
        BlockPos again = station(-8, 10, 2);
        int top = onServer(() -> {
            Builder builder = build(again, name, new BlockPos(corner.getX(), level().getMaxY() - 1, corner.getZ()), true, 0, false);
            deliver(builder, Items.GLASS, 64);
            go(again);
            return level().getMaxY();
        });
        expect(fast(40, () -> builder(again).isDone()), "at the top of the world it finishes, too: " + onServer(() -> builder(again).status()));
        onServer(() -> {
            int glass = blocks(new BlockPos(corner.getX(), top - 1, corner.getZ()), new BlockPos(corner.getX() + 4, top, corner.getZ() + 4)).size();
            int placed = 0;
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(corner.getX(), top - 1, corner.getZ()), new BlockPos(corner.getX() + 4, top, corner.getZ() + 4))) {
                placed += level().getBlockState(pos).is(Blocks.GLASS) ? 1 : 0;
                set(pos.immutable(), Blocks.AIR.defaultBlockState());
            }
            expect(placed == 32 && items().getOrDefault(Items.GLASS, 0) == 32 && glass == 0, "two layers fit: " + placed + ", left " + items());
            // Broken settings of an old or damaged file
            for (String choice : new String[] {"run;clear;2;0;plain;1;2;3", "run;clear;x;0;plain;1;2;3;design:cottage", "run;clear;2;9;plain;1;2;3;design:nothing", ";;;;;;;;", "run;clear;999;0;plain;1;2;3;design:cottage"}) {
                try {
                    Builder.Settings.of(deviceWith(choice));
                } catch (RuntimeException e) {
                    note("the settings " + choice + " stop it: " + e);
                } finally {
                    devices().get(0).choice = "";
                }
            }
            return null;
        });
    }

    private Device deviceWith(String choice) {
        Device device = devices().get(0);
        device.choice = choice;
        return device;
    }

    /** Each of our own designs, turned and mirrored, with exactly the material that the window asks for. */
    private int shapes(BlockPos from, BlockPos to) {
        return level().getEntitiesOfClass(net.minecraft.world.entity.Display.class, AABB.encapsulatingFullBlocks(from, to).inflate(12)).stream()
            .filter(display -> display.entityTags().contains("bmm_shape")).toList().size();
    }

    /** From one place to another as fast as somebody flies, so that land is loaded and left on the way. */
    private void walk(BlockPos from, BlockPos to, Set<String> seen, BlockPos station) throws Exception {
        int steps = (int) Math.sqrt(from.distSqr(to)) / 8;
        for (int i = 0; i <= steps; i++) {
            double part = (double) i / steps;
            onServer(() -> {
                Compat.teleport(player(), level(), from.getX() + 0.5 + part * (to.getX() - from.getX()), from.getY() + 8, from.getZ() + 0.5 + part * (to.getZ() - from.getZ()));
                seen.add(builder(station).status().replaceAll("-?[0-9]+", "#"));
                return null;
            });
            pause(100);
        }
    }

    /** A building over several chunks, 600 blocks from its station and from the player, who comes, goes, cuts the power and closes the world. */
    private void buildingFarAway() throws Exception {
        Blueprint plan = new Blueprint(40, 4, 10);
        for (int x = 0; x < 40; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 10; z++) {
                    plan.set(x, y, z, Blocks.BRICKS.defaultBlockState());
                }
            }
        }
        String wall = save(plan);
        BlockPos station = station(-8, 10, 4);
        BlockPos at = lab.offset(600, 0, 3);
        BlockPos end = at.offset(39, 3, 9);
        Set<String> seen = new java.util.TreeSet<>();
        Map<Item, Integer> all = onServer(() -> {
            player().setGameMode(GameType.SPECTATOR);
            expect(!level().hasChunkAt(at) && !level().hasChunkAt(end), "the land of the building is not loaded at first");
            Builder builder = build(station, wall, at, true, 0, false);
            deliver(builder, Items.BRICKS, 1700);
            go(station);
            return items();
        });
        // Nobody is there at all
        waitFor("the first blocks far away", 40, () -> onServer(() -> {
            seen.add(builder(station).status().replaceAll("-?[0-9]+", "#"));
            return level().hasChunkAt(at) && level().getBlockState(at.offset(5, 0, 0)).is(Blocks.BRICKS);
        }));
        BlockPos beyond = at.offset(0, 0, 420);
        walk(at, beyond, seen, station);
        int away = onServer(() -> blocks(at, end).getOrDefault(Items.BRICKS, 0));
        walk(beyond, at, seen, station);
        pause(1500);
        onServer(() -> {
            int now = blocks(at, end).getOrDefault(Items.BRICKS, 0);
            note("walking away and back: " + away + " blocks at the far end, " + now + " after coming back, " + shapes(at, end) + " things to see there, " + seen);
            expect(now > away && away > 0, "they go on while nobody is near");
            Map<Item, Integer> together = sum(items(), blocks(at, end));
            expect(together.equals(all), "walking away and back changes " + change(all, together));
            return null;
        });
        int normal = onServer(() -> shapes(at, end));
        // Without a source of electricity the grid lets go of the land in the middle of the work
        int left = onServer(() -> {
            set(station.west(), Blocks.AIR.defaultBlockState());
            return blocks(at, end).getOrDefault(Items.BRICKS, 0);
        });
        onServer(() -> {
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY() + 8, lab.getZ() + 0.5);
            return null;
        });
        waitFor("the land to be given up", 60, () -> onServer(() -> !level().hasChunkAt(at) && !level().hasChunkAt(end)));
        note("the land is not loaded any more, with " + left + " blocks standing");
        pause(3000);
        place(Machine.VAULT, -9, 0, 10, 5_000_000);
        waitFor("the drones to go on", 40, () -> onServer(() -> level().hasChunkAt(at) && level().hasChunkAt(end) && blocks(at, end).getOrDefault(Items.BRICKS, 0) > left));
        onServer(() -> {
            Compat.teleport(player(), level(), at.getX() + 0.5, at.getY() + 8, at.getZ() + 0.5);
            return null;
        });
        waitFor("the building", 30, () -> onServer(() -> level().isPositionEntityTicking(at) && level().isPositionEntityTicking(end)));
        pause(1500);
        onServer(() -> {
            entities(ItemEntity.class).stream().filter(entity -> entity.getItem().is(PowerItems.item(Machine.VAULT))).forEach(ItemEntity::discard);
            expect(!builder(station).isDone(), "it is still building");
            expect(Math.abs(shapes(at, end) - normal) <= 1, "no second drones and frames after the land was given up: " + shapes(at, end) + " instead of " + normal);
            return null;
        });
        // The world is closed while somebody is there, and opened again
        rejoin();
        pause(1500);
        onServer(() -> {
            expect(!builder(station).isDone(), "and still after the world was opened again: " + builder(station).status());
            expect(Math.abs(shapes(at, end) - normal) <= 1, "no second drones and frames after opening the world: " + shapes(at, end) + " instead of " + normal);
            return null;
        });
        waitFor("the end", 90, () -> onServer(() -> builder(station).isDone()));
        pause(1500);
        onServer(() -> {
            expect(wrong(builder(station)) == 0, "the wall stands: " + builder(station).report());
            expect(shapes(at, end) == 0, "nothing is left to see: " + shapes(at, end));
            return null;
        });
        Map<Item, Integer> bricks = onServer(() -> new HashMap<>(blocks(at, end)));
        onServer(() -> {
            fill(at, end, Blocks.AIR.defaultBlockState());
            Compat.teleport(player(), level(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
            return null;
        });
        waitFor("the way back", 30, () -> onServer(() -> level().isPositionEntityTicking(lab)));
        pause(1500);
        onServer(() -> {
            Map<Item, Integer> together = sum(only(items(), Items.BRICKS), bricks);
            expect(together.equals(only(all, Items.BRICKS)), "nothing is lost or made far away: " + change(only(all, Items.BRICKS), together));
            expect(shapes(station, station) == 0, "no drone is left at the station: " + shapes(station, station));
            return null;
        });
    }

    /** Lines of the save file are changed while the world is closed. */
    private void damaged(boolean contents) throws Exception {
        BlockPos builder = station(3, 0, 2);
        BlockPos drill = place(Machine.DRILL, 4, 0, 0, 0);
        BlockPos teleporter = place(Machine.TELEPORTER, 5, 0, 0, 1000);
        BlockPos miner = place(Machine.MINER, 6, 0, 0, 0);
        BlockPos furnace = place(Machine.FURNACE, 7, 0, 0, 0);
        BlockPos farm = place(Machine.FARM, 8, 0, 0, 0);
        BlockPos good = place(Machine.MINER, 9, 0, 0, 0);
        onServer(() -> {
            set(drill.above(), Blocks.BARREL.defaultBlockState());
            fill(farm.offset(0, -1, 1), farm.offset(2, -1, 3), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
            set(farm.offset(1, -1, 2), Blocks.WATER.defaultBlockState()); // or it dries out and becomes dirt
            grid().choose(device(good), "coal");
            device(good).name = "Good one";
            return null;
        });
        pause(1500);
        java.nio.file.Path file = Compat.worldFolder(client.getSingleplayerServer()).resolve(BetterMinecraftMod.ID).resolve("electricity.tsv").toAbsolutePath();
        String world = Compat.worldFolder(client.getSingleplayerServer()).normalize().getFileName().toString();
        onClient(() -> {
            client.disconnectFromWorld(net.minecraft.network.chat.Component.empty());
            return null;
        });
        waitFor("the menu", 60, () -> client.level == null && client.getSingleplayerServer() == null);
        Map<BlockPos, String[]> changes = new HashMap<>(); // what is chosen, what is inside, what is ready
        if (contents) {
            changes.put(builder, new String[] {"", "", "bricks=5 nonsense=3"});
            changes.put(drill, new String[] {"5,10,all,run", "", "nonsense=3 diamond=4"});
            changes.put(miner, new String[] {"iron", "", "nonsense=3 diamond=5 coal=-7"});
            changes.put(furnace, new String[] {"", "diamond=6 nonsense=2 raw_iron=3", "nonsense=1"});
            changes.put(farm, new String[] {"", "diamond=7 nonsense=2 wheat_seeds=5", "nonsense=1"});
        } else {
            changes.put(builder, new String[] {"run;clear;x;0;plain;1;2;3;design:cottage", "", ""});
            changes.put(drill, new String[] {"5,x,all,run", "", ""});
            changes.put(teleporter, new String[] {"12,x", "", ""});
            changes.put(miner, new String[] {"nonsense", "", ""});
        }
        List<String> lines = new ArrayList<>();
        int changed = 0;
        for (String line : java.nio.file.Files.readAllLines(file)) {
            String[] f = line.split("\t", -1);
            String[] change = f[0].equals("device") ? changes.get(new BlockPos(Integer.parseInt(f[3]), Integer.parseInt(f[4]), Integer.parseInt(f[5]))) : null;
            if (change != null) {
                System.arraycopy(change, 0, f, 9, 3);
                changed++;
            }
            lines.add(String.join("\t", f));
        }
        expect(changed == changes.size(), "all lines are changed: " + changed);
        java.nio.file.Files.write(file, lines);
        onClient(() -> {
            client.createWorldOpenFlows().openWorld(world, () -> { });
            return null;
        });
        waitFor("the world again", 120, () -> client.player != null && client.getSingleplayerServer() != null
            && !client.getSingleplayerServer().getPlayerList().getPlayers().isEmpty() && client.gui.screen() == null);
        pause(14_000); // a miner looks for something every ten seconds
        onServer(() -> {
            expect(grid() != null && device(good) != null && device(good).choice.equals("coal") && device(good).name.equals("Good one") && device(good).isActive(), "the other machines work as before");
            if (contents) {
                note("contents: " + List.of(device(builder).out, device(drill).out, device(miner).out, device(furnace).in, device(furnace).out, device(farm).in, device(farm).out, items()));
                Map<Item, Integer> all = items();
                expect(all.getOrDefault(Items.DIAMOND, 0) == 4 + 5 + 6 + 7 && all.getOrDefault(Items.BRICKS, 0) == 5, "what exists is still there: " + all);
                expect(all.getOrDefault(Items.IRON_INGOT, 0) + all.getOrDefault(Items.RAW_IRON, 0) >= 3 && all.getOrDefault(Items.IRON_INGOT, 0) > 0, "the furnace works: " + all);
                expect(level().getBlockState(farm.offset(0, 0, 1)).is(Blocks.WHEAT), "the farm sows: " + device(farm).in + " on " + level().getBlockState(farm.offset(0, -1, 1)));
            } else {
                expect(!builder(builder).settings().running() && builder(builder).settings().name().isEmpty() && builder(builder).status().equals("Choose a blueprint first"), "the station begins anew: " + builder(builder).settings());
                expect(drill(drill).settings().equals(new Drill.Settings(5, 10, true, false)), "the drill begins anew: " + drill(drill).settings());
                expect(device(miner).choice.isEmpty(), "the miner waits for a choice: " + device(miner).choice);
            }
            return null;
        });
        // The windows of all of them, and choosing anew
        for (BlockPos pos : new BlockPos[] {builder, drill, teleporter, miner, furnace, farm}) {
            onServer(() -> {
                String name = device(pos).machine.title;
                try {
                    betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(pos));
                    AbstractContainerMenu menu = player().containerMenu;
                    expect(menu != player().inventoryMenu, "the window of the " + name + " opens");
                    if (pos.equals(teleporter)) {
                        String here = "Teleport to " + pos.getX() + ", " + pos.getZ();
                        expect(contents || menu.slots.stream().anyMatch(slot -> slot.getItem().getHoverName().getString().equals(here)), "the teleporter begins at its own place");
                    }
                } catch (RuntimeException e) {
                    expect(false, "the window of the " + name + ": " + e);
                }
                player().closeContainer();
                return null;
            });
        }
        onServer(() -> {
            clean();
            return null;
        });
    }

    private void builderDesigns() throws Exception {
        int number = 0;
        for (Designs design : Designs.values()) {
            int turns = number % 4;
            boolean mirrored = number % 2 == 1;
            number++;
            BlockPos station = station(-20, 20, 18);
            BlockPos corner = lab.offset(-26, 40, -26);
            Map<Item, Integer> needed = onServer(() -> {
                fill(lab.offset(-20 - 1, 19, 20), lab.offset(-20, 19, 21), Blocks.AIR.defaultBlockState());
                fill(corner.offset(-1, -1, -1), corner.offset(55, -1, 55), Blocks.DIRT.defaultBlockState());
                Builder builder = build(station, Library.BUILT_IN + design.id, corner, true, turns, mirrored);
                Map<Item, Integer> all = new HashMap<>(builder.needed());
                all.forEach((item, count) -> deliver(builder, item, count));
                expect(entities(ItemEntity.class).isEmpty(), "the barrels are large enough for " + design.id);
                go(station);
                return all;
            });
            long start = System.nanoTime();
            boolean done = fast(1200, () -> builder(station).isDone());
            onServer(() -> {
                Builder builder = builder(station);
                Map<Item, Integer> left = items();
                left.remove(Items.WATER_BUCKET);
                expect(done && wrong(builder) == 0, design.id + " stands, turned " + turns + (mirrored ? ", mirrored" : "") + ": " + builder.status() + " " + builder.report());
                expect(left.isEmpty(), design.id + " needs exactly what the window says, left are " + left + " of " + needed.size() + " kinds");
                note(design.id + ": " + builder.report() + ", " + (System.nanoTime() - start) / 1_000_000 + " ms");
                fill(corner, corner.offset(55, 45, 55), Blocks.AIR.defaultBlockState());
                fill(station.west(), station, Blocks.AIR.defaultBlockState());
                for (int i = 1; i <= 18; i++) {
                    if (chest(station.above(i)) != null) {
                        chest(station.above(i)).clearContent();
                    }
                    set(station.above(i), Blocks.AIR.defaultBlockState());
                }
                level().getEntitiesOfClass(ItemEntity.class, new AABB(lab).inflate(100)).forEach(ItemEntity::discard);
                return null;
            });
            pause(1200);
            onServer(() -> {
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                return null;
            });
        }
        onServer(() -> {
            fill(lab.offset(-27, 39, -27), lab.offset(29, 39, 29), Blocks.AIR.defaultBlockState());
            return null;
        });
    }

    // --- 5.12, 5.19

    private void corners(BlockPos from, BlockPos to) {
        ItemStack stack = new ItemStack(PowerItems.surveyor());
        Compat.setMark(stack, "corners:" + Compat.dimension(level()) + ";" + from.getX() + "," + from.getY() + "," + from.getZ() + ";" + to.getX() + "," + to.getY() + "," + to.getZ());
        hand(stack);
    }

    /** Saves what is between two corners through the window. Returns the new files. */
    private List<String> survey(BlockPos from, BlockPos to, String name, Section meanwhile) throws Exception {
        List<String> before = Library.files();
        onServer(() -> {
            corners(from, to);
            player().setShiftKeyDown(true);
            PowerItems.surveyor().use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
            player().setShiftKeyDown(false);
            return null;
        });
        if (meanwhile != null) {
            meanwhile.run();
        }
        onServer(() -> {
            if (player().containerMenu instanceof net.minecraft.world.inventory.AnvilMenu menu) {
                menu.setItemName(name);
                menu.clicked(2, 0, ContainerInput.PICKUP, player());
            }
            return null;
        });
        pause(400);
        List<String> after = new ArrayList<>(Library.files());
        after.removeAll(before);
        files.addAll(after);
        onServer(() -> {
            player().closeContainer();
            return null;
        });
        return after;
    }

    private void surveyor() throws Exception {
        onServer(() -> {
            set(lab, Blocks.CHEST.defaultBlockState());
            chest(lab).setItem(0, new ItemStack(Items.DIAMOND, 64));
            chest(lab).setItem(1, new ItemStack(Items.NETHERITE_INGOT, 64));
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
            set(lab.east(), Blocks.SHULKER_BOX.defaultBlockState());
            chest(lab.east()).setItem(0, new ItemStack(Items.DIAMOND, 33));
            set(lab.east(2), Furniture.block("oak", Furniture.Kind.WARDROBE).defaultBlockState());
            chest(lab.east(2)).setItem(0, new ItemStack(Items.DIAMOND, 34));
            set(lab.east(3), Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HAS_BOOK, true));
            set(lab.east(4), Blocks.JUKEBOX.defaultBlockState());
            set(lab.east(5), Blocks.DECORATED_POT.defaultBlockState());
            set(lab.east(6), Blocks.WATER_CAULDRON.defaultBlockState());
            return null;
        });
        List<String> one = survey(lab, lab, "One", null);
        expect(one.size() == 1 && Library.load(one.get(0)).size() == 1, "two times the same corner is one block: " + one);
        for (String name : new String[] {"One", "../../outside", "a/b\\c:d*?\"<>|", "CON", "NUL", "aux", "com1", "...", "   ", "", "x".repeat(50), "\ud83c\udff0 Castle", "\u00c4\u00d6\u00dc \u010d\u0107\u017e", "a".repeat(39) + "\ud83c\udff0", "Line\nbreak",
                "\ud801\udc37".repeat(30)}) {
            List<String> now = survey(lab, lab.above(), name, null);
            boolean good = now.size() == 1 && java.nio.file.Files.isRegularFile(Library.folder().resolve(now.get(0)));
            expect(good && Library.load(now.get(0)).size() == 2, "the name '" + name + "' gives a file that can be read: " + now);
        }
        expect(survey(lab.above(5), lab.above(8), "Air", null).isEmpty(), "there is no blueprint of nothing");
        expect(survey(lab.offset(-200, 0, 0), lab.offset(100, 0, 0), "Long", null).isEmpty(), "not more than 256 blocks");
        expect(survey(lab.offset(-100, -60, -100), lab.offset(100, 60, 100), "Large", null).isEmpty(), "not more than four million");
        expect(survey(lab.offset(5000, 0, 5000), lab.offset(5001, 0, 5001), "Far", null).isEmpty(), "not where nothing is loaded");
        expect(survey(lab.offset(0, 1000, 0), lab.offset(0, 1001, 0), "High", null).isEmpty(), "not above the world");
        // The other dimension while the window is open
        BlockPos there = lab.atY(100);
        onServer(() -> {
            nether().getChunk(there.getX() >> 4, there.getZ() >> 4);
            fill(there, there, Blocks.AIR.defaultBlockState());
            return null;
        });
        List<String> wrong = survey(lab, lab.above(), "Elsewhere", () -> {
            onServer(() -> {
                Compat.teleport(player(), nether(), there.getX() + 0.5, 130, there.getZ() + 0.5);
                return null;
            });
            pause(3000);
        });
        note("changing the dimension with the window open: " + wrong + ", " + title());
        for (String file : wrong) {
            expect(Library.load(file).get(0).is(Blocks.CHEST), "the corners belong to the dimension in which they were chosen: " + Library.load(file).get(0));
        }
        onServer(() -> {
            Compat.teleport(player(), (ServerLevel) client.getSingleplayerServer().overworld(), lab.getX() + 0.5, lab.getY() + 1, lab.getZ() + 2.5);
            return null;
        });
        waitFor("the way back", 30, () -> onServer(() -> level() == client.getSingleplayerServer().overworld()) && client.level.dimension() == net.minecraft.world.level.Level.OVERWORLD);
        pause(1500);
        // The copy of full chests is empty, and costs the chests
        List<String> copy = survey(lab, lab.east(6), "Treasure", null);
        BlockPos station = station(-8, 10, 2);
        BlockPos corner = lab.offset(0, 0, -5);
        Map<Item, Integer> before = onServer(() -> {
            Builder builder = build(station, copy.get(0), corner, true, 0, false);
            builder.needed().forEach((item, count) -> deliver(builder, item, count));
            hand(ItemStack.EMPTY);
            Map<Item, Integer> now = sum(items(), blocks(corner, corner.east(6)));
            go(station);
            return now;
        });
        expect(fast(30, () -> builder(station).isDone()), "the copy is built");
        onServer(() -> {
            Map<Item, Integer> after = items();
            for (int x = 0; x <= 6; x++) {
                expect(!(level().getBlockEntity(corner.east(x)) instanceof Container container) || container.isEmpty(), "nothing is in the copy of " + level().getBlockState(corner.east(x)));
                level().destroyBlock(corner.east(x), true);
            }
            after = items();
            before.remove(Items.BRICK); // a pot may break into its bricks
            after.remove(Items.BRICK);
            before.remove(Items.DECORATED_POT);
            after.remove(Items.DECORATED_POT);
            expect(after.equals(before), "a copy of full chests makes nothing: " + change(before, after));
            return null;
        });
    }

    // --- 5.13

    private Drill drill(BlockPos pos) {
        return Drill.of(level(), device(pos));
    }

    private void start(BlockPos pos, int size, boolean everything) {
        Drill drill = drill(pos);
        drill.change(grid(), new Drill.Settings(size, 40, everything, false));
        drill.change(grid(), new Drill.Settings(size, 40, everything, true));
    }

    private static Map<Item, Integer> only(Map<Item, Integer> all, Item... items) {
        Map<Item, Integer> some = new HashMap<>(all);
        some.keySet().retainAll(Set.of(items));
        return some;
    }

    private void drills() throws Exception {
        // A floor of ten layers in the sky, with everything in it that must stay
        BlockPos low = lab.offset(-17, -11, -17);
        BlockPos high = lab.offset(17, -2, 17);
        for (int size : Drill.SIZES) {
            BlockPos pos = drillWith(Blocks.BRICKS, 2);
            Map<Item, Integer> before = onServer(() -> {
                Map<Item, Integer> all = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
                start(pos, size, true);
                return all;
            });
            boolean done = fast(700, () -> drill(pos).depth() < low.getY() || drill(pos).isFinished());
            onServer(() -> {
                int left = 0;
                int r = size / 2;
                for (BlockPos at : BlockPos.betweenClosed(lab.offset(-r, -11, -r), lab.offset(r, -2, r))) {
                    left += isAir(at) ? 0 : 1;
                }
                Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
                expect(done && left == 0 && after.equals(before), "a shaft of " + size + ": " + left + " left, " + change(before, after) + ", " + drill(pos).status() + " at " + drill(pos).depth());
                expect(level().getBlockState(lab.offset(r + 1, -5, 0)).is(Blocks.BRICKS), "not wider than " + size);
                return null;
            });
            noDrill(pos);
        }
        // Water, lava, a chest, a machine, bedrock, a tile with contents, furniture, somebody below
        BlockPos pos = drillWith(Blocks.BRICKS, 2);
        BlockPos chest = lab.offset(1, -4, 1);
        BlockPos wardrobe = lab.offset(-1, -4, 1);
        BlockPos sign = lab.offset(-1, -4, -1);
        BlockPos machine = place(Machine.SMALL_BATTERY, 1, -5, -1, 600);
        onServer(() -> {
            set(chest, Blocks.CHEST.defaultBlockState());
            chest(chest).setItem(0, new ItemStack(Items.DIAMOND, 5));
            set(wardrobe, Furniture.block("oak", Furniture.Kind.WARDROBE).defaultBlockState());
            chest(wardrobe).setItem(0, new ItemStack(Items.DIAMOND, 6));
            set(sign, Blocks.SPAWNER.defaultBlockState());
            set(lab.offset(0, -6, 0), Blocks.BEDROCK.defaultBlockState());
            fill(lab.offset(2, -8, -1), lab.offset(3, -8, 1), Blocks.WATER.defaultBlockState());
            fill(lab.offset(-3, -8, -1), lab.offset(-2, -8, 1), Blocks.LAVA.defaultBlockState());
            fill(lab.offset(-1, -8, -1), lab.offset(1, -8, 1), Blocks.WATER.defaultBlockState());
            set(lab.offset(0, -3, 0), Blocks.DIAMOND_ORE.defaultBlockState());
            fill(lab.offset(0, -10, 0), lab.offset(0, -9, 0), Blocks.AIR.defaultBlockState());
            net.minecraft.world.entity.animal.cow.Cow cow = net.minecraft.world.entity.EntityTypes.COW.create(level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            cow.setPos(lab.getX() + 0.5, lab.getY() - 10, lab.getZ() + 0.5);
            cow.setNoGravity(true); // or it falls out of the shaft
            level().addFreshEntity(cow);
            start(pos, 3, true);
            return null;
        });
        fast(120, () -> drill(pos).depth() < low.getY());
        onServer(() -> {
            expect(chest(chest) != null && chest(chest).getItem(0).getCount() == 5 && chest(wardrobe) != null && chest(wardrobe).getItem(0).getCount() == 6, "chests and wardrobes stay");
            expect(device(machine) != null && !isAir(machine) && level().getBlockState(sign).is(Blocks.SPAWNER) && level().getBlockState(lab.offset(0, -6, 0)).is(Blocks.BEDROCK), "machines, spawners and bedrock stay");
            for (int z = -1; z <= 1; z++) {
                expect(level().getBlockState(lab.offset(2, -8, z)).getFluidState().isEmpty() && !isAir(lab.offset(2, -8, z)) && level().getBlockState(lab.offset(-2, -8, z)).getFluidState().isEmpty(),
                    "water and lava beside it are walled off: " + level().getBlockState(lab.offset(2, -8, z)) + " " + level().getBlockState(lab.offset(-2, -8, z)));
                expect(isAir(lab.offset(1, -8, z)), "and gone inside: " + level().getBlockState(lab.offset(1, -8, z)));
            }
            expect(items().getOrDefault(Items.DIAMOND, 0) == 12, "the ore gives one diamond: " + items());
            List<net.minecraft.world.entity.animal.cow.Cow> cows = entities(net.minecraft.world.entity.animal.cow.Cow.class);
            expect(cows.size() == 1 && cows.get(0).getHealth() == cows.get(0).getMaxHealth(), "the beam does not hurt anybody: " + cows);
            cows.forEach(net.minecraft.world.entity.Entity::discard);
            return null;
        });
        pause(500);
        noDrill(pos);
        // Only ores
        BlockPos picky = drillWith(Blocks.STONE, 1);
        onServer(() -> {
            fill(lab.offset(-1, -60, -1), lab.offset(1, -12, 1), Blocks.STONE.defaultBlockState()); // no coal of the terrain
            fill(lab.offset(-1, -3, -1), lab.offset(1, -3, 1), Blocks.DIAMOND_ORE.defaultBlockState());
            fill(lab.offset(-1, -5, -1), lab.offset(1, -5, 1), Blocks.COAL_ORE.defaultBlockState());
            fill(lab.offset(-1, -7, -1), lab.offset(1, -7, 1), Blocks.OBSIDIAN.defaultBlockState());
            fill(lab.offset(-1, -9, -1), lab.offset(1, -9, 1), Blocks.GRAVEL.defaultBlockState());
            start(picky, 3, false);
            return null;
        });
        fast(120, () -> drill(picky).depth() < low.getY());
        onServer(() -> {
            Map<Item, Integer> kept = items();
            note("a drill that keeps only what is worth something kept " + kept);
            expect(kept.getOrDefault(Items.DIAMOND, 0) == 9 && kept.getOrDefault(Items.COAL, 0) == 9 && kept.getOrDefault(Items.OBSIDIAN, 0) == 9 && !kept.containsKey(Items.COBBLESTONE), "it throws only cheap things away: " + kept);
            return null;
        });
        noDrill(picky);
        // No room, no chest, the chest is broken, the drill is broken with something in it
        BlockPos full = drillWith(Blocks.BRICKS, 1);
        Map<Item, Integer> before = onServer(() -> {
            for (int i = 1; i < 27; i++) {
                chest(full.above()).setItem(i, new ItemStack(Items.STONE, 64));
            }
            Map<Item, Integer> all = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            start(full, 9, true);
            return all;
        });
        fast(30, () -> drill(full).status().equals("The chests are full"));
        pause(1200);
        onServer(() -> {
            Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            expect(after.equals(before) && drill(full).status().equals("The chests are full"), "a full chest stops it, " + drill(full).status() + ", " + change(before, after));
            expect(device(full).out.values().stream().mapToInt(count -> count).sum() <= 4, "little waits inside: " + device(full).out);
            chest(full.above()).clearContent();
            return null;
        });
        Map<Item, Integer> second = onServer(() -> sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS)));
        for (int i = 0; i < 3; i++) {
            pause(1500 + 90 * i);
            onServer(() -> {
                level().destroyBlock(full.above(), true);
                return null;
            });
            pause(1200);
            onServer(() -> {
                Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
                expect(after.equals(second), "the chest of a running drill is broken: " + change(second, after));
                set(full.above(), Blocks.BARREL.defaultBlockState());
                return null;
            });
        }
        noDrill(full);
        // Two that overlap
        BlockPos left = drillWith(Blocks.BRICKS, 2);
        BlockPos right = place(Machine.DRILL, 2, 0, 0, 0);
        place(Machine.CONDUIT, 1, 0, 0, 0);
        Map<Item, Integer> both = onServer(() -> {
            set(right.above(), Blocks.BARREL.defaultBlockState());
            Map<Item, Integer> all = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            start(left, 5, true);
            start(right, 5, true);
            return all;
        });
        fast(120, () -> drill(left).depth() < low.getY() && drill(right).depth() < low.getY());
        onServer(() -> {
            Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            expect(after.equals(both), "two drills at one place: " + change(both, after));
            return null;
        });
        noDrill(right);
        noDrill(left);
        onServer(() -> {
            fill(low, high, Blocks.AIR.defaultBlockState());
            clean(); // with a floor again
            return null;
        });
        otherWorlds();
    }

    /** Blocks per second and energy for each, and what happens while nobody is near. */
    private void leaving() throws Exception {
        BlockPos low = lab.offset(-17, -11, -17);
        BlockPos high = lab.offset(17, -2, 17);
        BlockPos pos = drillWith(Blocks.BRICKS, 2);
        for (int speed : Drill.SPEEDS) {
            onServer(() -> {
                drill(pos).change(grid(), new Drill.Settings(31, speed, true, true));
                return null;
            });
            pause(1500);
            long[] from = onServer(() -> new long[] {level().getGameTime(), drill(pos).dug(), energy()});
            pause(3000);
            long[] to = onServer(() -> new long[] {level().getGameTime(), drill(pos).dug(), energy()});
            double perSecond = 20.0 * (to[1] - from[1]) / (to[0] - from[0]);
            expect(Math.abs(perSecond - speed) <= 0.15 * speed + 1, "a drill of speed " + speed + " digs " + perSecond + " blocks per second");
            long used = from[2] - to[2];
            expect(Math.abs(used - Machine.DRILL_USE * (to[1] - from[1])) <= Machine.DRILL_USE * speed, speed + ": it uses " + used + " E for " + (to[1] - from[1]) + " blocks");
        }
        Map<Item, Integer> before = onServer(() -> sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS)));
        int first = drill(pos).dug();
        onServer(() -> {
            level().getChunk(lab.getX() + 3000 >> 4, lab.getZ() >> 4);
            Compat.abilities(player()).invulnerable = true;
            Compat.teleport(player(), level(), lab.getX() + 3000.5, 250, lab.getZ() + 0.5);
            return null;
        });
        pause(6000);
        note("while nobody is near, the place is " + onServer(() -> level().hasChunkAt(pos) ? "loaded" : "not loaded") + ", and the drill went from " + first + " to " + drill(pos).dug() + " blocks");
        onServer(() -> {
            Compat.teleport(player(), level(), lab.getX() + 20.5, lab.getY(), lab.getZ() + 0.5);
            Compat.abilities(player()).invulnerable = false;
            return null;
        });
        waitFor("the way back", 30, () -> onServer(() -> level().isPositionEntityTicking(lab)));
        pause(1500);
        onServer(() -> {
            Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            expect(after.equals(before), "a drill that is left alone: " + change(before, after));
            return null;
        });
        rejoin();
        pause(1500);
        onServer(() -> {
            Map<Item, Integer> after = sum(only(items(), Items.BRICKS), only(blocks(low, high), Items.BRICKS));
            expect(after.equals(before), "a drill in a world that was closed and opened: " + change(before, after));
            expect(drill(pos).settings().running() && drill(pos).settings().size() == 31 && drill(pos).dug() > 0, "it goes on by itself: " + drill(pos).settings() + " " + drill(pos).status());
            fill(low, high, Blocks.AIR.defaultBlockState());
            clean();
            return null;
        });
        noDrill(pos);
    }

    /** Ten layers of one block, a drill in the middle with a battery, and barrels. */
    private BlockPos drillWith(Block block, int barrels) throws Exception {
        onServer(() -> {
            Compat.teleport(player(), level(), lab.getX() + 20.5, lab.getY(), lab.getZ() + 0.5); // where the floor stays
            fill(lab.offset(-17, -11, -17), lab.offset(17, -2, 17), block.defaultBlockState());
            fill(lab.offset(-17, -1, -17), lab.offset(17, -1, 17), Blocks.AIR.defaultBlockState());
            set(lab.offset(3, -1, 0), Blocks.SMOOTH_STONE.defaultBlockState());
            return null;
        });
        place(Machine.VAULT, 0, 0, -1, 9_000_000);
        BlockPos pos = place(Machine.DRILL, 0, 0, 0, 0);
        onServer(() -> {
            for (int i = 1; i <= barrels; i++) {
                set(pos.above(i), Blocks.BARREL.defaultBlockState());
            }
            for (int i = 0; barrels > 1 && i < 10; i++) { // more on the far side of the battery, in a row
                set(pos.above(barrels).north(1 + i), Blocks.BARREL.defaultBlockState());
            }
            return null;
        });
        pause(1200);
        return pos;
    }

    private void noDrill(BlockPos pos) throws Exception {
        onServer(() -> {
            for (BlockPos at : containers()) {
                ((Container) level().getBlockEntity(at)).clearContent();
                set(at, Blocks.AIR.defaultBlockState());
            }
            if (device(pos) != null) {
                device(pos).out.clear();
            }
            fill(lab.offset(-12, 0, -12), lab.offset(12, 8, 12), Blocks.AIR.defaultBlockState());
            for (Device device : devices()) {
                set(device.pos, Blocks.AIR.defaultBlockState());
            }
            return null;
        });
        pause(1300);
        onServer(() -> {
            entities(ItemEntity.class).forEach(ItemEntity::discard);
            return null;
        });
    }

    /** In the Nether, and over the void of the End. */
    private void otherWorlds() throws Exception {
        for (ServerLevel world : onServer(() -> List.of(nether(), client.getSingleplayerServer().getLevel(net.minecraft.world.level.Level.END)))) {
            BlockPos pos = new BlockPos(world == nether() ? 200 : 3000, 60, 3000);
            String name = Compat.dimension(world);
            onServer(() -> {
                world.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
                world.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
                for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1))) {
                    world.setBlock(at.immutable(), Blocks.AIR.defaultBlockState(), 18);
                }
                place(world, pos, Machine.DRILL);
                place(world, pos.east(), Machine.VAULT);
                grid().at(world, pos.east()).energy = 5_000_000;
                world.setBlock(pos.above(), Blocks.BARREL.defaultBlockState(), 18);
                world.setBlock(pos.above(2), Blocks.BARREL.defaultBlockState(), 18);
                Drill drill = Drill.of(world, grid().at(world, pos));
                drill.change(grid(), new Drill.Settings(3, 40, true, true));
                return null;
            });
            boolean done = fast(600, () -> Drill.of(world, grid().at(world, pos)).isFinished());
            onServer(() -> {
                Drill drill = Drill.of(world, grid().at(world, pos));
                int left = 0;
                for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, world.getMinY() - pos.getY(), -1), pos.offset(1, -1, 1))) {
                    BlockState state = world.getBlockState(at);
                    left += state.isAir() || state.is(Blocks.BEDROCK) ? 0 : 1;
                }
                expect(done && left == 0, "a drill in " + name + ": " + drill.status() + ", dug " + drill.dug() + ", " + left + " left");
                note("a drill in " + name + " dug " + drill.dug());
                for (BlockPos at : new BlockPos[] {pos.above(), pos.above(2)}) {
                    ((Container) world.getBlockEntity(at)).clearContent();
                }
                for (BlockPos at : new BlockPos[] {pos, pos.above(), pos.above(2), pos.east()}) {
                    world.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
                }
                world.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
                return null;
            });
        }
        pause(1200);
    }

    // --- 5.14

    private void storages() throws Exception {
        place(Machine.VAULT, -1, 0, 0, 5_000_000);
        BlockPos hub = place(Machine.STORAGE, 0, 0, 0, 0);
        BlockPos second = place(Machine.STORAGE, 6, 0, 0, 0);
        place(Machine.VAULT, 7, 0, 0, 5_000_000);
        onServer(() -> {
            // Two hubs, a trapped double chest, barrels, wardrobes, and things beside them that do not belong to it
            for (int x = 1; x <= 5; x++) {
                set(lab.offset(x, 0, 0), x == 3 ? Furniture.block("oak", Furniture.Kind.WARDROBE).defaultBlockState() : Blocks.BARREL.defaultBlockState());
            }
            for (Block kind : new Block[] {Blocks.CHEST, Blocks.TRAPPED_CHEST}) {
                int y = kind == Blocks.CHEST ? 1 : 2;
                BlockState state = kind.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
                set(lab.offset(2, y, 0), state.setValue(BlockStateProperties.CHEST_TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
                set(lab.offset(3, y, 0), state.setValue(BlockStateProperties.CHEST_TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
            }
            set(lab.offset(1, 0, 1), Blocks.ENDER_CHEST.defaultBlockState());
            set(lab.offset(2, 0, 1), Blocks.SHULKER_BOX.defaultBlockState());
            chest(lab.offset(2, 0, 1)).setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
            set(lab.offset(4, 0, 1), Blocks.FURNACE.defaultBlockState());
            // A hopper that takes out and one that puts in, all the time
            set(lab.offset(5, -1, 0), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST));
            set(lab.offset(6, -1, 0), Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.UP.getOpposite()));
            set(lab.offset(4, 1, 0), Blocks.HOPPER.defaultBlockState());
            for (int x : new int[] {1, 2, 3, 4, 5}) {
                Container into = chest(lab.offset(x, 0, 0));
                for (int i = 0; i < 12; i++) {
                    into.setItem(random.nextInt(into.getContainerSize()), special());
                }
            }
            chest(lab.offset(4, 1, 0)).setItem(0, new ItemStack(Items.REDSTONE, 64));
            return null;
        });
        Map<Thing, Integer> before = onServer(this::area);
        for (int i = 0; i < 25; i++) {
            int round = i;
            pause(250);
            onServer(() -> {
                Map<Thing, Integer> now = area();
                expect(now.equals(before), "round " + round + " of sorting changes " + difference(before, now));
                // Somebody moves things around at the same time
                BlockPos[] chests = containers();
                Container from = (Container) level().getBlockEntity(chests[random.nextInt(chests.length)]);
                int slot = random.nextInt(from.getContainerSize());
                ItemStack stack = from.getItem(slot);
                if (!stack.isEmpty() && chest(lab.offset(4, 0, 0)).getItem(20).isEmpty()) {
                    from.setItem(slot, ItemStack.EMPTY);
                    chest(lab.offset(4, 0, 0)).setItem(20, stack);
                }
                return null;
            });
        }
        onServer(() -> {
            expect(chest(lab.offset(2, 0, 1)).getItem(0).getCount() == 5, "a shulker box is not part of the store");
            return null;
        });
        // Looking for something
        onServer(() -> {
            chest(lab.offset(1, 0, 0)).setItem(26, new ItemStack(Items.AMETHYST_SHARD, 3));
            java.lang.reflect.Method open = java.util.Arrays.stream(betterminecraft.shop.Screens.class.getDeclaredMethods()).filter(method -> method.getName().equals("openStorage")).findFirst().orElseThrow();
            open.setAccessible(true);
            for (String text : new String[] {"amethyst", "AMETHYST sh", "nothing like that", "minerals", ".*"}) {
                open.invoke(null, player(), client.getSingleplayerServer(), economy(), grid(), device(hub), text);
                List<Item> found = new ArrayList<>();
                for (int i = 0; i < 45; i++) {
                    ItemStack stack = player().containerMenu.slots.get(i).getItem();
                    if (!stack.isEmpty() && !Compat.id(stack.getItem()).endsWith("glass_pane")) {
                        found.add(stack.getItem());
                    }
                }
                expect(text.toLowerCase(java.util.Locale.ROOT).startsWith("amethyst") ? found.equals(List.of(Items.AMETHYST_SHARD)) : text.equals("minerals") ? found.contains(Items.DIAMOND) : found.isEmpty(),
                    "searching for '" + text + "' finds " + found);
                player().closeContainer();
            }
            return null;
        });
        // The window, while chests come and go
        for (int round = 0; round < 3; round++) {
            int gone = round;
            onServer(() -> {
                if (gone == 0) {
                    stock(3);
                }
                betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(hub));
                Map<Thing, Integer> all = area();
                AbstractContainerMenu menu = player().containerMenu;
                for (int i = 0; i < 400; i++) {
                    if (random.nextInt(8) == 0) {
                        anyClick(menu);
                    } else {
                        int slot = random.nextInt(menu.slots.size());
                        if (slot < 45 || slot >= 54 || slot == 50) { // or the window changes into another one
                            menu.clicked(slot, random.nextInt(2), random.nextInt(4) == 0 ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, player());
                        }
                    }
                    if (i == 200) {
                        BlockPos broken = lab.offset(gone == 0 ? 4 : gone == 1 ? 3 : 2, gone == 0 ? 0 : 1, 0);
                        Block block = level().getBlockState(broken).getBlock();
                        level().destroyBlock(broken, true);
                        all.merge(new Thing(new ItemStack(block)), 1, Integer::sum);
                    }
                }
                Map<Thing, Integer> now = area();
                expect(now.equals(all), "clicks in the window of the storage, with a chest broken on the way, change " + difference(all, now));
                player().closeContainer();
                return null;
            });
            pause(1200);
        }
        Map<Thing, Integer> rest = onServer(this::area);
        pause(2500);
        onServer(() -> {
            expect(area().equals(rest), "and nothing afterwards: " + difference(rest, area()));
            clean();
            fill(lab.offset(5, -1, 0), lab.offset(6, -1, 0), Blocks.SMOOTH_STONE.defaultBlockState());
            return null;
        });
        pause(1300);
        // More than 512 chests, most of them full
        place(Machine.VAULT, -1, 0, 0, 5_000_000);
        BlockPos large = place(Machine.STORAGE, 0, 0, 0, 0);
        onServer(() -> {
            entities(ItemEntity.class).forEach(ItemEntity::discard);
            int filled = 0;
            for (BlockPos pos : BlockPos.betweenClosed(lab.offset(1, 0, 0), lab.offset(9, 8, 8))) {
                set(pos.immutable(), Blocks.BARREL.defaultBlockState());
                Container into = chest(pos);
                for (int i = 0; i < 27 && filled < 9000; i++, filled++) {
                    into.setItem(i, thing());
                }
            }
            return null;
        });
        Map<Thing, Integer> many = onServer(this::area);
        long[] slowest = {0};
        long start = System.nanoTime();
        for (int i = 0; i < 30; i++) {
            long one = System.nanoTime();
            onServer(() -> null);
            slowest[0] = Math.max(slowest[0], System.nanoTime() - one);
            pause(100);
        }
        note("729 barrels, 512 of them in the store: the longest wait for the server was " + slowest[0] / 1_000_000 + " ms");
        onServer(() -> {
            expect(area().equals(many), "sorting 512 barrels changes " + difference(many, area()));
            expect(device(large).isActive() || start == 0, "and it works");
            for (BlockPos pos : BlockPos.betweenClosed(lab.offset(1, 0, 0), lab.offset(9, 8, 8))) {
                chest(pos).clearContent();
            }
            return null;
        });
    }

    /** Something with data in it. */
    private ItemStack special() {
        ItemStack stack = thing();
        switch (random.nextInt(6)) {
            case 0 -> stack = named(stack);
            case 1 -> {
                stack = new ItemStack(Items.DIAMOND_SWORD);
                stack.setDamageValue(random.nextInt(1000));
            }
            case 2 -> stack = PowerItems.createPortable(random.nextInt(10_000));
            case 3 -> {
                stack = new ItemStack(Items.SHULKER_BOX);
                stack.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 1 + random.nextInt(64)))));
            }
            case 4 -> stack = PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
            default -> { }
        }
        return stack;
    }

    // --- 5.16, 5.18

    /** Every window of the mod with random clicks: nobody may be richer afterwards than before. */
    private void allWindows() throws Exception {
        onServer(() -> {
            random = new Random(5);
            reach = 2;
            stock(6);
            return null;
        });
        earn(3_000_000_00);
        List<Machine> machines = java.util.Arrays.stream(Machine.values()).filter(Machine::hasMenu).toList();
        for (String command : new String[] {"shop", "shop sword", "sell", "loan", "history", "jobs", "stocks", "homes", "upgrade"}) {
            wander("/" + command, () -> {
                hand(new ItemStack(Items.DIAMOND_PICKAXE));
                run(command);
            }, null);
        }
        for (Machine machine : machines) {
            onServer(() -> {
                Compat.teleport(player(), level(), lab.getX() + 3.5, lab.getY(), lab.getZ() + 3.5);
                return null;
            });
            BlockPos pos = place(machine, 0, 0, 0, machine.capacity / 2);
            place(Machine.LARGE_BATTERY, 1, 0, 0, 100_000);
            onServer(() -> {
                set(pos.above(), Blocks.BARREL.defaultBlockState());
                chest(pos.above()).setItem(0, PowerItems.createPortable(5000));
                chest(pos.above()).setItem(1, new ItemStack(Items.IRON_INGOT, 40));
                set(pos.north(), Blocks.FARMLAND.defaultBlockState());
                if (machine == Machine.FURNACE) {
                    device(pos).in.put("raw_iron", 40);
                }
                if (machine == Machine.FURNACE || machine == Machine.MINER || machine == Machine.FARM) {
                    device(pos).out.put("iron_ingot", 100);
                    device(pos).out.put("ender_pearl", 40);
                    device(pos).out.put("iron_sword", 3);
                }
                return null;
            });
            pause(1100); // or it does not know its world yet
            wander(machine.id, () -> {
                player().getInventory().setItem(20, PowerItems.createPortable(4000));
                player().getInventory().setItem(21, new ItemStack(Items.COAL, 64));
                player().getInventory().setItem(22, new ItemStack(Items.WHEAT_SEEDS, 64));
                player().getInventory().setItem(23, new ItemStack(Items.RAW_IRON, 64));
                player().getInventory().setItem(24, new ItemStack(PowerItems.uraniumRod(), 7));
                betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(pos));
            }, pos);
            onServer(() -> {
                for (BlockPos at : containers()) {
                    chest(at).clearContent();
                }
                fill(lab.offset(-1, 0, -1), lab.offset(1, 1, 1), Blocks.AIR.defaultBlockState());
                return null;
            });
            pause(1100);
            onServer(() -> {
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                stock(6);
                return null;
            });
        }
    }

    /** Clicks around, also into the windows that open on the way. The machine of the window goes away in the middle. */
    private void wander(String name, Section open, BlockPos machine) throws Exception {
        boolean[] told = {false};
        Set<String> seen = new java.util.TreeSet<>();
        for (int round = 0; round < 12; round++) {
            int now = round;
            onServer(() -> {
                if (player().containerMenu == player().inventoryMenu && (machine == null || device(machine) != null)) {
                    open.run();
                }
                return null;
            });
            onServer(() -> {
                AbstractContainerMenu menu = player().containerMenu;
                seen.add(menu.getClass().getSimpleName());
                long boxes = menu.slots.stream().map(net.minecraft.world.inventory.Slot::getItem).filter(stack -> !stack.isEmpty() && stack.getHoverName().getString().isBlank()
                    && !stack.getTooltipLines(Item.TooltipContext.EMPTY, player(), net.minecraft.world.item.TooltipFlag.NORMAL).isEmpty()).count();
                if (boxes > 0 && !told[0] && !(menu instanceof net.minecraft.world.inventory.AnvilMenu)) {
                    told[0] = true;
                    expect(false, name + ": " + boxes + " places of the background show an empty box beside the mouse");
                }
                double before = wealth();
                double tolerance = menu == player().inventoryMenu ? 1000 : 2; // planks are worth a little more than their log
                Map<Thing, Integer> things = area();
                for (int i = 0; i < 40 && player().containerMenu == menu; i++) {
                    int slot = random.nextInt(menu.slots.size());
                    ContainerInput type = random.nextInt(5) == 0 ? ContainerInput.values()[random.nextInt(ContainerInput.values().length)] : random.nextInt(3) == 0 ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP;
                    if (type == ContainerInput.QUICK_CRAFT || type == ContainerInput.CLONE) {
                        anyClick(menu);
                    } else {
                        menu.clicked(slot, type == ContainerInput.SWAP ? random.nextInt(9) : random.nextInt(2), type, player());
                    }
                    double after = wealth();
                    if (after > before + tolerance && !told[0]) {
                        told[0] = true;
                        expect(false, name + ", " + menu.getClass().getSimpleName() + ", " + type + " at " + slot + " makes richer by " + (after - before) / 100 + ": " + difference(things, area()));
                    }
                    before = after;
                    things = told[0] ? things : area();
                    if (machine != null && now == 6 && i == 20 && device(machine) != null) { // the same window goes on without its machine
                        double there = wealth() + device(machine).machine.cents;
                        level().setBlock(machine, Blocks.AIR.defaultBlockState(), 3);
                        betterminecraft.power.PowerBlock.brokenBy(player(), machine);
                        before = wealth();
                        expect(wealth() <= there, name + " is broken");
                    }
                }
                return null;
            });
            pause(60); // new windows open after the click
        }
        onServer(() -> {
            double before = wealth();
            Map<Thing, Integer> things = area();
            player().closeContainer();
            expect(Math.abs(wealth() - before) < 2, "closing the window of " + name + " changes " + difference(things, area()));
            expect(area().equals(things), "closing the window of " + name + " changes " + difference(things, area()));
            note(name + ": " + seen);
            return null;
        });
    }

    /** Ways a window can close: death, leaving the world, another dimension, a teleport. */
    private void closing() throws Exception {
        for (String how : new String[] {"/sell and a teleport", "/sell and the Nether", "/sell and leaving", "/sell and a death", "a chest and leaving", "a chest and a death", "a full inventory"}) {
            BlockPos chest = lab.offset(1, 0, 1);
            Map<Thing, Integer> before = onServer(() -> {
                clean();
                random = new Random(how.length());
                stock(3);
                if (how.startsWith("a chest")) {
                    set(chest, Blocks.CHEST.defaultBlockState());
                    chest(chest).setItem(4, new ItemStack(Items.NETHERITE_INGOT, 9));
                    player().openMenu((net.minecraft.world.MenuProvider) level().getBlockEntity(chest));
                } else {
                    run("sell");
                }
                AbstractContainerMenu menu = player().containerMenu;
                expect(menu != player().inventoryMenu, how + ": the window is open");
                if (how.equals("a full inventory")) {
                    for (int i = 0; i < 36; i++) {
                        menu.slots.get(i).set(new ItemStack(Items.DIAMOND_SWORD));
                        player().getInventory().setItem(i, new ItemStack(Items.IRON_SWORD));
                    }
                }
                for (int slot = 54; slot < 70; slot++) {
                    menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, player());
                }
                for (int slot = 70; slot < menu.slots.size() && menu.getCarried().isEmpty(); slot++) {
                    menu.clicked(slot, 0, ContainerInput.PICKUP, player());
                }
                expect(!menu.getCarried().isEmpty(), how + ": something is in the hand of the mouse");
                return area();
            });
            pause(300);
            if (how.endsWith("leaving")) {
                rejoin();
            } else if (how.endsWith("death")) {
                onServer(() -> {
                    player().getInventory().setItem(39, ItemStack.EMPTY);
                    return null;
                });
                dieHere();
            } else {
                onServer(() -> {
                    if (how.endsWith("Nether")) {
                        nether().getChunk(lab.getX() >> 4, lab.getZ() >> 4);
                        Compat.teleport(player(), nether(), lab.getX() + 0.5, 130, lab.getZ() + 0.5);
                    } else if (how.endsWith("teleport")) {
                        Compat.teleport(player(), level(), lab.getX() + 5.5, lab.getY(), lab.getZ() + 5.5);
                    }
                    return null;
                });
                pause(1500);
                close();
            }
            pause(500);
            onServer(() -> {
                if (level() != client.getSingleplayerServer().overworld()) {
                    Map<Thing, Integer> there = everything();
                    level().getEntitiesOfClass(ItemEntity.class, player().getBoundingBox().inflate(20)).forEach(entity -> add(there, entity.getItem()));
                    expect(there.equals(before), how + " changes " + difference(before, there));
                    Compat.teleport(player(), client.getSingleplayerServer().overworld(), lab.getX() + 0.5, lab.getY(), lab.getZ() + 0.5);
                } else {
                    // The world is another one after leaving, with other objects for the same data
                    expect(how.endsWith("leaving") ? names(area()).equals(names(before)) : area().equals(before), how + " changes " + difference(before, area()));
                }
                return null;
            });
            pause(1500);
        }
    }

    /** Like {@link #die}, with everything that lies around still countable. */
    private void dieHere() throws Exception {
        die();
        onServer(() -> {
            Compat.teleport(player(), client.getSingleplayerServer().overworld(), lab.getX() + 0.5, lab.getY() + 12, lab.getZ() + 0.5);
            return null;
        });
    }

    /** Buying and selling in every order never pays, for anything in the shop, worn or repaired. */
    private void money() throws Exception {
        onServer(() -> {
            Economy economy = economy();
            long now = Compat.now(client.getSingleplayerServer());
            int seen = 0;
            for (Item item : BuiltInRegistries.ITEM) {
                Price price = PriceTable.get(Compat.id(item));
                if (price == null) {
                    continue;
                }
                seen++;
                Economy.Quote quote = economy.quote(now);
                for (int i = 0; i < 64; i++) {
                    quote.add(price, 1, 1);
                }
                expect(!price.buyable || quote.total() < 64 * price.buyCents, "64 x " + price.item + " cost " + 64 * price.buyCents + " and bring " + quote.total());
            }
            expect(seen > 1000, "the shop has " + seen + " things");
            // A demand that ends or begins between two clicks counts when it is sold
            expect(economy.demands(now).equals(economy.demands(now)), "the demand is the same all day");
            return null;
        });
    }

    // --- 5.17

    private void machines() throws Exception {
        // Two things break a machine in one tick
        for (String how : new String[] {"hand and explosion", "explosion and hand", "explosion and another one", "super pickaxe", "piston", "placed over it"}) {
            onServer(() -> {
                fill(lab.offset(-12, -1, -12), lab.offset(12, -1, 12), Blocks.OBSIDIAN.defaultBlockState()); // explosions leave the floor
                Compat.teleport(player(), level(), lab.getX() + 3.5, lab.getY(), lab.getZ() + 3.5);
                return null;
            });
            BlockPos pos = place(Machine.FURNACE, 0, 0, 0, 0);
            pause(1100);
            onServer(() -> {
                device(pos).out.put("iron_ingot", 100);
                device(pos).out.put("ender_pearl", 40);
                hand(tool(SuperTool.Kind.PICKAXE, 5));
                player().setHealth(20);
                switch (how) {
                    case "hand and explosion" -> {
                        player().gameMode.destroyBlock(pos);
                        blast(pos);
                    }
                    case "explosion and hand" -> {
                        blast(pos);
                        player().gameMode.destroyBlock(pos);
                    }
                    case "explosion and another one" -> {
                        blast(pos);
                        blast(pos);
                    }
                    case "super pickaxe" -> {
                        fill(pos.offset(1, 0, -2), pos.offset(2, 0, 2), Blocks.STONE.defaultBlockState());
                        lookAt(pos, Direction.UP);
                        player().gameMode.destroyBlock(pos);
                    }
                    case "piston" -> {
                        set(pos.west(), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
                        level().setBlock(pos.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                        level().updateNeighborsAt(pos.west(), Blocks.REDSTONE_BLOCK);
                    }
                    default -> blast(pos);
                }
                return null;
            });
            if (how.equals("placed over it")) {
                place(Machine.LAMP, 0, 0, 0, 0); // before the second in which the grid looks for what is gone
            }
            pause(1400);
            onServer(() -> {
                int furnaces = items().getOrDefault(PowerItems.item(Machine.FURNACE), 0) + (device(pos) != null && device(pos).machine == Machine.FURNACE ? 1 : 0);
                boolean burned = how.equals("hand and explosion"); // the explosion takes what lies around, as always
                expect(furnaces == 1 || burned && furnaces == 0, how + ": there are " + furnaces + " furnaces");
                int iron = items().getOrDefault(Items.IRON_INGOT, 0);
                int pearls = items().getOrDefault(Items.ENDER_PEARL, 0);
                expect(burned ? iron <= 100 && pearls <= 40 : iron == 100 && pearls == 40, how + ": what was in it is still there: " + items());
                for (ItemEntity entity : entities(ItemEntity.class)) {
                    expect(entity.getItem().getCount() <= entity.getItem().getMaxStackSize(), how + ": a stack of " + entity.getItem());
                }
                return null;
            });
            onServer(() -> {
                if (device(pos) != null) {
                    device(pos).out.clear();
                }
                clean();
                return null;
            });
            pause(1200);
            onServer(() -> {
                clean();
                return null;
            });
        }
        // Batteries as items: equal ones stack, and each keeps its own energy
        for (int i = 0; i < 3; i++) {
            int left = 3 - i;
            placeByHand(onServer(() -> PowerItems.create(Machine.LARGE_BATTERY, 1000).copyWithCount(left)), 2 * i, 0, 3, 180);
            BlockPos pos = lab.offset(2 * i, 0, 3);
            onServer(() -> {
                expect(device(pos).energy == 1000, "each of three batteries has its own energy: " + device(pos).energy);
                return null;
            });
        }
        clearMachines();
        // Everything that can be charged is single, and never gets more than it can hold
        onServer(() -> {
            clean();
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack stack = new ItemStack(item);
                if (PowerItems.capacity(stack) > 0) {
                    expect(stack.getMaxStackSize() == 1, item + " can be charged and stacked");
                    ItemStack full = stack.copy();
                    PowerItems.add(full, PowerItems.missing(full));
                    expect(PowerItems.missing(full) == 0 && PowerItems.energy(full) == PowerItems.capacity(full), item + " is full: " + PowerItems.energy(full));
                    ItemStack half = stack.copy();
                    PowerItems.charge(half, PowerItems.capacity(half) / 2);
                    for (ItemStack result : new ItemStack[] {anvil(half.copy(), full.copy()), crafted(half.copy(), full.copy()), anvil(half.copy(), half.copy()), crafted(half.copy(), half.copy())}) {
                        expect(result.isEmpty(), "two " + item + " become " + result);
                    }
                    ItemStack grind = grindstone(half.copy(), full.copy());
                    expect(grind.isEmpty(), "a grindstone makes " + grind + " of two " + item);
                    List<Enchants.Kind> kinds = Enchants.possible(player(), stack);
                    note(Compat.id(item) + " takes " + kinds.stream().map(kind -> kind.id).toList());
                    // A name, a grindstone: the energy stays
                    ItemStack name = named(half.copy());
                    expect(PowerItems.energy(name) == PowerItems.energy(half), item + " with a name keeps its energy");
                }
            }
            return null;
        });
        chargers();
        vehicles();
        reactor();
        flying();
    }

    private void blast(BlockPos pos) {
        Compat.abilities(player()).invulnerable = true;
        level().explode(null, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 4, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        Compat.abilities(player()).invulnerable = false;
    }

    private ItemStack grindstone(ItemStack upper, ItemStack lower) {
        GrindstoneMenu menu = new GrindstoneMenu(99, player().getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(level(), lab));
        menu.getSlot(0).set(upper);
        menu.getSlot(1).set(lower);
        return menu.getSlot(2).getItem();
    }

    /** All energy in the test area: in machines, in chests and with the player. */
    private long energy() {
        long all = 0;
        for (Device device : devices()) {
            all += device.energy;
        }
        for (Map.Entry<Thing, Integer> e : area().entrySet()) {
            all += (PowerItems.energy(e.getKey().one) + PowerItems.repulsor(e.getKey().one)) * e.getValue();
        }
        return all;
    }

    /** The grid needs a second to see that machines are gone, and drops them then. */
    private void clearMachines() throws Exception {
        reach = 8;
        onServer(() -> {
            clean();
            return null;
        });
        waitFor("the grid to forget the machines", 20, () -> onServer(() -> devices().isEmpty()));
        onServer(() -> {
            clean();
            return null;
        });
    }

    private void chargers() throws Exception {
        BlockPos battery = place(Machine.LARGE_BATTERY, 0, 0, 0, 500_000);
        BlockPos charger = place(Machine.CHARGER, 1, 0, 0, 0);
        place(Machine.LINK, 0, 0, 1, 3000);
        long before = onServer(() -> {
            // A double chest is found twice from two sides
            BlockState chest = Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            set(lab.offset(2, 0, 0), chest.setValue(BlockStateProperties.CHEST_TYPE, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
            set(lab.offset(3, 0, 0), chest.setValue(BlockStateProperties.CHEST_TYPE, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
            chest(lab.offset(2, 0, 0)).setItem(0, PowerItems.createPortable(100));
            chest(lab.offset(2, 0, 0)).setItem(1, PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 0));
            chest(lab.offset(3, 0, 0)).setItem(0, PowerItems.create(betterminecraft.power.SuitPiece.Kind.CHESTPLATE, 7));
            return energy();
        });
        for (int i = 0; i < 6; i++) {
            pause(1000);
            onServer(() -> {
                expect(energy() <= before, "charging makes " + (energy() - before) + " E");
                // The same battery in the window, at the same time
                player().getInventory().setItem(9, PowerItems.createPortable(0));
                long now = energy();
                betterminecraft.shop.Screens.openMachine(player(), client.getSingleplayerServer(), grid(), device(battery));
                for (int click = 0; click < 6; click++) {
                    player().containerMenu.clicked(click % 2 == 0 ? 20 : 24, 0, ContainerInput.PICKUP, player());
                    expect(energy() == now, "a click moves energy and makes none: " + (energy() - now));
                }
                player().closeContainer();
                return null;
            });
        }
        onServer(() -> {
            long now = energy();
            grid().choose(device(charger), "empty");
            return now;
        });
        pause(3200);
        onServer(() -> {
            expect(energy() <= before, "emptying makes " + (energy() - before) + " E");
            for (BlockPos pos : containers()) {
                chest(pos).clearContent();
            }
            clean();
            return null;
        });
        pause(1200);
        onServer(() -> {
            clean();
            return null;
        });
    }

    private void vehicles() throws Exception {
        for (ElectricVehicle.Kind kind : ElectricVehicle.Kind.values()) {
            onServer(() -> {
                clean();
                net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.vehicle.VehicleEntity> type = kind == ElectricVehicle.Kind.BOAT
                    ? betterminecraft.vehicle.Vehicles.boat() : betterminecraft.vehicle.Vehicles.helicopter();
                net.minecraft.world.entity.vehicle.VehicleEntity vehicle = type.create(level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                vehicle.setPos(lab.getX() + 4.5, lab.getY() + 0.1, lab.getZ() + 0.5);
                ((ElectricVehicle) vehicle).setEnergy(777);
                level().addFreshEntity(vehicle);
                for (int i = 0; i < 6; i++) { // several hits in one tick
                    vehicle.hurtServer(level(), level().damageSources().playerAttack(player()), 100);
                    vehicle.hurtServer(level(), level().damageSources().explosion(null, null), 100);
                }
                Map<Thing, Integer> all = area();
                expect(all.size() == 1 && all.values().iterator().next() == 1 && PowerItems.energy(all.keySet().iterator().next().one) == 777, kind + " hit twelve times in one tick is " + all);
                entities(ItemEntity.class).forEach(ItemEntity::discard);
                // Placing with creative keeps the item, as with everything; without it is used up
                return null;
            });
        }
        // Whoever drives cannot use it twice
        onServer(() -> {
            clean();
            hand(betterminecraft.vehicle.Vehicles.create(ElectricVehicle.Kind.HELICOPTER, 55));
            player().setXRot(25); // not on the own feet, there is no room
            player().setYRot(0);
            ItemStack stack = held();
            Object first = stack.getItem().use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
            Object second = stack.getItem().use(level(), player(), net.minecraft.world.InteractionHand.MAIN_HAND);
            note("placing a helicopter twice: " + first + ", " + second + " at " + player().position().subtract(lab.getX(), lab.getY(), lab.getZ()) + ", on " + level().getBlockState(player().blockPosition().below())
                + ", others " + level().getEntities(player(), new AABB(lab).inflate(4)));
            List<betterminecraft.vehicle.Helicopter> there = entities(betterminecraft.vehicle.Helicopter.class);
            expect(there.size() == 1 && held().isEmpty() && there.get(0).energy() == 55, "one item is one helicopter: " + there.size());
            there.forEach(net.minecraft.world.entity.Entity::discard);
            return null;
        });
    }

    private void reactor() throws Exception {
        BlockPos pos = place(Machine.REACTOR, 0, 0, 0, 0);
        onServer(() -> {
            ItemStack rods = new ItemStack(PowerItems.uraniumRod(), 64);
            grid().insert(device(pos), rods);
            int inside = 64 - rods.getCount();
            expect(inside > 0, "rods go in: " + inside);
            device(pos).fuel -= 1; // one of them is begun
            hand(tool(SuperTool.Kind.PICKAXE, 2));
            player().setPos(lab.getX() + 0.5, lab.getY() + 2, lab.getZ() + 0.5);
            player().gameMode.destroyBlock(pos);
            int out = items().getOrDefault(PowerItems.uraniumRod(), 0);
            expect(out == inside - 1, "a broken reactor gives back whole rods only: " + out + " of " + inside);
            return null;
        });
        pause(1200);
    }

    /** A drone in the air: its player is somewhere else, and has everything only once. */
    private void flying() throws Exception {
        for (boolean killed : new boolean[] {false, true}) {
            onServer(() -> {
                clean();
                player().getInventory().setItem(player().getInventory().getSelectedSlot(), PowerItems.createDrone(5000));
                player().getInventory().setItem(9, new ItemStack(Items.DIAMOND, 5));
                player().getInventory().setItem(38, PowerItems.create(betterminecraft.power.SuitPiece.Kind.CHESTPLATE, 5000));
                return null;
            });
            face(0.5, 0, 0.5, 180, 0);
            pause(900); // it only starts from the ground
            Map<Item, Integer> before = onServer(this::items);
            use();
            waitFor("the drone", 10, this::isDrone);
            pause(300);
            onServer(() -> {
                expect(items().equals(before), "a flying drone changes " + change(before, items()));
                if (killed) { // /kill @e: the body is the player
                    level().getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, new AABB(lab).inflate(20)).forEach(body -> body.kill(level()));
                } else {
                    player().drop(true);
                }
                return null;
            });
            if (killed) {
                waitFor("the death", 10, () -> onServer(() -> !player().isAlive()));
                revive();
            }
            waitFor("the end of the flight", 10, () -> !isDrone());
            waitFor("the place", 30, () -> onServer(() -> level().isPositionEntityTicking(lab)));
            pause(1500);
            onServer(() -> {
                String how = killed ? "killing the body" : "throwing the drone away";
                expect(items().equals(before), how + " changes " + change(before, items()));
                expect(!items().containsKey(PowerItems.droneController()), "nobody has the controller");
                expect(level().getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, new AABB(lab).inflate(20)).isEmpty(), how + " leaves no body");
                clean();
                return null;
            });
        }
    }

    // --- 5.20

    private void weapons() throws Exception {
        onServer(() -> {
            clean();
            // A dispenser puts the suit on, a stand wears it
            int number = 0;
            for (betterminecraft.power.SuitPiece.Kind kind : betterminecraft.power.SuitPiece.Kind.values()) {
                ItemStack piece = PowerItems.create(kind, kind == betterminecraft.power.SuitPiece.Kind.CHESTPLATE ? 50_000 : 0);
                net.minecraft.world.entity.decoration.ArmorStand stand = new net.minecraft.world.entity.decoration.ArmorStand(level(), lab.getX() + 6.5 + number++, lab.getY(), lab.getZ() + 6.5);
                level().addFreshEntity(stand);
                BlockPos dispenser = lab.offset(4, 0, 0);
                set(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
                chest(dispenser).setItem(0, piece.copy());
                player().setPos(lab.getX() + 3.5, lab.getY(), lab.getZ() + 0.5);
                level().getBlockState(dispenser).tick(level(), dispenser, level().getRandom());
                expect(chest(dispenser).isEmpty() && entities(ItemEntity.class).isEmpty(), "a dispenser puts " + kind + " on");
                hand(piece.copy());
                stand.interact(player(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.Vec3(0, kind.ordinal() == 0 ? 1.7 : kind.ordinal() == 1 ? 1.2 : kind.ordinal() == 2 ? 0.6 : 0.1, 0));
                expect(held().isEmpty(), "an armor stand takes " + kind);
                stand.kill(level());
                stand.discard();
                hand(ItemStack.EMPTY);
                entities(ItemEntity.class).forEach(ItemEntity::discard);
            }
            expect(betterminecraft.power.Suit.isComplete(player()), "the whole suit came out of a dispenser");
            return null;
        });
        pause(1500);
        onServer(() -> {
            expect(Compat.abilities(player()).mayfly, "and flies");
            ItemStack chestplate = player().getInventory().getItem(38);
            ItemStack named = named(chestplate.copy());
            player().getInventory().setItem(38, named);
            Enchants.set(player(), named, "protection", 4);
            return null;
        });
        pause(1300);
        onServer(() -> {
            ItemStack chestplate = player().getInventory().getItem(38);
            expect(chestplate.getHoverName().getString().equals("Keep me") && Enchants.get(chestplate).getOrDefault("protection", 0) == 4 && PowerItems.energy(chestplate) < 50_000,
                "using energy keeps the name and the enchantment: " + chestplate.getHoverName().getString() + " " + Enchants.get(chestplate));
            player().getInventory().setItem(36, ItemStack.EMPTY);
            return null;
        });
        pause(500);
        onServer(() -> {
            expect(!Compat.abilities(player()).mayfly, "without the boots nobody flies");
            // Weapons shoot from the off-hand, too, and use energy there
            clean();
            for (int i = 36; i < 40; i++) {
                player().getInventory().setItem(i, ItemStack.EMPTY);
            }
            ItemStack raygun = named(PowerItems.create(betterminecraft.power.EnergyWeapon.Kind.RAYGUN, 1000));
            player().getInventory().setItem(40, raygun);
            raygun.getItem().use(level(), player(), net.minecraft.world.InteractionHand.OFF_HAND);
            ItemStack after = player().getInventory().getItem(40);
            expect(PowerItems.energy(after) == 800, "a shot from the off-hand takes energy: " + PowerItems.energy(after));
            expect(after.getHoverName().getString().equals("Keep me"), "and the name stays: " + after.getHoverName().getString());
            after.getItem().use(level(), player(), net.minecraft.world.InteractionHand.OFF_HAND);
            note("a second shot in the same tick leaves " + PowerItems.energy(player().getInventory().getItem(40)) + " E");
            // Charging what has a name keeps it
            ItemStack battery = named(PowerItems.createPortable(0));
            PowerItems.add(battery, 500);
            expect(PowerItems.energy(battery) == 500 && battery.getHoverName().getString().equals("Keep me"), "a battery with a name can be charged: " + battery.getHoverName().getString());
            return null;
        });
    }

    private void deleteFiles() {
        files.forEach(name -> {
            try {
                java.nio.file.Files.deleteIfExists(Library.folder().resolve(name));
            } catch (java.io.IOException e) {
                note("cannot delete " + name);
            }
        });
    }
}
