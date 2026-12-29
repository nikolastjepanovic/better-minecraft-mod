package betterminecraft.furniture;

import betterminecraft.Compat;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Our own paintings. Each is bought as what it is, unlike the paintings of the game. */
public enum Art {
    ALPINE_LAKE("Alpine Lake", 4, 2, 600),
    HARBOR_LIGHTS("Harbor Lights", 3, 2, 500),
    GOLDEN_FIELDS("Golden Fields", 3, 2, 500),
    NORTHERN_LIGHTS("Northern Lights", 3, 2, 500),
    TREASURE_MAP("Treasure Map", 3, 2, 500),
    AUTUMN_BIRCHES("Autumn Birches", 2, 3, 500),
    RAINY_EVENING("Rainy Evening", 2, 3, 500),
    LAVENDER_HILLS("Lavender Hills", 2, 2, 350),
    KOI_POND("Koi Pond", 2, 2, 350),
    RED_SUN("Red Sun", 1, 2, 250),
    DEEP_BLUE("Deep Blue", 1, 2, 250),
    SIR_CREEPER("Sir Creeper", 1, 1, 150),
    SHAPES_AT_NOON("Shapes at Noon", 1, 1, 150),
    ECLIPSE("Eclipse", 1, 1, 150);

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    public final String title;
    public final int width;
    public final int height;
    public final long cents;

    Art(String title, int width, int height, long price) {
        this.title = title;
        this.width = width;
        this.height = height;
        this.cents = price * 100;
    }

    /** The painting to hang up, or an empty stack if the world does not know it. */
    public ItemStack create(MinecraftServer server) {
        ResourceKey<PaintingVariant> key = ResourceKey.create(Registries.PAINTING_VARIANT, Compat.modId(id));
        return server.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT).get(key).map(variant -> {
            ItemStack stack = new ItemStack(Items.PAINTING);
            stack.set(DataComponents.PAINTING_VARIANT, variant);
            stack.set(DataComponents.ITEM_MODEL, Compat.modId("painting_" + id));
            return stack;
        }).orElse(ItemStack.EMPTY);
    }

    /** What a painting drops, or null if it is not one of ours. */
    public static ItemStack of(PaintingVariant variant, MinecraftServer server) {
        for (Art art : values()) {
            if (variant.assetId().equals(Compat.modId(art.id))) {
                return art.create(server);
            }
        }
        return null;
    }
}
