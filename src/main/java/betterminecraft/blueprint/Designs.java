package betterminecraft.blueprint;

import java.util.function.Supplier;

/** The buildings that come with the mod. Their front is in the south, and their lowest layer replaces the ground. */
public enum Designs {
    COTTAGE("cottage", "Cottage", "oak_door", "A cosy house with everything for the first nights", Designs::cottage),
    VILLA("villa", "Modern Villa", "white_concrete", "Two floors, much glass, a terrace and a pool", Designs::villa),
    BARN("barn", "Barn", "hay_block", "Room for animals below and hay above", Designs::barn),
    TOWER("tower", "Watchtower", "stone_bricks", "Look out over the land from the top", Designs::tower),
    LIGHTHOUSE("lighthouse", "Lighthouse", "sea_lantern", "Red and white, for the coast", Designs::lighthouse),
    BRIDGE("bridge", "Stone Bridge", "stone_brick_wall", "Three arches, 33 blocks long", Designs::bridge),
    CASTLE("castle", "Castle", "blue_banner", "Walls, four towers, a gatehouse and a keep with a great hall", Designs::castle);

    public final String id;
    public final String title;
    public final String icon;
    public final String description;
    private final Supplier<Blueprint> plan;
    private Blueprint built;

    Designs(String id, String title, String icon, String description, Supplier<Blueprint> plan) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.description = description;
        this.plan = plan;
    }

    static Designs byId(String id) {
        for (Designs design : values()) {
            if (design.id.equals(id)) {
                return design;
            }
        }
        return null;
    }

    public synchronized Blueprint build() {
        if (built == null) {
            built = plan.get();
        }
        return built;
    }

    private static final String STONE = "stone_bricks|stone_bricks|stone_bricks|stone_bricks|stone_bricks|cracked_stone_bricks|mossy_stone_bricks";
    private static final String ROUGH = "cobblestone|cobblestone|stone|andesite|mossy_cobblestone";

    // --- cottage

    private static Blueprint cottage() {
        Canvas c = new Canvas(13, 12, 14);
        // House from 2,1 to 10,8, porch in front
        c.box(2, 0, 1, 10, 0, 8, "spruce_planks");
        c.walls(2, 0, 1, 10, 0, 8, "cobblestone");
        c.box(4, 0, 9, 8, 0, 10, "spruce_planks");
        c.box(6, 0, 11, 6, 0, 13, "dirt_path");
        c.walls(2, 1, 1, 10, 1, 8, ROUGH);
        c.walls(2, 2, 1, 10, 3, 8, "white_terracotta");
        c.walls(2, 4, 1, 10, 4, 8, "stripped_spruce_log[axis=x]");
        for (int z = 1; z <= 8; z++) {
            c.set(2, 4, z, "stripped_spruce_log[axis=z]");
            c.set(10, 4, z, "stripped_spruce_log[axis=z]");
        }
        c.corners(2, 1, 1, 10, 4, 8, "spruce_log");
        for (int x : new int[] {4, 8}) {
            c.box(x, 1, 8, x, 3, 8, "spruce_log");
            c.box(x, 1, 1, x, 3, 1, "spruce_log");
        }
        c.gable(1, 11, 0, 9, 4, "dark_oak_stairs", "dark_oak_slab", "white_terracotta");
        c.box(2, 4, 1, 10, 4, 1, "stripped_spruce_log[axis=x]");
        c.box(2, 4, 8, 10, 4, 8, "stripped_spruce_log[axis=x]");
        // Windows with shutters
        for (int x : new int[] {3, 9}) {
            c.set(x, 2, 8, "glass_pane");
            c.set(x, 3, 8, "glass_pane");
            c.set(x, 1, 9, "spruce_trapdoor[facing=south,half=top,open=true]");
        }
        for (int z : new int[] {4, 5}) {
            for (int x : new int[] {2, 10}) {
                c.box(x, 2, z, x, 3, z, "glass_pane");
                c.set(x, 6, z, "glass_pane");
            }
        }
        for (int x : new int[] {5, 6, 7}) {
            c.box(x, 2, 1, x, 3, 1, "glass_pane");
        }
        c.door(6, 1, 8, "spruce", "north", "left");
        c.set(5, 3, 8, "glass_pane");
        c.set(7, 3, 8, "glass_pane");
        c.set(6, 3, 8, "stripped_spruce_log[axis=x]");
        // Porch
        for (int x : new int[] {4, 8}) {
            c.box(x, 1, 10, x, 2, 10, "spruce_fence");
        }
        for (int x = 3; x <= 9; x++) {
            c.set(x, 3, 10, "dark_oak_slab[type=bottom]");
            c.set(x, 3, 9, "dark_oak_slab[type=top]");
        }
        c.set(5, 2, 9, "wall_torch[facing=south]");
        c.set(7, 2, 9, "wall_torch[facing=south]");
        c.set(3, 0, 10, "grass_block");
        c.set(9, 0, 10, "grass_block");
        c.set(3, 1, 10, "flowering_azalea");
        c.set(9, 1, 10, "flowering_azalea");
        // Chimney
        c.box(9, 1, 2, 9, 9, 2, "bricks");
        c.set(9, 1, 3, "campfire[facing=south,lit=true]");
        c.set(8, 1, 2, "bricks");
        c.set(8, 2, 2, "brick_slab");
        c.set(9, 10, 2, "campfire[lit=true]");
        // Inside
        c.bed(3, 1, 3, "red", "north");
        c.bed(4, 1, 3, "red", "north");
        c.set(5, 1, 2, "spruce_trapdoor[half=top]");
        c.set(5, 2, 2, "lantern");
        c.set(3, 1, 7, "crafting_table");
        c.set(3, 1, 6, "furnace[facing=east]");
        c.set(3, 1, 5, "barrel[facing=up]");
        c.set(9, 1, 7, "bookshelf");
        c.set(9, 2, 7, "bookshelf");
        c.set(8, 1, 6, "spruce_stairs[facing=east]");
        c.box(5, 1, 4, 7, 1, 6, "green_carpet");
        c.set(6, 5, 5, "iron_chain");
        c.set(6, 4, 5, "lantern[hanging=true]");
        c.box(3, 6, 5, 9, 6, 5, "stripped_spruce_log[axis=x]");
        return c.done();
    }

    // --- villa

    private static Blueprint villa() {
        Canvas c = new Canvas(27, 13, 21);
        String white = "white_concrete";
        String gray = "gray_concrete";
        String wood = "stripped_oak_log[axis=x]";
        c.box(0, 0, 0, 26, 0, 20, "smooth_stone");
        // Ground floor, 2..17 x 2..11
        c.box(2, 0, 2, 17, 0, 11, "birch_planks");
        c.walls(2, 1, 2, 17, 4, 11, white);
        c.box(2, 1, 2, 2, 4, 11, gray);
        c.box(1, 5, 1, 24, 5, 13, white);
        c.box(3, 5, 3, 16, 5, 10, "birch_planks");
        // Glass front and wooden entrance
        c.box(8, 1, 11, 16, 4, 11, "glass_pane");
        c.box(12, 1, 11, 12, 4, 11, gray);
        c.box(3, 1, 11, 7, 4, 11, wood);
        c.door(5, 1, 11, "dark_oak", "north", "left");
        c.door(6, 1, 11, "dark_oak", "north", "right");
        c.box(4, 3, 2, 7, 3, 2, "glass_pane");
        c.box(17, 2, 4, 17, 3, 9, "glass_pane");
        // Covered terrace in the east
        c.box(18, 0, 2, 24, 0, 12, "spruce_planks");
        c.box(24, 1, 1, 24, 4, 1, gray);
        c.box(24, 1, 13, 24, 4, 13, gray);
        c.box(20, 1, 5, 22, 1, 5, "quartz_stairs[facing=north]");
        c.set(19, 1, 6, "quartz_stairs[facing=west]");
        c.set(21, 1, 7, "spruce_trapdoor[half=top]");
        c.set(23, 1, 3, "potted_flowering_azalea_bush");
        // Upper floor, 6..22 x 3..10, stands over the terrace
        c.walls(6, 6, 3, 22, 9, 10, white);
        c.box(22, 6, 3, 22, 9, 10, gray);
        c.box(8, 6, 10, 20, 8, 10, "glass_pane");
        c.box(14, 6, 10, 14, 9, 10, gray);
        c.box(6, 7, 5, 6, 8, 8, "glass_pane");
        c.box(17, 5, 4, 21, 5, 9, "birch_planks");
        c.box(5, 10, 2, 23, 10, 11, white);
        c.walls(5, 11, 2, 23, 11, 11, "smooth_quartz_slab");
        for (int x = 7; x <= 21; x++) { // sun blades over the windows
            c.set(x, 9, 11, "stripped_oak_log[axis=x]");
        }
        for (int x = 9; x <= 19; x += 5) {
            c.box(x, 11, 5, x + 2, 11, 7, "daylight_detector");
        }
        // Balcony on the roof of the ground floor
        c.box(1, 6, 13, 24, 6, 13, "glass_pane");
        c.box(1, 6, 1, 1, 6, 13, "glass_pane");
        c.box(24, 6, 1, 24, 6, 13, "glass_pane");
        c.box(1, 6, 1, 24, 6, 1, "glass_pane");
        c.door(10, 6, 10, "birch", "north", "left");
        c.set(10, 8, 10, "glass_pane");
        c.set(3, 6, 4, "potted_flowering_azalea_bush"); // they do not grow on concrete
        c.set(3, 6, 8, "potted_azalea_bush");
        // Stairs inside
        for (int i = 0; i < 5; i++) {
            c.set(8 + i, 1 + i, 4, "birch_stairs[facing=east]");
            c.set(8 + i, 5, 4, i < 4 ? "air" : "birch_stairs[facing=east]");
            if (i > 0) {
                c.box(8 + i, 1, 4, 8 + i, i, 4, "birch_planks");
            }
        }
        c.box(7, 6, 5, 11, 6, 5, "glass_pane");
        // Living room and kitchen
        c.box(9, 1, 7, 12, 1, 9, "light_gray_carpet");
        c.box(9, 1, 6, 12, 1, 6, "gray_wool");
        c.set(3, 1, 3, "smoker[facing=south]");
        c.box(4, 1, 3, 6, 1, 3, "smooth_quartz");
        c.set(5, 1, 3, "cauldron");
        c.box(3, 1, 5, 3, 2, 5, "barrel[facing=east]");
        c.box(15, 1, 4, 15, 1, 6, "dark_oak_slab[type=top]");
        c.set(14, 1, 5, "dark_oak_stairs[facing=west]");
        c.set(16, 1, 9, "potted_bamboo");
        c.bed(20, 6, 6, "white", "east");
        c.bed(20, 6, 7, "white", "east");
        c.set(21, 6, 5, "bookshelf");
        c.set(21, 6, 8, "bookshelf");
        c.box(17, 6, 5, 18, 6, 8, "cyan_carpet");
        for (int[] at : new int[][] {{5, 4, 6}, {10, 4, 7}, {15, 4, 7}, {21, 4, 4}, {21, 4, 10}, {10, 9, 7}, {18, 9, 7}}) {
            c.set(at[0], at[1], at[2], "lantern[hanging=true]");
        }
        // Pool and garden
        c.box(9, 0, 14, 22, 0, 19, "smooth_quartz");
        c.box(10, 0, 15, 21, 0, 18, "water");
        c.set(23, 1, 16, "smooth_quartz_slab");
        c.box(24, 0, 14, 25, 0, 19, "grass_block");
        c.box(1, 0, 14, 7, 0, 19, "grass_block");
        c.box(5, 0, 12, 6, 0, 20, "smooth_stone_slab[type=double]");
        c.box(1, 1, 20, 4, 1, 20, "oak_leaves");
        c.box(1, 1, 14, 1, 1, 19, "oak_leaves");
        for (int z = 14; z <= 19; z++) {
            c.set(25, 1, z, "oak_leaves");
        }
        c.box(3, 1, 17, 3, 3, 17, "birch_log");
        c.box(2, 4, 16, 4, 5, 18, "birch_leaves");
        c.set(3, 6, 17, "birch_leaves");
        c.box(3, 4, 17, 3, 4, 17, "birch_log");
        c.set(8, 1, 14, "lantern");
        c.set(23, 1, 19, "lantern");
        return c.done();
    }

    // --- barn

    private static Blueprint barn() {
        Canvas c = new Canvas(17, 14, 19);
        String red = "red_terracotta";
        c.box(2, 0, 2, 14, 0, 16, "coarse_dirt|dirt|coarse_dirt");
        c.walls(2, 0, 2, 14, 0, 16, "cobblestone");
        c.walls(2, 1, 2, 14, 1, 16, "cobblestone");
        c.walls(2, 2, 2, 14, 5, 16, red);
        for (int z = 2; z <= 16; z += 7) {
            c.box(2, 1, z, 2, 5, z, "stripped_birch_log");
            c.box(14, 1, z, 14, 5, z, "stripped_birch_log");
        }
        // Roof with a bend, ridge from north to south
        int[] rise = {0, 2, 4, 5, 6, 7, 8};
        for (int i = 0; i < 8; i++) {
            int west = 1 + i;
            int east = 15 - i;
            for (int z = 1; z <= 17; z++) {
                int y = 5 + (i < 7 ? rise[i] : 8);
                if (west == east) {
                    c.set(west, 5 + 8, z, "dark_oak_slab");
                } else {
                    c.set(west, y, z, "dark_oak_stairs[facing=east]");
                    c.set(east, y, z, "dark_oak_stairs[facing=west]");
                    if (i > 0 && i < 3) {
                        c.set(west, y - 1, z, "dark_oak_planks");
                        c.set(east, y - 1, z, "dark_oak_planks");
                    }
                }
                if ((z == 2 || z == 16) && west < east) {
                    c.box(west + 1, y, z, east - 1, y, z, red);
                    if (i > 0 && i < 3) {
                        c.box(west + 1, y - 1, z, east - 1, y - 1, z, red);
                    }
                }
            }
        }
        // Gates with white crosses, and a hatch for the hay
        for (int z : new int[] {2, 16}) {
            c.box(6, 1, z, 10, 4, z, "air");
            c.box(5, 1, z, 5, 5, z, "stripped_birch_log");
            c.box(11, 1, z, 11, 5, z, "stripped_birch_log");
            c.box(5, 5, z, 11, 5, z, "stripped_birch_log[axis=x]");
            c.box(7, 7, z, 9, 9, z, "stripped_birch_log[axis=x]");
            c.box(8, 7, z, 8, 8, z, "air");
        }
        for (int x : new int[] {6, 7, 9, 10}) {
            c.set(x, 1, 16, "birch_fence_gate[facing=south,open=true]");
        }
        // Boxes for animals on both sides, and a floor for the hay above them
        for (int z = 3; z <= 15; z++) {
            for (int x : new int[] {5, 11}) {
                c.set(x, 1, z, z == 5 || z == 9 || z == 13 ? "birch_fence_gate[facing=east]" : "birch_fence");
            }
            c.box(3, 5, z, 4, 5, z, "birch_planks");
            c.box(12, 5, z, 13, 5, z, "birch_planks");
        }
        for (int z : new int[] {7, 11}) {
            c.box(3, 1, z, 4, 1, z, "birch_fence");
            c.box(12, 1, z, 13, 1, z, "birch_fence");
        }
        for (int z : new int[] {3, 7, 11, 15}) {
            c.box(5, 2, z, 5, 5, z, "stripped_birch_log");
            c.box(11, 2, z, 11, 5, z, "stripped_birch_log");
        }
        for (int z : new int[] {4, 8, 12}) {
            c.set(3, 1, z, "hay_block");
            c.set(13, 1, z, "water_cauldron[level=3]");
            c.set(2, 3, z + 1, "glass_pane");
            c.set(14, 3, z + 1, "glass_pane");
        }
        c.box(3, 6, 4, 4, 6, 8, "hay_block");
        c.box(3, 7, 5, 3, 7, 7, "hay_block");
        c.box(12, 6, 9, 13, 6, 14, "hay_block");
        c.box(4, 1, 15, 4, 5, 15, "ladder[facing=north]");
        c.box(6, 0, 1, 10, 0, 18, "dirt_path");
        for (int z : new int[] {5, 9, 13}) {
            c.set(8, 12, z, "iron_chain");
            c.set(8, 11, z, "iron_chain");
            c.set(8, 10, z, "lantern[hanging=true]");
        }
        return c.done();
    }

    // --- watchtower

    private static Blueprint tower() {
        Canvas c = new Canvas(13, 32, 13);
        int m = 6;
        c.disc(m, 0, m, 4.5, STONE);
        for (int y = 1; y <= 17; y++) {
            c.ring(m, y, m, y < 3 ? 4.5 : 4, y < 3 ? ROUGH : STONE);
        }
        roundStairs(c, m, 1, 17, 4);
        // The platform sticks out on small supports
        c.ring(m, 17, m, 5, "stone_brick_slab[type=top]");
        c.disc(m, 18, m, 5, "spruce_planks");
        c.ring(m, 18, m, 5, "chiseled_stone_bricks");
        c.ring(m, 19, m, 5, "stone_brick_wall");
        c.crenels(m, 20, m, 5, "stone_brick_slab");
        for (int[] at : new int[][] {{3, 3}, {9, 3}, {3, 9}, {9, 9}}) {
            c.box(at[0], 19, at[1], at[0], 22, at[1], "spruce_log");
        }
        int tip = c.cone(m, 23, m, 5, 1.2, "dark_oak_planks", "dark_oak_fence");
        c.set(m, tip + 1, m, "lightning_rod");
        c.box(3, 23, m, 9, 23, m, "stripped_spruce_log[axis=x]");
        c.set(m, 22, m, "lantern[hanging=true]");
        // The hole for the stairs
        c.door(m, 1, 10, "spruce", "north", "left");
        c.set(m, 1, 11, "air");
        c.set(m, 3, 10, STONE);
        c.set(5, 3, 11, "wall_torch[facing=south]");
        c.set(7, 3, 11, "wall_torch[facing=south]");
        for (int y : new int[] {5, 10, 14}) {
            c.set(m, y, 2, "iron_bars");
            c.set(m, y + 1, 2, "iron_bars");
            c.set(2, y, m, "iron_bars");
            c.set(10, y, m, "iron_bars");
            c.set(m, y, 10, "iron_bars");
        }
        return c.done();
    }

    /** Stairs that wind around a pillar, inside a round tower. */
    private static void roundStairs(Canvas c, int m, int from, int to, int radius) {
        int[][] around = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
        c.box(m, from, m, m, to + 1, m, "stone_bricks");
        for (int y = from; y <= to; y++) {
            for (int half = 0; half < 2; half++) {
                int step = ((y - from) * 2 + half) % 8;
                for (int r = 1; r < radius; r++) {
                    int dx = around[step][0] * r;
                    int dz = around[step][1] * r;
                    if (dx * dx + dz * dz <= (radius - 0.6) * (radius - 0.6)) {
                        c.set(m + dx, y, m + dz, "stone_brick_slab[type=" + (half == 0 ? "bottom" : "top") + "]");
                        // Fill the gap beside the corner steps
                        if (dx != 0 && dz != 0 && r == 1) {
                            c.set(m + 2 * dx, y, m + dz, "stone_brick_slab[type=" + (half == 0 ? "bottom" : "top") + "]");
                            c.set(m + dx, y, m + 2 * dz, "stone_brick_slab[type=" + (half == 0 ? "bottom" : "top") + "]");
                        }
                    }
                }
            }
            if (y % 5 == 0) {
                c.set(m + 1, y + 2, m, c.isFree(m + 1, y + 2, m) ? "wall_torch[facing=east]" : "stone_brick_slab");
            }
        }
    }

    // --- lighthouse

    private static Blueprint lighthouse() {
        Canvas c = new Canvas(15, 40, 15);
        int m = 7;
        c.disc(m, 0, m, 7, ROUGH);
        c.ring(m, 1, m, 7, "cobblestone_wall");
        c.box(m - 1, 1, 14, m + 1, 1, 14, "air");
        c.box(m - 1, 1, 13, m + 1, 1, 13, "air");
        for (int y = 1; y <= 24; y++) {
            double radius = y <= 8 ? 5 : y <= 16 ? 4.5 : 4;
            String color = (y - 1) / 4 % 2 == 0 ? "white_concrete" : "red_concrete";
            c.ring(m, y, m, radius, y <= 1 ? "stone_bricks" : color);
        }
        c.disc(m, 24, m, 4, "stone_bricks");
        c.ring(m, 24, m, 5, "stone_brick_stairs[half=top]");
        c.disc(m, 25, m, 5, "smooth_stone");
        c.ring(m, 26, m, 5, "iron_bars");
        // The room of the light
        c.ring(m, 26, m, 3, "stone_bricks");
        for (int y = 27; y <= 30; y++) {
            c.ring(m, y, m, 3, "glass");
        }
        for (int[] at : new int[][] {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            c.box(m + at[0], 26, m + at[1], m + at[0], 30, m + at[1], "gray_concrete");
        }
        c.box(m, 26, m, m, 26, m, "polished_andesite");
        c.box(m - 1, 27, m - 1, m + 1, 29, m + 1, "sea_lantern");
        c.disc(m, 31, m, 4, "gray_concrete");
        int tip = c.cone(m, 32, m, 3.5, 1, "red_concrete", "red_concrete");
        c.set(m, tip + 1, m, "lightning_rod");
        // Up on ladders, with floors on the way
        for (int y : new int[] {8, 16}) {
            c.disc(m, y, m, 3.4, "spruce_planks");
        }
        c.box(m, 1, m - 4, m, 26, m - 4, "white_concrete");
        c.box(m, 1, m - 3, m, 25, m - 3, "ladder[facing=south]");
        c.set(m, 26, m - 3, "stone_bricks");
        c.set(m, 26, m - 2, "air");
        c.box(m, 25, m - 2, m, 25, m - 2, "smooth_stone");
        c.box(m, 26, m + 3, m, 27, m + 3, "air");
        c.set(m, 26, m - 3, "ladder[facing=south]");
        c.set(m, 26, m - 4, "stone_bricks");
        c.box(m, 27, m - 3, m, 28, m - 3, "glass");
        c.door(m, 1, m + 5, "spruce", "north", "left");
        for (int y : new int[] {5, 11, 13, 19}) {
            c.set(m, y, m + (y <= 8 ? 5 : y <= 16 ? 5 : 4), "glass_pane");
            c.set(m + (y <= 8 ? 5 : y <= 16 ? 5 : 4), y, m, "glass_pane");
            c.set(m - (y <= 8 ? 5 : y <= 16 ? 5 : 4), y, m, "glass_pane");
        }
        for (int y : new int[] {3, 11, 19}) {
            c.set(m + 2, y, m, "lantern");
            c.set(m + 2, y - 1, m, y == 3 ? "barrel" : "spruce_fence");
        }
        c.set(m + 2, 1, m, "barrel");
        c.set(m + 2, 9, m, "spruce_planks");
        c.set(m + 2, 17, m, "spruce_planks");
        c.bed(m - 2, 9, m + 1, "blue", "north");
        c.set(m - 2, 9, m + 2, "chest[facing=east]");
        return c.done();
    }

    // --- bridge

    private static Blueprint bridge() {
        Canvas c = new Canvas(9, 12, 33);
        for (int z = 0; z < 33; z++) {
            int deck = 6 + (int) Math.round(2.4 * Math.sin(Math.PI * z / 32));
            // Three arches: how far the open part reaches up at this place
            double arch = ((z - 1) % 10.5 - 4.75) / 4.4;
            int open = Math.abs(arch) >= 1 || z < 1 || z > 31 ? -1 : (int) Math.round((deck - 1.4) * Math.sqrt(1 - arch * arch));
            for (int x = 1; x <= 7; x++) {
                boolean edge = x == 1 || x == 7;
                for (int y = 0; y < deck; y++) {
                    if (y >= open) {
                        c.set(x, y, z, y == open && open > 0 ? "polished_andesite" : edge ? STONE : "stone");
                    } else if (y == 0) {
                        continue;
                    }
                }
                c.set(x, deck, z, edge ? "chiseled_stone_bricks" : "stone_bricks|andesite|cobblestone|stone_bricks");
                if (edge) {
                    c.set(x, deck + 1, z, z % 8 == 4 ? "stone_bricks" : "stone_brick_wall");
                    if (z % 8 == 4) {
                        c.set(x, deck + 2, z, "stone_brick_wall");
                        c.set(x, deck + 3, z, "lantern");
                    }
                }
            }
            if (open < 0 && z > 0 && z < 32) { // piers stand out at the foot
                for (int y = 0; y < 4; y++) {
                    c.set(0, y, z, y == 3 ? "stone_brick_slab" : ROUGH);
                    c.set(8, y, z, y == 3 ? "stone_brick_slab" : ROUGH);
                }
            }
        }
        return c.done();
    }

    // --- castle

    private static final int SIDE = 53;

    private static Blueprint castle() {
        Canvas c = new Canvas(SIDE, 44, SIDE);
        int low = 6;
        int high = SIDE - 7;
        // Courtyard
        c.box(low, 0, low, high, 0, high, "grass_block");
        // Walls with a walkway on top, 3 thick
        for (int side = 0; side < 4; side++) {
            for (int along = low; along <= high; along++) {
                for (int deep = -1; deep <= 1; deep++) {
                    for (int y = 0; y <= 9; y++) {
                        String block = y == 0 || y <= 2 && deep == -1 ? ROUGH : y == 8 && deep == 1 ? "stone_brick_slab[type=top]" : STONE;
                        if (deep != 1 || y == 0 || y == 8) {
                            wall(c, side, along, deep, y, y == 9 ? deep == -1 ? STONE : "air" : block);
                        }
                    }
                }
                wall(c, side, along, -1, 10, along % 2 == 0 ? "stone_bricks" : "air");
                if (along % 6 == 0) { // supports of the walkway and arrow slits
                    for (int y = 1; y <= 7; y++) {
                        wall(c, side, along, 1, y, "stone_brick_wall");
                    }
                    wall(c, side, along + 3, -1, 5, "iron_bars");
                    wall(c, side, along + 3, 0, 5, "air");
                }
            }
        }
        for (int x : new int[] {low, high}) {
            for (int z : new int[] {low, high}) {
                castleTower(c, x, z);
            }
        }
        gatehouse(c, SIDE / 2, high);
        keep(c, SIDE / 2);
        courtyard(c, SIDE / 2);
        return c.done();
    }

    /** @param deep -1 outside, 1 inside */
    private static void wall(Canvas c, int side, int along, int deep, int y, String block) {
        int low = 6;
        int high = SIDE - 7;
        switch (side) {
            case 0 -> c.set(along, y, low + deep, block);
            case 1 -> c.set(along, y, high - deep, block);
            case 2 -> c.set(low + deep, y, along, block);
            default -> c.set(high - deep, y, along, block);
        }
    }

    private static void castleTower(Canvas c, int x, int z) {
        c.disc(x, 0, z, 5, ROUGH);
        for (int y = 1; y <= 16; y++) {
            c.disc(x, y, z, 4, "air");
            c.ring(x, y, z, 5, y <= 2 ? ROUGH : STONE);
        }
        c.disc(x, 9, z, 4, "spruce_planks");
        c.disc(x, 17, z, 5, "spruce_planks");
        c.ring(x, 16, z, 6, "stone_brick_slab[type=top]");
        c.ring(x, 17, z, 6, STONE);
        c.ring(x, 18, z, 6, STONE);
        c.crenels(x, 19, z, 6, "stone_bricks");
        // A smaller room on top carries the roof
        for (int y = 18; y <= 21; y++) {
            c.ring(x, y, z, 4, STONE);
        }
        int tip = c.cone(x, 22, z, 5, 1.7, "blue_concrete|blue_concrete|blue_concrete|blue_terracotta", "stone_brick_wall");
        c.set(x, tip + 1, z, "lightning_rod");
        int inX = x < SIDE / 2 ? 1 : -1;
        int inZ = z < SIDE / 2 ? 1 : -1;
        // Doors to the court and to both walkways
        for (int y = 1; y <= 2; y++) {
            c.set(x + 3 * inX, y, z + 4 * inZ, "air");
            c.set(x + 4 * inX, y, z + 3 * inZ, "air");
            c.set(x + 3 * inX, y, z + 3 * inZ, "air");
            c.set(x + 4 * inX, y, z + 4 * inZ, "air");
        }
        for (int y = 9; y <= 11; y++) {
            c.box(x + 5 * inX, y, z, x + 5 * inX, y, z + inZ, y == 9 ? "stone_bricks" : "air");
            c.box(x, y, z + 5 * inZ, x + inX, y, z + 5 * inZ, y == 9 ? "stone_bricks" : "air");
        }
        // The walkway leads in one block lower
        c.set(x + 5 * inX, 9, z, "air");
        c.set(x, 9, z + 5 * inZ, "air");
        c.set(x + 4 * inX, 9, z, "stone_brick_stairs[facing=" + (inX > 0 ? "west" : "east") + "]");
        c.set(x, 9, z + 4 * inZ, "stone_brick_stairs[facing=" + (inZ > 0 ? "north" : "south") + "]");
        // Ladder all the way up
        c.box(x - 4 * inX, 1, z, x - 4 * inX, 18, z, STONE);
        c.box(x - 3 * inX, 1, z, x - 3 * inX, 17, z, "ladder[facing=" + (inX > 0 ? "east" : "west") + "]");
        c.box(x + 4 * inX, 18, z, x + 4 * inX, 19, z, "air");
        for (int y : new int[] {5, 13}) {
            c.box(x - 5 * inX, y, z, x - 5 * inX, y + 1, z, "iron_bars");
            c.box(x, y, z - 5 * inZ, x, y + 1, z - 5 * inZ, "iron_bars");
            c.set(x + inX, y - 4 == 1 ? 8 : 16, z + inZ, "lantern[hanging=true]");
        }
        c.box(x, 20, z - 4 * inZ, x, 20, z - 4 * inZ, "iron_bars");
        c.set(x, 21, z, "lantern[hanging=true]");
        c.box(x - 1, 22, z, x + 1, 22, z, "stripped_spruce_log[axis=x]");
    }

    private static void gatehouse(Canvas c, int m, int z) {
        // Two half towers with the gate between them, in front of the wall
        for (int side : new int[] {-1, 1}) {
            int x = m + 5 * side;
            c.disc(x, 0, z + 1, 3, ROUGH);
            for (int y = 1; y <= 14; y++) {
                c.disc(x, y, z + 1, 2, "air");
                c.ring(x, y, z + 1, 3, y <= 2 ? ROUGH : STONE);
            }
            c.disc(x, 9, z + 1, 2, "spruce_planks");
            c.disc(x, 15, z + 1, 3, "stone_bricks");
            c.ring(x, 15, z + 1, 4, "stone_brick_stairs[half=top]");
            c.ring(x, 16, z + 1, 4, STONE);
            c.crenels(x, 17, z + 1, 4, "stone_bricks");
            c.box(x, 5, z + 4, x, 6, z + 4, "iron_bars");
            c.box(x, 11, z + 4, x, 12, z + 4, "iron_bars");
            c.box(x - side * 3, 9, z, x - side * 3, 11, z, "air");
            c.box(x + side * 3, 9, z, x + side * 3, 11, z, "air");
            c.set(x + side * 3, 9, z, "stone_brick_stairs[facing=" + (side > 0 ? "west" : "east") + "]");
            c.box(x, 1, z - 1, x, 14, z - 1, "ladder[facing=south]");
            c.set(x, 15, z - 1, "spruce_trapdoor[half=top]");
            c.box(x, 1, z - 2, x, 14, z - 2, STONE);
            c.box(x - side, 1, z - 2, x - side, 2, z - 2, "air");
            c.set(x, 8, z + 1, "lantern[hanging=true]");
            c.set(x + 0, 14, z + 1, "lantern[hanging=true]");
        }
        c.box(m - 2, 0, z - 2, m + 2, 0, z + 5, "cobblestone|stone_bricks|andesite");
        c.box(m - 2, 1, z - 2, m + 2, 5, z + 3, "air");
        c.box(m - 2, 6, z - 1, m + 2, 8, z + 2, STONE);
        c.box(m - 2, 9, z - 1, m + 2, 9, z + 2, "spruce_planks");
        c.box(m - 2, 10, z - 1, m + 2, 13, z + 2, "air");
        c.box(m - 2, 10, z + 2, m + 2, 13, z + 2, STONE);
        c.box(m - 2, 10, z - 1, m + 2, 13, z - 1, STONE);
        c.box(m - 1, 11, z + 2, m + 1, 12, z + 2, "glass_pane");
        c.box(m - 1, 11, z - 1, m + 1, 12, z - 1, "glass_pane");
        c.box(m - 2, 14, z - 1, m + 2, 14, z + 2, "stone_bricks");
        for (int x = m - 2; x <= m + 2; x += 2) {
            c.set(x, 15, z + 2, "stone_bricks");
            c.set(x, 15, z - 1, "stone_bricks");
        }
        // Arch and portcullis, drawn up
        for (int deep = z - 1; deep <= z + 2; deep++) {
            c.set(m - 2, 5, deep, "stone_brick_stairs[facing=west,half=top]");
            c.set(m + 2, 5, deep, "stone_brick_stairs[facing=east,half=top]");
        }
        c.box(m - 1, 5, z + 1, m + 1, 5, z + 1, "iron_bars");
        c.set(m, 4, z + 1, "iron_bars");
        c.set(m, 8, z + 3, "blue_wall_banner[facing=south]");
        c.set(m - 2, 8, z + 3, "wall_torch[facing=south]");
        c.set(m + 2, 8, z + 3, "wall_torch[facing=south]");
        c.set(m - 5, 9, z + 5, "blue_wall_banner[facing=south]");
        c.set(m + 5, 9, z + 5, "blue_wall_banner[facing=south]");
    }

    private static void keep(Canvas c, int m) {
        int x0 = m - 11;
        int x1 = m + 11;
        int z0 = 10;
        int z1 = 25;
        c.box(x0, 0, z0, x1, 0, z1, "polished_andesite|stone_bricks|polished_andesite");
        c.box(x0, 1, z0, x1, 18, z1, "air");
        c.walls(x0, 0, z0, x1, 2, z1, ROUGH);
        c.walls(x0, 3, z0, x1, 17, z1, STONE);
        // Buttresses and tall windows
        for (int x = x0; x <= x1; x += 11) {
            c.box(x, 0, z1 + 1, x, 12, z1 + 1, STONE);
            c.set(x, 13, z1 + 1, "stone_brick_stairs[facing=north]");
            c.box(x, 0, z0 - 1, x, 12, z0 - 1, STONE);
            c.set(x, 13, z0 - 1, "stone_brick_stairs[facing=south]");
        }
        for (int x : new int[] {m - 8, m - 4, m + 4, m + 8}) {
            for (int z : new int[] {z0, z1}) {
                c.box(x, 3, z, x + (x < m ? 1 : -1), 7, z, "blue_stained_glass_pane|light_blue_stained_glass_pane|white_stained_glass_pane");
                c.box(x, 12, z, x + (x < m ? 1 : -1), 14, z, "glass_pane");
            }
        }
        for (int z : new int[] {14, 17, 20}) {
            c.box(x0, 3, z, x0, 7, z, "blue_stained_glass_pane|light_blue_stained_glass_pane|white_stained_glass_pane");
            c.box(x1, 3, z, x1, 7, z, "blue_stained_glass_pane|light_blue_stained_glass_pane|white_stained_glass_pane");
            c.box(x0, 12, z, x0, 14, z, "glass_pane");
            c.box(x1, 12, z, x1, 14, z, "glass_pane");
        }
        // Upper floor on beams
        c.box(x0 + 1, 9, z0 + 1, x1 - 1, 9, z1 - 1, "spruce_planks");
        for (int x = x0 + 3; x < x1; x += 4) {
            c.box(x, 8, z0 + 1, x, 8, z1 - 1, "stripped_dark_oak_log[axis=z]");
        }
        // Roof with its ridge from west to east
        c.gable(x0 - 1, x1 + 1, z0 - 1, z1 + 1, 17, "deepslate_tile_stairs", "deepslate_tile_slab", STONE);
        // Round windows in the gables
        for (int x : new int[] {x0, x1}) {
            c.box(x, 19, 17, x, 21, 18, "glass_pane");
        }
        // Small towers at the corners
        for (int x : new int[] {x0, x1}) {
            for (int z : new int[] {z0, z1}) {
                for (int y = 0; y <= 22; y++) {
                    c.disc(x, y, z, 1.4, STONE);
                }
                c.ring(x, 22, z, 2, "stone_brick_slab");
                int tip = c.cone(x, 23, z, 2, 2.2, "blue_concrete|blue_concrete|blue_concrete|blue_terracotta", "stone_brick_wall");
                c.set(x, tip + 1, z, "lightning_rod");
            }
        }
        // Portal
        c.box(m - 2, 0, z1 + 1, m + 2, 0, z1 + 3, "polished_andesite");
        c.box(m - 2, 1, z1, m + 2, 6, z1 + 1, "chiseled_stone_bricks");
        c.box(m - 1, 1, z1, m + 1, 4, z1 + 1, "air");
        c.set(m - 1, 4, z1 + 1, "stone_brick_stairs[facing=west,half=top]");
        c.set(m + 1, 4, z1 + 1, "stone_brick_stairs[facing=east,half=top]");
        c.box(m - 1, 3, z1, m + 1, 4, z1, "dark_oak_planks");
        c.door(m, 1, z1, "dark_oak", "north", "right");
        c.door(m - 1, 1, z1, "dark_oak", "north", "left");
        c.box(m + 1, 1, z1, m + 1, 2, z1, "dark_oak_planks");
        c.set(m, 6, z1 + 2, "blue_wall_banner[facing=south]");
        c.set(m - 2, 5, z1 + 2, "wall_torch[facing=south]");
        c.set(m + 2, 5, z1 + 2, "wall_torch[facing=south]");
        // Great hall: long tables, carpet and throne
        c.box(m - 1, 1, z0 + 3, m, 1, z1 - 1, "blue_carpet");
        for (int side : new int[] {-1, 1}) {
            for (int x = m + 4 * side; Math.abs(x - m) <= 9; x += side) {
                c.set(x, 1, 18, "spruce_slab[type=top]");
                c.set(x, 1, 17, "spruce_stairs[facing=north]");
                c.set(x, 1, 19, "spruce_stairs[facing=south]");
            }
            c.set(m + 6 * side, 2, 18, "candle[candles=3,lit=true]");
        }
        c.box(m - 3, 1, z0 + 1, m + 2, 1, z0 + 2, "polished_andesite");
        c.box(m - 1, 2, z0 + 1, m, 2, z0 + 1, "quartz_stairs[facing=north]");
        c.set(m - 2, 2, z0 + 1, "gold_block");
        c.set(m + 1, 2, z0 + 1, "gold_block");
        c.set(m - 2, 3, z0 + 1, "lantern");
        c.set(m + 1, 3, z0 + 1, "lantern");
        c.set(m - 1, 5, z0 + 1, "blue_wall_banner[facing=south]");
        c.set(m, 5, z0 + 1, "blue_wall_banner[facing=south]");
        for (int x : new int[] {m - 7, m, m + 7}) {
            c.set(x, 7, 18, "iron_chain");
            c.set(x, 6, 18, "lantern[hanging=true]");
            c.set(x, 16, 18, "lantern[hanging=true]");
            c.box(x, 17, z0 + 1, x, 17, z1 - 1, "stripped_dark_oak_log[axis=z]");
        }
        // Stairs to the upper floor along the west wall
        for (int i = 0; i < 9; i++) {
            int z = z1 - 3 - i;
            c.set(x0 + 1, 1 + i, z, "stone_brick_stairs[facing=north]");
            c.set(x0 + 2, 1 + i, z, "stone_brick_stairs[facing=north]");
            if (i > 0) {
                c.box(x0 + 1, i, z, x0 + 2, i, z, "stone_brick_stairs[facing=south,half=top]");
            }
            if (i < 8) {
                c.box(x0 + 1, Math.max(9, i + 2), z, x0 + 2, 9, z, i >= 5 ? "air" : "spruce_planks");
            }
        }
        c.box(x0 + 1, 8, z1 - 11, x0 + 2, 8, z1 - 8, "air");
        c.box(x0 + 1, 8, z1 - 10, x0 + 2, 8, z1 - 10, "stone_brick_stairs[facing=north]");
        c.box(x0 + 1, 9, z1 - 10, x0 + 2, 9, z1 - 8, "air");
        c.box(x0 + 3, 10, z1 - 11, x0 + 3, 10, z1 - 7, "dark_oak_fence");
        // Upper floor: bedroom and library
        c.bed(m + 7, 10, 13, "blue", "north");
        c.bed(m + 8, 10, 13, "blue", "north");
        c.set(m + 6, 10, 12, "chest[facing=south]");
        c.box(m + 3, 10, z0 + 1, m + 3, 12, z0 + 5, "bookshelf");
        c.box(m - 6, 10, z0 + 1, m - 1, 12, z0 + 1, "bookshelf");
        c.set(m - 3, 10, z0 + 3, "enchanting_table");
        c.box(m + 5, 10, 16, m + 9, 10, 20, "light_blue_carpet");
        c.set(m + 9, 10, 23, "cartography_table");
        c.set(m + 8, 10, 23, "lectern[facing=north]");
        c.set(m - 4, 10, 22, "anvil");
        c.set(m - 5, 10, 22, "smithing_table");
        c.set(m - 6, 10, 22, "blast_furnace[facing=north]");
    }

    private static void courtyard(Canvas c, int m) {
        // The way from the gate to the keep, around a fountain
        c.box(m - 2, 0, 28, m + 2, 0, 46, "cobblestone|stone_bricks|andesite|gravel");
        c.disc(m, 0, 35, 6, "cobblestone|stone_bricks|andesite");
        c.disc(m, 0, 35, 3, "stone_bricks");
        c.ring(m, 1, 35, 3, "stone_brick_slab");
        c.disc(m, 0, 35, 2, "water");
        c.box(m, 0, 35, m, 2, 35, "stone_brick_wall");
        c.set(m, 3, 35, "chiseled_stone_bricks");
        c.set(m, 4, 35, "lantern");
        // Smithy in the west, stable in the east
        c.box(9, 0, 30, 15, 0, 38, "cobblestone");
        c.corners(9, 1, 30, 15, 3, 38, "spruce_log");
        c.box(9, 1, 30, 9, 3, 38, "spruce_planks");
        c.corners(9, 1, 30, 15, 3, 38, "spruce_log");
        for (int z = 29; z <= 39; z++) {
            for (int x = 8; x <= 16; x++) {
                c.set(x, 4 + (16 - x) / 4, z, "spruce_slab[type=" + ((16 - x) % 4 >= 2 ? "top" : "bottom") + "]");
            }
        }
        c.set(10, 1, 32, "blast_furnace[facing=east]");
        c.set(10, 1, 33, "lava_cauldron");
        c.set(10, 1, 34, "blast_furnace[facing=east]");
        c.set(13, 1, 34, "anvil[facing=north]");
        c.set(13, 1, 36, "grindstone[face=floor,facing=west]");
        c.set(10, 1, 37, "barrel");
        c.set(10, 1, 31, "smithing_table");
        c.set(12, 3, 34, "lantern[hanging=true]");
        c.set(12, 4, 34, "spruce_planks");
        int e = SIDE - 1;
        c.box(e - 15, 0, 30, e - 9, 0, 38, "coarse_dirt");
        c.box(e - 9, 1, 30, e - 9, 3, 38, "spruce_planks");
        for (int z = 30; z <= 38; z += 4) {
            c.box(e - 15, 1, z, e - 15, 3, z, "spruce_log");
            c.box(e - 14, 1, z, e - 10, 1, z, "spruce_fence");
            c.box(e - 14, 2, z, e - 10, 2, z, "spruce_slab");
        }
        for (int z : new int[] {31, 32, 33, 35, 36, 37}) {
            c.set(e - 15, 1, z, z == 32 || z == 36 ? "spruce_fence_gate[facing=west]" : "spruce_fence");
        }
        for (int z = 29; z <= 39; z++) {
            for (int x = 8; x <= 16; x++) {
                c.set(e - x, 4 + (16 - x) / 4, z, "spruce_slab[type=" + ((16 - x) % 4 >= 2 ? "top" : "bottom") + "]");
            }
        }
        c.set(e - 10, 1, 31, "hay_block");
        c.set(e - 10, 1, 35, "hay_block");
        c.set(e - 10, 1, 33, "water_cauldron[level=3]");
        c.set(e - 10, 1, 37, "water_cauldron[level=3]");
        // Trees and lights
        for (int[] at : new int[][] {{18, 30}, {SIDE - 19, 30}, {18, 40}, {SIDE - 19, 40}}) {
            c.box(at[0], 1, at[1], at[0], 4, at[1], "oak_log");
            c.box(at[0] - 2, 4, at[1] - 1, at[0] + 2, 5, at[1] + 1, "oak_leaves");
            c.box(at[0] - 1, 4, at[1] - 2, at[0] + 1, 5, at[1] + 2, "oak_leaves");
            c.box(at[0] - 1, 6, at[1], at[0] + 1, 6, at[1], "oak_leaves");
            c.box(at[0], 6, at[1] - 1, at[0], 7, at[1] + 1, "oak_leaves");
            c.box(at[0], 4, at[1], at[0], 5, at[1], "oak_log");
        }
        for (int z : new int[] {29, 41, 44}) {
            for (int side : new int[] {-3, 3}) {
                c.box(m + side, 1, z, m + side, 2, z, "stone_brick_wall");
                c.set(m + side, 3, z, "lantern");
            }
        }
    }
}
