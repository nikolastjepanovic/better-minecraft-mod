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
        DINING_TABLE("Dining Table", Table.Joined::new),
        KITCHEN_TABLE("Farmhouse Table", Table.Row::new),
        COFFEE_TABLE("Coffee Table", Table.Joined::new),
        ROUND_TABLE("Round Table", Table::new),
        DESK("Desk", Table.Facing::new),
        NIGHTSTAND("Nightstand", Table.Facing::new),
        CONSOLE_TABLE("Console Table", Table.Row::new),
        KITCHEN_COUNTER("Kitchen Counter", Table.Facing::new),
        WARDROBE("Wardrobe", (kind, properties) -> new Wardrobe(properties));

        public final String id = name().toLowerCase(java.util.Locale.ROOT);
        public final String title;
        private final BiFunction<Kind, BlockBehaviour.Properties, Block> maker;

        Kind(String title, BiFunction<Kind, BlockBehaviour.Properties, Block> maker) {
            this.title = title;
            this.maker = maker;
        }
    }

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static BlockEntityType<WardrobeContents> contents;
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
                Compat.register(id(wood, kind), block);
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    Block.BLOCK_STATE_REGISTRY.add(state);
                    state.initCache();
                }
                BLOCKS.add(block);
            }
        }
        contents = Compat.registerBlockEntity("wardrobe", WardrobeContents::new,
            BLOCKS.stream().filter(block -> block instanceof Wardrobe).toArray(Block[]::new));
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
                BlockItem item = new BlockItem(BLOCKS.get(i++), Compat.itemProperties(id(wood, kind), true));
                Compat.register(id(wood, kind), item);
                item.registerBlocks(Item.BY_BLOCK, item);
            }
        }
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
