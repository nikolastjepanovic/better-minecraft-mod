package betterminecraft.blueprint;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.world.level.block.state.BlockState;

/** Draws the designs that come with the mod. Everything above the lowest layer is air at the beginning. */
final class Canvas {
    final int width;
    final int height;
    final int length;
    private final Blueprint blueprint;
    private final Map<String, BlockState> known = new HashMap<>();
    /** Always the same, so that a design never changes. */
    private final Random random = new Random(7);

    Canvas(int width, int height, int length) {
        this.width = width;
        this.height = height;
        this.length = length;
        blueprint = new Blueprint(width, height, length);
        box(0, 1, 0, width - 1, height - 1, length - 1, "air");
    }

    Blueprint done() {
        return blueprint;
    }

    /** @param block one name, or several with | between them, from which one is picked by chance */
    void set(int x, int y, int z, String block) {
        if (!blueprint.contains(x, y, z)) {
            return;
        }
        String[] choice = block.split("\\|");
        String one = choice.length == 1 ? block : choice[random.nextInt(choice.length)];
        blueprint.set(x, y, z, known.computeIfAbsent(one, BlueprintFiles::block));
    }

    boolean isFree(int x, int y, int z) {
        BlockState state = blueprint.get(x, y, z);
        return state == null || state.isAir();
    }

    void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        for (int y = y0; y <= y1; y++) {
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    /** The four sides of a box. */
    void walls(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        box(x0, y0, z0, x1, y1, z0, block);
        box(x0, y0, z1, x1, y1, z1, block);
        box(x0, y0, z0, x0, y1, z1, block);
        box(x1, y0, z0, x1, y1, z1, block);
    }

    void corners(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        for (int x : new int[] {x0, x1}) {
            for (int z : new int[] {z0, z1}) {
                box(x, y0, z, x, y1, z, block);
            }
        }
    }

    void door(int x, int y, int z, String wood, String facing, String hinge) {
        set(x, y, z, wood + "_door[facing=" + facing + ",half=lower,hinge=" + hinge + "]");
        set(x, y + 1, z, wood + "_door[facing=" + facing + ",half=upper,hinge=" + hinge + "]");
    }

    /** @param facing where the head is */
    void bed(int x, int y, int z, String color, String facing) {
        int dx = facing.equals("east") ? 1 : facing.equals("west") ? -1 : 0;
        int dz = facing.equals("south") ? 1 : facing.equals("north") ? -1 : 0;
        set(x, y, z, color + "_bed[facing=" + facing + ",part=foot]");
        set(x + dx, y, z + dz, color + "_bed[facing=" + facing + ",part=head]");
    }

    /** A roof with its ridge from west to east. The gables are filled if there is a block for them. */
    void gable(int x0, int x1, int z0, int z1, int y, String stairs, String ridge, String fill) {
        for (int i = 0; z0 + i <= z1 - i; i++) {
            int north = z0 + i;
            int south = z1 - i;
            for (int x = x0; x <= x1; x++) {
                if (north == south) {
                    set(x, y + i, north, ridge);
                } else {
                    set(x, y + i, north, stairs + "[facing=south]");
                    set(x, y + i, south, stairs + "[facing=north]");
                    if (i > 0 && (x == x0 || x == x1)) { // a finer edge
                        set(x, y + i - 1, north, stairs + "[facing=north,half=top]");
                        set(x, y + i - 1, south, stairs + "[facing=south,half=top]");
                    }
                }
            }
            if (fill != null) {
                for (int x : new int[] {x0 + 1, x1 - 1}) {
                    box(x, y + i, north + 1, x, y + i, south - 1, fill);
                }
            }
        }
    }

    /** Whether a place belongs to a circle around the middle of a block. */
    private static boolean inside(int dx, int dz, double radius) {
        return dx * dx + dz * dz <= (radius + 0.35) * (radius + 0.35);
    }

    void disc(int cx, int y, int cz, double radius, String block) {
        int r = (int) Math.ceil(radius);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (inside(dx, dz, radius)) {
                    set(cx + dx, y, cz + dz, block);
                }
            }
        }
    }

    /** The outermost blocks of a disc. */
    void ring(int cx, int y, int cz, double radius, String block) {
        int r = (int) Math.ceil(radius);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (isRing(dx, dz, radius)) {
                    set(cx + dx, y, cz + dz, block);
                }
            }
        }
    }

    private static boolean isRing(int dx, int dz, double radius) {
        return inside(dx, dz, radius) && !(inside(dx + 1, dz, radius) && inside(dx - 1, dz, radius) && inside(dx, dz + 1, radius) && inside(dx, dz - 1, radius));
    }

    /** Every second block of a ring. */
    void crenels(int cx, int y, int cz, double radius, String block) {
        int r = (int) Math.ceil(radius);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (isRing(dx, dz, radius) && Math.floorMod((int) Math.round(Math.atan2(dz, dx) / Math.PI * radius * 2), 2) == 0) {
                    set(cx + dx, y, cz + dz, block);
                }
            }
        }
    }

    /** A pointed round roof. @param steep blocks up for one block in */
    int cone(int cx, int y, int cz, double radius, double steep, String block, String tip) {
        int top = (int) Math.round((radius + 0.5) * steep);
        for (int i = 0; i < top; i++) {
            double r = radius * (1 - i / (double) top);
            ring(cx, y + i, cz, r, block);
            if (r <= 1) {
                disc(cx, y + i, cz, r, block);
            }
        }
        set(cx, y + top, cz, tip);
        return y + top;
    }
}
