package betterminecraft.furniture;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Tables and wardrobes, every kind in every wood of the game. */
public final class Furniture {
    public static final List<String> WOODS = Collections.unmodifiableList(Arrays.asList("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
        "mangrove", "cherry", "pale_oak", "poplar", "bamboo", "crimson", "warped"));

    public enum Kind {
        DINING_TABLE("Dining Table", 250, Table.Joined::new),
        KITCHEN_TABLE("Farmhouse Table", 300, Table.Row::new),
        COFFEE_TABLE("Coffee Table", 150, Table.Joined::new),
        ROUND_TABLE("Round Table", 200, Table::new),
        DESK("Desk", 300, Table.Facing::new),
        NIGHTSTAND("Nightstand", 120, Table.Facing::new),
        CONSOLE_TABLE("Console Table", 200, Table.Row::new),
        KITCHEN_COUNTER("Kitchen Counter", 250, Table.Facing::new),
        WARDROBE("Wardrobe", 600, (kind, properties) -> new Wardrobe(properties));

        public final String id = name().toLowerCase(java.util.Locale.ROOT);
        public final String title;
        public final long cents;
        private final BiFunction<Kind, BlockBehaviour.Properties, Block> maker;

        Kind(String title, long price, BiFunction<Kind, BlockBehaviour.Properties, Block> maker) {
            this.title = title;
            this.cents = price * 100;
            this.maker = maker;
        }
    }

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final java.util.Map<String, Block> HOME = new java.util.LinkedHashMap<>();
    private static BlockEntityType<WardrobeContents> contents;
    private static BlockEntityType<Stove.Cooker> cooker;
    private static boolean itemsDone;

    private Furniture() {
    }

    public static String id(String wood, Kind kind) {
        return wood + "_" + kind.id;
    }

    /** The log without bark, as the game calls it. */
    static String log(String wood) {
        return "stripped_" + wood + (wood.equals("bamboo") ? "_block" : wood.equals("crimson") || wood.equals("warped") ? "_stem" : "_log");
    }

    public static void registerBlocks() {
        for (String wood : WOODS) {
            for (Kind kind : Kind.values()) {
                Block block = kind.maker.apply(kind, Compat.furnitureProperties(id(wood, kind)));
                register(id(wood, kind), block);
                BLOCKS.add(block);
            }
        }
        java.util.function.BiConsumer<String, Block> add = (id, block) -> {
            register(id, block);
            HOME.put(id, block);
        };
        Home.registerBlocks(add);
        betterminecraft.flag.Flag.registerBlocks(add);
        cooker = Compat.registerBlockEntity("stove", Stove.Cooker::new, HOME.get("stove"));
        contents = Compat.registerBlockEntity("wardrobe", WardrobeContents::new,
            java.util.stream.Stream.concat(BLOCKS.stream(), HOME.values().stream()).filter(block -> block instanceof Wardrobe).toArray(Block[]::new));
    }

    private static void register(String id, Block block) {
        Compat.register(id, block);
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            Block.BLOCK_STATE_REGISTRY.add(state);
            state.initCache();
        }
    }

    public static boolean isReady() {
        return contents != null;
    }

    public static void registerItems() {
        if (itemsDone) {
            return;
        }
        itemsDone = true;
        int i = 0;
        for (String wood : WOODS) {
            for (Kind kind : Kind.values()) {
                registerItem(id(wood, kind), BLOCKS.get(i++));
            }
        }
        HOME.forEach(Furniture::registerItem);
    }

    private static void registerItem(String id, Block block) {
        BlockItem item = new BlockItem(block, Compat.itemProperties(id, true));
        Compat.register(id, item);
        item.registerBlocks(Item.BY_BLOCK, item);
    }

    /** What {@link Home} has, and the flags, by id. */
    public static java.util.Map<String, Block> home() {
        return Collections.unmodifiableMap(HOME);
    }

    static BlockEntityType<Stove.Cooker> cooker() {
        return cooker;
    }

    public static List<Block> blocks() {
        return Collections.unmodifiableList(BLOCKS);
    }

    public static Block block(String wood, Kind kind) {
        return BLOCKS.get(WOODS.indexOf(wood) * Kind.values().length + kind.ordinal());
    }

    public static BlockEntityType<WardrobeContents> contents() {
        return contents;
    }
}
