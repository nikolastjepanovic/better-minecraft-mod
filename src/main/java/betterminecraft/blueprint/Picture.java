package betterminecraft.blueprint;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** Draws a building at an angle, on the blue paper of a blueprint. */
public final class Picture {
    public static final int WIDTH = 324;
    public static final int HEIGHT = 144;
    private static final int COLORS = 64;
    private static final int SHADES = 3;
    private static final int PAPER = COLORS * SHADES;
    private static final int GRID = PAPER + 1;
    private static final int EDGE = PAPER + 2;
    private static final int GLASS = PAPER + 3;
    private static final double[] BRIGHTNESS = {1, 0.78, 0.58};
    /** Items cannot carry longer texts. */
    private static final int LONGEST = 60_000;

    private Picture() {
    }

    /** A PNG as text, or an empty text if the building is too complicated for that. */
    public static String draw(Blueprint building) {
        String text = Base64.getEncoder().encodeToString(png(pixels(building)));
        return text.length() > LONGEST ? "" : text;
    }

    private static byte[] pixels(Blueprint building) {
        byte[] pixels = new byte[WIDTH * HEIGHT];
        int[] before = new int[WIDTH];
        // One looks from the southeast, 30 degrees down
        double tilt = 0.5;
        double rise = Math.sqrt(1 - tilt * tilt);
        double half = Math.sqrt(0.5);
        double across = (building.width + building.length) * half;
        double up = (building.width + building.length) * half * tilt + building.height * rise;
        double scale = Math.min((WIDTH - 16) / across, (HEIGHT - 12) / up);
        double[] ray = {-half * rise, -tilt, -half * rise};
        for (int py = 0; py < HEIGHT; py++) {
            int left = 0;
            for (int px = 0; px < WIDTH; px++) {
                double right = (px + 0.5 - WIDTH / 2.0) / scale;
                double high = (HEIGHT / 2.0 - py - 0.5) / scale;
                // A point on the plane through the middle of the building
                double x = building.width / 2.0 + right * half - high * half * tilt;
                double y = building.height / 2.0 + high * rise;
                double z = building.length / 2.0 - right * half - high * half * tilt;
                int hit = trace(building, x, y, z, ray);
                int surface = hit < 0 ? 0 : hit + 1;
                int color;
                if (hit < 0) {
                    color = px % 18 == 0 || py % 18 == 0 ? GRID : PAPER;
                    if (left > 0 || py > 0 && before[px] > 0) {
                        color = EDGE;
                    }
                } else {
                    int face = hit % SHADES;
                    BlockState state = building.get(hit / SHADES);
                    MapColor map = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    color = map == MapColor.NONE ? GLASS : map.id * SHADES + face;
                    if (left == 0 || py > 0 && before[px] == 0) {
                        color = EDGE;
                    }
                }
                pixels[py * WIDTH + px] = (byte) color;
                left = surface;
                before[px] = surface;
            }
        }
        return pixels;
    }

    /** The first block on the way, times three, plus the side one sees: top, south or east. -1 for none. */
    private static int trace(Blueprint building, double x, double y, double z, double[] ray) {
        double far = building.width + building.height + building.length;
        double[] at = {x - ray[0] * far, y - ray[1] * far, z - ray[2] * far};
        int[] size = {building.width, building.height, building.length};
        // All parts of the ray are negative, so the box is entered through its upper sides
        double enter = 0;
        double leave = 3 * far;
        int side = 0;
        for (int i = 0; i < 3; i++) {
            double in = (size[i] - at[i]) / ray[i];
            if (in > enter) {
                enter = in;
                side = i;
            }
            leave = Math.min(leave, -at[i] / ray[i]);
        }
        if (enter >= leave) {
            return -1;
        }
        int[] cell = new int[3];
        double[] next = new double[3];
        for (int i = 0; i < 3; i++) {
            double now = at[i] + ray[i] * enter;
            cell[i] = i == side ? size[i] - 1 : Math.clamp((int) Math.floor(now), 0, size[i] - 1);
            next[i] = (cell[i] - at[i]) / ray[i];
        }
        while (true) {
            int index = building.index(cell[0], cell[1], cell[2]);
            BlockState state = building.get(index);
            if (state != null && !state.isAir()) {
                return index * SHADES + (side == 1 ? 0 : side == 2 ? 1 : 2);
            }
            side = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
            if (--cell[side] < 0) {
                return -1;
            }
            next[side] -= 1 / ray[side];
        }
    }

    private static byte[] palette() {
        byte[] colors = new byte[(GLASS + 1) * 3];
        for (int i = 0; i < COLORS; i++) {
            int color = MapColor.byId(i).col;
            for (int shade = 0; shade < SHADES; shade++) {
                put(colors, i * SHADES + shade, (int) ((color >> 16 & 255) * BRIGHTNESS[shade]), (int) ((color >> 8 & 255) * BRIGHTNESS[shade]),
                    (int) ((color & 255) * BRIGHTNESS[shade]));
            }
        }
        put(colors, PAPER, 22, 52, 98);
        put(colors, GRID, 34, 70, 122);
        put(colors, EDGE, 226, 238, 252);
        put(colors, GLASS, 168, 212, 236);
        return colors;
    }

    private static void put(byte[] colors, int index, int red, int green, int blue) {
        colors[index * 3] = (byte) red;
        colors[index * 3 + 1] = (byte) green;
        colors[index * 3 + 2] = (byte) blue;
    }

    /** Written by hand, because the Java that comes with the game need not have a library for pictures. */
    private static byte[] png(byte[] pixels) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        chunk(out, "IHDR", ByteBuffer.allocate(13).putInt(WIDTH).putInt(HEIGHT).put(new byte[] {8, 3, 0, 0, 0}).array());
        chunk(out, "PLTE", palette());
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        byte[] rows = new byte[(WIDTH + 1) * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            System.arraycopy(pixels, y * WIDTH, rows, y * (WIDTH + 1) + 1, WIDTH);
        }
        deflater.setInput(rows);
        deflater.finish();
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            packed.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        chunk(out, "IDAT", packed.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 sum = new CRC32();
        sum.update(name);
        sum.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(name);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) sum.getValue()).array());
    }
}
