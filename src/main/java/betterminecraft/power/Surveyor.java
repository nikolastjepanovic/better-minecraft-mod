package betterminecraft.power;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.blueprint.Blueprint;
import betterminecraft.blueprint.Library;
import betterminecraft.shop.Screens;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Copies a building of the world into a blueprint: two corners, then a name. */
public final class Surveyor extends RightClickItem {
    public static final long CENTS = 5_000_00;
    private static final String MARK = "corners:";
    private static final double REACH = 6;
    private static final int MOST = 4_000_000;
    private static final int LONGEST = 256;
    private static final int SHOWN_TICKS = 20 * 60;

    /** The box that is drawn for a player. */
    private record Shown(List<Shape> shapes, int until) {
    }

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    Surveyor(Properties properties) {
        super(properties);
    }

    /** Dimension and corners, as far as they are chosen. */
    private static List<BlockPos> corners(ItemStack stack, ServerPlayer player) {
        List<BlockPos> corners = new ArrayList<>();
        String mark = Compat.mark(stack);
        if (mark.startsWith(MARK)) {
            String[] parts = mark.substring(MARK.length()).split(";");
            for (int i = 1; i < parts.length && parts[0].equals(Compat.dimension(Compat.level(player))); i++) {
                String[] xyz = parts[i].split(",");
                corners.add(new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2])));
            }
        }
        return corners;
    }

    @Override
    void activate(ServerPlayer player, ItemStack stack) {
        List<BlockPos> corners = corners(stack, player);
        if (Compat.isSneaking(player)) {
            if (corners.size() < 2) {
                Compat.hint(player, Compat.text("Right-click two opposite corners of the building first", ChatFormatting.RED));
            } else {
                MinecraftServer server = Compat.level(player).getServer();
                Screens.openText(player, server, "Name this blueprint", "Building", "Click to save this blueprint", name -> save(player, corners, name));
            }
            return;
        }
        if (corners.size() == 2) {
            corners.clear();
        }
        HitResult hit = player.pick(REACH, 1, false);
        corners.add(hit.getType() == HitResult.Type.BLOCK ? ((BlockHitResult) hit).getBlockPos() : player.blockPosition());
        StringBuilder mark = new StringBuilder(MARK + Compat.dimension(Compat.level(player)));
        for (BlockPos corner : corners) {
            mark.append(';').append(corner.getX()).append(',').append(corner.getY()).append(',').append(corner.getZ());
        }
        Compat.setMark(stack, mark.toString());
        show(player, corners);
        if (corners.size() == 1) {
            Compat.hint(player, Compat.text("Now the opposite corner, at the top. In the air, it is where you are", ChatFormatting.YELLOW));
        } else {
            AABB box = box(corners);
            Compat.hint(player, Compat.text((int) box.getXsize() + " x " + (int) box.getYsize() + " x " + (int) box.getZsize()
                + " blocks. Sneak + right-click to save", ChatFormatting.GREEN));
        }
    }

    private static AABB box(List<BlockPos> corners) {
        return new AABB(corners.get(0)).minmax(new AABB(corners.get(corners.size() - 1)));
    }

    private static void show(ServerPlayer player, List<BlockPos> corners) {
        hide(player.getUUID());
        ServerLevel level = (ServerLevel) Compat.level(player);
        SHOWN.put(player.getUUID(), new Shown(Shape.frame(level, corners.get(0), "blueprint_beam", box(corners).inflate(0.03), 0.06F),
            level.getServer().getTickCount() + SHOWN_TICKS));
    }

    private static void hide(UUID player) {
        Shown before = SHOWN.remove(player);
        if (before != null) {
            before.shapes.forEach(Shape::remove);
        }
    }

    public static void tick(MinecraftServer server) {
        if (!SHOWN.isEmpty() && server.getTickCount() % 20 == 0) {
            for (Map.Entry<UUID, Shown> entry : new ArrayList<>(SHOWN.entrySet())) {
                if (server.getTickCount() > entry.getValue().until) {
                    hide(entry.getKey());
                }
            }
        }
    }

    public static void clear() {
        new ArrayList<>(SHOWN.keySet()).forEach(Surveyor::hide);
    }

    private static void save(ServerPlayer player, List<BlockPos> corners, String name) {
        player.closeContainer();
        AABB box = box(corners);
        ServerLevel level = (ServerLevel) Compat.level(player);
        int width = (int) box.getXsize();
        int height = (int) box.getYsize();
        int length = (int) box.getZsize();
        if (Math.max(width, length) > LONGEST || (long) width * height * length > MOST) {
            Compat.tell(player, Compat.text("This is too large. A blueprint can be " + LONGEST + " blocks long", ChatFormatting.RED));
            return;
        }
        Blueprint blueprint = new Blueprint(width, height, length);
        BlockPos start = BlockPos.containing(box.minX, box.minY, box.minZ);
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < length; z++) {
                if (!level.hasChunkAt(start.offset(x, 0, z))) {
                    Compat.tell(player, Compat.text("You are too far away. Stand closer to the building", ChatFormatting.RED));
                    return;
                }
                for (int y = 0; y < height; y++) {
                    blueprint.set(x, y, z, level.getBlockState(start.offset(x, y, z)));
                }
            }
        }
        if (blueprint.count() == 0) {
            Compat.tell(player, Compat.text("There is nothing but air", ChatFormatting.RED));
            return;
        }
        try {
            String file = Library.save(blueprint, name);
            hide(player.getUUID());
            Compat.tell(player, Compat.text("Saved: " + Library.title(file) + String.format(java.util.Locale.ROOT, ", %,d blocks", blueprint.count())
                + ". Choose it in the window of a Builder Station", ChatFormatting.GREEN));
        } catch (IOException e) {
            BetterMinecraftMod.LOGGER.error("Could not save a blueprint", e);
            Compat.tell(player, Compat.text("The file could not be written", ChatFormatting.RED));
        }
    }
}
