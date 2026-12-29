package betterminecraft.blueprint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** A building as a box of blocks. Where it says nothing, the world stays as it is. */
public final class Blueprint {
    /** Blocks in the whole box. */
    public static final int MOST = 24_000_000;

    public final int width;
    public final int height;
    public final int length;
    private final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Integer> numbers = new HashMap<>();
    /** Numbers in the palette, plus one. 0 for nothing. */
    private final short[] cells;

    public Blueprint(int width, int height, int length) {
        if (!fits(width, height, length)) {
            throw new IllegalArgumentException("A building of " + width + " x " + height + " x " + length + " blocks is too large");
        }
        this.width = width;
        this.height = height;
        this.length = length;
        cells = new short[width * height * length];
    }

    /** Sizes from a file can be so large that their product is a small number again. */
    static boolean fits(long width, long height, long length) {
        return width > 0 && height > 0 && length > 0 && width <= MOST && height <= MOST && length <= MOST
            && width * height <= MOST && width * height * length <= MOST;
    }

    public boolean contains(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < width && y < height && z < length;
    }

    public int size() {
        return cells.length;
    }

    /** Cells are counted layer by layer from the bottom. */
    public int index(int x, int y, int z) {
        return (y * length + z) * width + x;
    }

    /** Null where it says nothing. */
    public BlockState get(int index) {
        int number = cells[index] & 0xFFFF;
        return number == 0 ? null : palette.get(number - 1);
    }

    public BlockState get(int x, int y, int z) {
        return contains(x, y, z) ? get(index(x, y, z)) : null;
    }

    public void set(int x, int y, int z, BlockState state) {
        if (!contains(x, y, z)) {
            throw new IndexOutOfBoundsException("There is a block outside the building");
        }
        if (state == null) {
            cells[index(x, y, z)] = 0;
            return;
        }
        int number = numbers.computeIfAbsent(state, s -> {
            palette.add(s);
            return palette.size();
        });
        if (number > 0xFFFF) {
            throw new IllegalArgumentException("Too many different blocks");
        }
        cells[index(x, y, z)] = (short) number;
    }

    /** Blocks that are not air. */
    public int count() {
        boolean[] solid = new boolean[palette.size() + 1];
        for (int i = 0; i < palette.size(); i++) {
            solid[i + 1] = !palette.get(i).isAir();
        }
        int count = 0;
        for (short cell : cells) {
            count += solid[cell & 0xFFFF] ? 1 : 0;
        }
        return count;
    }

    /** The same building, mirrored first and then turned clockwise. */
    public Blueprint turned(int quarters, boolean mirrored) {
        Rotation rotation = Rotation.values()[quarters & 3];
        boolean across = (quarters & 1) == 1;
        Blueprint turned = new Blueprint(across ? length : width, height, across ? width : length);
        List<BlockState> states = new ArrayList<>();
        for (BlockState state : palette) {
            states.add((mirrored ? state.mirror(Mirror.FRONT_BACK) : state).rotate(rotation));
        }
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    int number = cells[index(x, y, z)] & 0xFFFF;
                    if (number == 0) {
                        continue;
                    }
                    int fromLeft = mirrored ? width - 1 - x : x;
                    switch (quarters & 3) {
                        case 0 -> turned.set(fromLeft, y, z, states.get(number - 1));
                        case 1 -> turned.set(length - 1 - z, y, fromLeft, states.get(number - 1));
                        case 2 -> turned.set(width - 1 - fromLeft, y, length - 1 - z, states.get(number - 1));
                        default -> turned.set(z, y, width - 1 - fromLeft, states.get(number - 1));
                    }
                }
            }
        }
        return turned;
    }
}
