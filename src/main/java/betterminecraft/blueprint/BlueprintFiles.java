package betterminecraft.blueprint;

import com.mojang.serialization.Dynamic;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Reads the usual files with buildings: structures of the game (.nbt), Sponge schematics (.schem) and Litematica (.litematic).
 * Blocks from older versions of the game get their present names.
 */
public final class BlueprintFiles {
    public static final List<String> ENDINGS = List.of(".nbt", ".schem", ".litematic");
    /** Unpacked size, so that a broken file cannot fill the memory. */
    private static final long MOST_BYTES = 512L << 20;
    /** Different blocks in a file. Real buildings have a few hundred, and old ones take a moment each to get their present names. */
    private static final int MOST_KINDS = 16_000;
    private static final int OLDEST = 1519; // 1.13, the first version with today's block names

    /** The chair of another mod ends like this too, but where one was, nothing has to be cleared. */
    private static final List<String> AIR = List.of("air", "cave_air", "void_air");

    private BlueprintFiles() {
    }

    public static Blueprint read(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        CompoundTag tag;
        try {
            tag = NbtIo.readCompressed(file, NbtAccounter.create(MOST_BYTES));
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("This file is broken or too large", e);
        }
        try {
            return name.endsWith(".litematic") ? litematic(tag) : name.endsWith(".schem") ? sponge(tag) : structure(tag);
        } catch (RuntimeException e) {
            throw new IOException(e instanceof IllegalArgumentException && e.getMessage() != null ? e.getMessage() : "This file is broken", e);
        }
    }

    // --- structures of the game

    private static Blueprint structure(CompoundTag tag) {
        ListTag size = tag.getListOrEmpty("size");
        Blueprint blueprint = new Blueprint(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0));
        ListTag palette = tag.getListOrEmpty("palette");
        if (palette.isEmpty() && tag.getListOrEmpty("palettes").size() > 0) {
            palette = tag.getListOrEmpty("palettes").getListOrEmpty(0);
        }
        List<BlockState> states = palette(palette, tag.getIntOr("DataVersion", OLDEST));
        ListTag blocks = tag.getListOrEmpty("blocks");
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            ListTag pos = block.getListOrEmpty("pos");
            blueprint.set(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0), states.get(block.getIntOr("state", 0)));
        }
        return blueprint;
    }

    public static void write(Blueprint blueprint, Path file) throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", version());
        tag.put("size", numbers(blueprint.width, blueprint.height, blueprint.length));
        Map<BlockState, Integer> numbers = new HashMap<>();
        ListTag palette = new ListTag();
        ListTag blocks = new ListTag();
        for (int y = 0; y < blueprint.height; y++) {
            for (int z = 0; z < blueprint.length; z++) {
                for (int x = 0; x < blueprint.width; x++) {
                    BlockState state = blueprint.get(x, y, z);
                    if (state == null) {
                        continue;
                    }
                    if (!numbers.containsKey(state)) {
                        numbers.put(state, numbers.size());
                        palette.add(NbtUtils.writeBlockState(state));
                    }
                    CompoundTag block = new CompoundTag();
                    block.put("pos", numbers(x, y, z));
                    block.putInt("state", numbers.get(state));
                    blocks.add(block);
                }
            }
        }
        tag.put("palette", palette);
        tag.put("blocks", blocks);
        tag.put("entities", new ListTag());
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(tag, file);
    }

    private static ListTag numbers(int... numbers) {
        ListTag list = new ListTag();
        for (int number : numbers) {
            list.add(net.minecraft.nbt.IntTag.valueOf(number));
        }
        return list;
    }

    // --- Sponge

    private static Blueprint sponge(CompoundTag root) {
        CompoundTag tag = root.getCompound("Schematic").orElse(root);
        int width = tag.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = tag.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = tag.getShortOr("Length", (short) 0) & 0xFFFF;
        Blueprint blueprint = new Blueprint(width, height, length);
        CompoundTag blocks = tag.getCompound("Blocks").orElse(tag); // since version 3
        CompoundTag palette = blocks.getCompoundOrEmpty("Palette");
        byte[] data = blocks.getByteArray("Data").or(() -> blocks.getByteArray("BlockData")).orElse(new byte[0]);
        checkKinds(palette.keySet().size());
        BlockState[] states = new BlockState[palette.keySet().size() + 1];
        for (String text : palette.keySet()) {
            int number = palette.getIntOr(text, 0);
            checkKinds(number);
            if (number >= states.length) {
                states = java.util.Arrays.copyOf(states, number + 1);
            }
            states[number] = state(parse(text), tag.getIntOr("DataVersion", OLDEST));
        }
        int at = 0;
        for (int i = 0; i < blueprint.size() && at < data.length; i++) {
            int number = 0;
            int shift = 0;
            byte part;
            do {
                part = data[at++];
                number |= (part & 0x7F) << shift;
                shift += 7;
            } while ((part & 0x80) != 0);
            blueprint.set(i % width, i / (width * length), i / width % length, states[number]);
        }
        return blueprint;
    }

    /** Turns minecraft:oak_stairs[facing=east,half=top] into what the game saves. */
    private static CompoundTag parse(String text) {
        CompoundTag tag = new CompoundTag();
        int start = text.indexOf('[');
        tag.putString("Name", start < 0 ? text : text.substring(0, start)); // up to 26.3
        tag.putString("id", start < 0 ? text : text.substring(0, start));
        if (start >= 0) {
            CompoundTag properties = new CompoundTag();
            for (String part : text.substring(start + 1, text.lastIndexOf(']')).split(",")) {
                if (part.contains("=")) {
                    properties.putString(part.substring(0, part.indexOf('=')).trim(), part.substring(part.indexOf('=') + 1).trim());
                }
            }
            tag.put("Properties", properties);
            tag.put("properties", properties);
        }
        return tag;
    }

    // --- Litematica

    private static Blueprint litematic(CompoundTag tag) {
        int version = tag.getIntOr("MinecraftDataVersion", OLDEST);
        CompoundTag regions = tag.getCompoundOrEmpty("Regions");
        long[] low = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        long[] high = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        List<long[]> starts = new ArrayList<>();
        int kinds = 0;
        for (String name : regions.keySet()) {
            long[] pos = vector(regions.getCompoundOrEmpty(name).getCompoundOrEmpty("Position"));
            long[] size = vector(regions.getCompoundOrEmpty(name).getCompoundOrEmpty("Size"));
            kinds += regions.getCompoundOrEmpty(name).getListOrEmpty("BlockStatePalette").size();
            checkKinds(kinds);
            long[] start = new long[3];
            for (int i = 0; i < 3; i++) {
                start[i] = size[i] < 0 ? pos[i] + size[i] + 1 : pos[i];
                low[i] = Math.min(low[i], start[i]);
                high[i] = Math.max(high[i], start[i] + Math.abs(size[i]));
            }
            starts.add(start);
        }
        if (starts.isEmpty()) {
            throw new IllegalArgumentException("There is no building in this file");
        }
        if (!Blueprint.fits(high[0] - low[0], high[1] - low[1], high[2] - low[2])) {
            throw new IllegalArgumentException("This building is too large");
        }
        Blueprint blueprint = new Blueprint((int) (high[0] - low[0]), (int) (high[1] - low[1]), (int) (high[2] - low[2]));
        int number = 0;
        long cells = 0;
        for (String name : regions.keySet()) {
            CompoundTag region = regions.getCompoundOrEmpty(name);
            long[] start = starts.get(number++);
            long[] size = vector(region.getCompoundOrEmpty("Size"));
            cells += Math.abs(size[0] * size[1] * size[2]);
            if (cells > Blueprint.MOST) { // many regions can lie in the same place
                throw new IllegalArgumentException("This building is too large");
            }
            List<BlockState> states = palette(region.getListOrEmpty("BlockStatePalette"), version);
            long[] data = region.getLongArray("BlockStates").orElse(new long[0]);
            int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(states.size() - 1));
            int width = (int) Math.abs(size[0]);
            int layer = width * (int) Math.abs(size[2]);
            for (int i = 0; i < layer * (int) Math.abs(size[1]); i++) {
                long bit = (long) i * bits;
                int word = (int) (bit >> 6);
                int offset = (int) (bit & 63);
                long value = data[word] >>> offset;
                if (offset + bits > 64) {
                    value |= data[word + 1] << 64 - offset;
                }
                BlockState state = states.get((int) (value & (1L << bits) - 1));
                if (state != null && (starts.size() == 1 || !state.isAir())) {
                    blueprint.set((int) (start[0] - low[0]) + i % layer % width, (int) (start[1] - low[1]) + i / layer, (int) (start[2] - low[2]) + i % layer / width, state);
                }
            }
        }
        return blueprint;
    }

    /** Long, so that nothing one does with the numbers of a file can overflow. */
    private static long[] vector(CompoundTag tag) {
        return new long[] {tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0)};
    }

    // --- blocks

    private static void checkKinds(int kinds) {
        if (kinds > MOST_KINDS) {
            throw new IllegalArgumentException("Too many different blocks");
        }
    }

    private static List<BlockState> palette(ListTag list, int version) {
        checkKinds(list.size());
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            states.add(state(list.getCompoundOrEmpty(i), version));
        }
        return states;
    }

    /** A block of our own designs, such as oak_stairs[facing=east]. */
    static BlockState block(String text) {
        BlockState state = state(parse("minecraft:" + text), version());
        if (state == null) {
            throw new IllegalArgumentException("There is no " + text);
        }
        return state;
    }

    private static int version() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    /** Null for blocks that mean "nothing here", and for those that are not in this game. */
    private static BlockState state(CompoundTag tag, int version) {
        CompoundTag now = tag;
        if (version < version()) {
            now = (CompoundTag) DataFixers.getDataFixer().update(References.BLOCK_STATE, new Dynamic<Tag>(NbtOps.INSTANCE, tag), version, version()).getValue();
        }
        if (!now.contains("id") && now.contains("Name")) {
            now.put("id", now.get("Name"));
            if (now.contains("Properties")) {
                now.put("properties", now.get("Properties"));
            }
        }
        BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, now);
        boolean unknown = state.isAir() && !AIR.contains(now.getStringOr("id", "").replace("minecraft:", ""));
        return unknown || state.is(Blocks.STRUCTURE_VOID) || state.is(Blocks.JIGSAW) || state.is(Blocks.STRUCTURE_BLOCK) ? null : state;
    }
}
