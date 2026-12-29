package betterminecraft.furniture;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** The living room, the kitchen and the bathroom. Some pieces exist in every color, some in every wood, the others once. */
public final class Home {
    public static final List<String> COLORS = Collections.unmodifiableList(Arrays.asList("white", "light_gray", "gray", "black", "brown", "red",
        "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"));

    public enum Room {
        LIVING, KITCHEN, BATHROOM
    }

    public enum Piece {
        SOFA("Sofa", Room.LIVING, COLORS, 350, "Sit down with a right-click. Joins the ones beside it, also around a corner", BlockSoundSets.WOOL, 1, Sofa::new),
        CURTAIN("Curtain", Room.LIVING, COLORS, 60, "Right-click opens and closes the whole curtain", BlockSoundSets.WOOL, 0.5F, Curtain::new),
        TV("Television", Room.LIVING, null, 2_500, "Three blocks wide, on a wall or on furniture. Right-click for the next of 5 channels, sneak to switch it off",
            BlockSoundSets.METAL, 1.5F, Television::new),
        KITCHEN_SINK("Kitchen Sink", Room.KITCHEN, Furniture.WOODS, 450, "Fills buckets and bottles with water", BlockSoundSets.WOOD, 2, Plumbing.Sink::new),
        WALL_CABINET("Wall Cabinet", Room.KITCHEN, Furniture.WOODS, 300, "Hangs above the counter and holds 54 stacks", BlockSoundSets.WOOD, 2, Wardrobe.Cabinet::new),
        FRIDGE("Fridge", Room.KITCHEN, null, 1_200, "Holds 54 stacks. Put two on top of each other for a tall one", BlockSoundSets.METAL, 2.5F, Wardrobe.Fridge::new),
        STOVE("Stove", Room.KITCHEN, null, 900, "Cooks food twice as fast as a furnace", BlockSoundSets.METAL, 2.5F, Stove::new),
        RANGE_HOOD("Range Hood", Room.KITCHEN, null, 400, "Belongs above the stove. Right-click for the light", BlockSoundSets.METAL, 2,
            properties -> new Fixture.Lit(properties, 0, 0, 3, 16, 3, 16, 3, 3, 8, 13, 16, 16)),
        BATHTUB("Bathtub", Room.BATHROOM, null, 600, "Put two side by side for a long one. Right-click to sit in it, sneak for the water", BlockSoundSets.STONE, 2,
            Plumbing.Bathtub::new),
        SHOWER("Shower", Room.BATHROOM, null, 900, "Two blocks high. Right-click turns the water on", BlockSoundSets.GLASS, 1.5F, Plumbing.Shower::new),
        WASHBASIN("Washbasin", Room.BATHROOM, null, 450, "Fills buckets and bottles with water", BlockSoundSets.STONE, 2, Plumbing.Sink::new),
        BATHROOM_MIRROR("Bathroom Mirror", Room.BATHROOM, null, 200, "Right-click for the light around it", BlockSoundSets.GLASS, 0.5F,
            properties -> new Fixture.Lit(properties, 1, 1, 14.8, 15, 15, 16)),
        TOILET("Toilet", Room.BATHROOM, null, 350, "Right-click to sit down, sneak to flush", BlockSoundSets.STONE, 1.5F, Plumbing.Toilet::new);

        public final String id = name().toLowerCase(Locale.ROOT);
        public final String title;
        public final Room room;
        /** What comes before the name, or null if there is only one. */
        public final List<String> variants;
        public final long cents;
        public final String hint;
        private final ResourceKey<BlockSoundSet> sounds;
        private final float strength;
        private final Function<BlockBehaviour.Properties, Block> maker;
        private final List<Block> blocks = new ArrayList<>();

        Piece(String title, Room room, List<String> variants, long price, String hint, ResourceKey<BlockSoundSet> sounds, float strength,
                Function<BlockBehaviour.Properties, Block> maker) {
            this.title = title;
            this.room = room;
            this.variants = variants;
            this.cents = price * 100;
            this.hint = hint;
            this.sounds = sounds;
            this.strength = strength;
            this.maker = maker;
        }

        public List<Block> blocks() {
            return Collections.unmodifiableList(blocks);
        }

        List<String> ids() {
            return variants == null ? List.of(id) : variants.stream().map(variant -> variant + "_" + id).collect(Collectors.toList());
        }

        boolean isMetal() {
            return sounds != BlockSoundSets.WOOL && sounds != BlockSoundSets.WOOD;
        }
    }

    private Home() {
    }

    static void registerBlocks(java.util.function.BiConsumer<String, Block> register) {
        for (Piece piece : Piece.values()) {
            for (String id : piece.ids()) {
                Block block = piece.maker.apply(Compat.furnitureProperties(id).strength(piece.strength, piece.strength * 2).sound(piece.sounds)
                    .lightLevel(Home::light));
                register.accept(id, block);
                piece.blocks.add(block);
            }
        }
    }

    private static int light(net.minecraft.world.level.block.state.BlockState state) {
        return state.getValueOrElse(Television.CHANNEL, 0) > 0 ? 10
            : state.getValueOrElse(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false) ? 13
            : state.getBlock() instanceof Wardrobe.Fridge && state.getValue(Wardrobe.OPEN) ? 9 : 0;
    }

    /** Every id with its name, for the language file. */
    static Stream<String[]> names() {
        return Stream.of(Piece.values()).flatMap(piece -> piece.variants == null ? Stream.<String[]>of(new String[] {piece.id, piece.title})
            : piece.variants.stream().map(variant -> new String[] {variant + "_" + piece.id, words(variant) + " " + piece.title}));
    }

    public static String words(String id) {
        return Stream.of(id.split("_")).map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1)).collect(Collectors.joining(" "));
    }
}
