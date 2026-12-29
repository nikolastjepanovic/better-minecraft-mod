package betterminecraft.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Random;
import java.util.zip.GZIPOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Files with buildings come from anywhere, so they may be broken, far too large, or say something that is not true. */
class BlueprintFilesTest {
    /** A bad file has to be refused before the game seems to hang. */
    private static final Duration SOON = Duration.ofSeconds(20);

    @TempDir
    Path folder;

    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static int now() {
        return SharedConstants.getCurrentVersion().dataVersion().version();
    }

    // --- making files

    private Path file(String name, CompoundTag tag) throws IOException {
        Path file = folder.resolve(name);
        NbtIo.writeCompressed(tag, file);
        return file;
    }

    private static ListTag ints(int... numbers) {
        ListTag list = new ListTag();
        for (int number : numbers) {
            list.add(IntTag.valueOf(number));
        }
        return list;
    }

    private static CompoundTag block(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", id);
        tag.putString("id", id);
        return tag;
    }

    private static CompoundTag at(int state, int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.put("pos", ints(x, y, z));
        tag.putInt("state", state);
        return tag;
    }

    private static CompoundTag structure(int x, int y, int z, String... palette) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", now());
        tag.put("size", ints(x, y, z));
        ListTag blocks = new ListTag();
        for (String id : palette) {
            blocks.add(block(id));
        }
        tag.put("palette", blocks);
        tag.put("blocks", new ListTag());
        return tag;
    }

    private static CompoundTag vector(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static CompoundTag region(CompoundTag position, CompoundTag size, long[] data, String... palette) {
        CompoundTag region = new CompoundTag();
        region.put("Position", position);
        region.put("Size", size);
        ListTag blocks = new ListTag();
        for (String id : palette) {
            blocks.add(block(id));
        }
        region.put("BlockStatePalette", blocks);
        region.putLongArray("BlockStates", data);
        return region;
    }

    private static CompoundTag litematic(CompoundTag... all) {
        CompoundTag regions = new CompoundTag();
        for (int i = 0; i < all.length; i++) {
            regions.put("region" + i, all[i]);
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("MinecraftDataVersion", now());
        tag.put("Regions", regions);
        return tag;
    }

    private static CompoundTag sponge(int width, int height, int length, byte[] data) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", now());
        tag.putShort("Width", (short) width);
        tag.putShort("Height", (short) height);
        tag.putShort("Length", (short) length);
        tag.put("Palette", new CompoundTag());
        tag.putByteArray("BlockData", data);
        return tag;
    }

    /** Nothing but an IOException is caught by the station, so anything else would stop the game. */
    private static void refused(String what, Path file) {
        long start = System.nanoTime();
        String result = assertTimeoutPreemptively(SOON, () -> {
            try {
                Blueprint read = BlueprintFiles.read(file);
                return "read as " + read.width + " x " + read.height + " x " + read.length + ", " + read.size() + " cells";
            } catch (IOException e) {
                return "";
            } catch (Throwable e) {
                return e.toString();
            }
        }, what);
        System.out.println("REFUSED " + what + " after " + (System.nanoTime() - start) / 1_000_000 + " ms");
        assertEquals("", result, what);
    }

    // --- broken

    @Test
    void brokenFilesAreRefused() throws Exception {
        byte[] whole = Files.readAllBytes(file("whole.nbt", structure(3, 3, 3, "minecraft:stone")));
        Random random = new Random(5);
        for (String ending : BlueprintFiles.ENDINGS) {
            refused("empty " + ending, Files.write(folder.resolve("empty" + ending), new byte[0]));
            byte[] noise = new byte[5000];
            random.nextBytes(noise);
            refused("noise " + ending, Files.write(folder.resolve("noise" + ending), noise));
            refused("half " + ending, Files.write(folder.resolve("half" + ending), java.util.Arrays.copyOf(whole, whole.length / 2)));
            Path packed = folder.resolve("packed" + ending);
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(packed))) {
                out.write(noise);
            }
            refused("packed noise " + ending, packed);
            refused("no building " + ending, file("nothing" + ending, new CompoundTag()));
        }
    }

    /** Single bytes of a packed file, which the game itself mostly refuses. It needs long for its report, so there are only a few. */
    @Test
    void damagedFilesNeverDoMoreThanFail() throws Exception {
        byte[] whole = Files.readAllBytes(file("good.nbt", good()[0]));
        Random random = new Random(17);
        for (int i = 0; i < 25; i++) {
            byte[] damaged = whole.clone();
            damaged[random.nextInt(damaged.length)] ^= (byte) (1 + random.nextInt(255));
            try {
                BlueprintFiles.read(Files.write(folder.resolve("damaged.nbt"), damaged)).turned(1, true);
            } catch (IOException e) {
                assertNotNull(e.getMessage());
            }
        }
    }

    private static CompoundTag[] good() {
        CompoundTag structure = structure(4, 4, 4, "minecraft:stone", "minecraft:oak_planks");
        for (int i = 0; i < 64; i++) {
            structure.getListOrEmpty("blocks").add(at(i % 2, i % 4, i / 16, i / 4 % 4));
        }
        CompoundTag sponge = sponge(4, 4, 4, new byte[64]);
        sponge.getCompoundOrEmpty("Palette").putInt("minecraft:oak_stairs[facing=east,half=top]", 0);
        return new CompoundTag[] {structure, sponge, litematic(region(vector(0, 0, 0), vector(4, 4, 4), new long[2], "minecraft:stone", "minecraft:air"))};
    }

    /** Good files in which a few values are lies: other numbers, other types, or nothing at all. */
    @Test
    void lyingFilesNeverDoMoreThanFail() throws Exception {
        Random random = new Random(5);
        int refused = 0;
        for (int i = 0; i < 1500; i++) {
            CompoundTag tag = good()[i % 3];
            for (int n = 1 + random.nextInt(3); n > 0; n--) {
                lie(tag, random);
            }
            Path file = file("lies" + BlueprintFiles.ENDINGS.get(i % 3), tag);
            try {
                Blueprint read = BlueprintFiles.read(file);
                assertEquals((long) read.width * read.height * read.length, read.size(), tag.toString());
                if (read.size() < 100_000) {
                    read.turned(1, true);
                }
            } catch (IOException e) {
                refused++;
            } catch (Throwable e) {
                throw new AssertionError(e + " because of " + tag, e);
            }
        }
        System.out.println("REFUSED " + refused + " of 1500 lying files");
    }

    private static void lie(net.minecraft.nbt.Tag tag, Random random) {
        if (tag instanceof CompoundTag compound && !compound.isEmpty()) {
            String key = compound.keySet().stream().sorted().skip(random.nextInt(compound.size())).findFirst().orElseThrow();
            net.minecraft.nbt.Tag value = compound.get(key);
            if (random.nextInt(3) > 0 && (value instanceof CompoundTag || value instanceof ListTag)) {
                lie(value, random);
            } else if (random.nextInt(4) == 0) {
                compound.remove(key);
            } else {
                compound.put(key, nonsense(random));
            }
        } else if (tag instanceof ListTag list && !list.isEmpty()) {
            int index = random.nextInt(list.size());
            if (random.nextInt(3) > 0 && (list.get(index) instanceof CompoundTag || list.get(index) instanceof ListTag)) {
                lie(list.get(index), random);
            } else {
                list.set(index, nonsense(random));
            }
        }
    }

    private static net.minecraft.nbt.Tag nonsense(Random random) {
        int[] numbers = {0, 1, -1, 2, 5, 17, 300, 70_000, 1 << 22, 1 << 30, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE + 1, Short.MIN_VALUE};
        return switch (random.nextInt(12)) {
            case 0 -> new CompoundTag();
            case 1 -> new ListTag();
            case 2 -> net.minecraft.nbt.StringTag.valueOf(new String[] {"", "]", "a[", "minecraft:chest[facing=nowhere,=]", "../../x"}[random.nextInt(5)]);
            case 3 -> new net.minecraft.nbt.LongArrayTag(new long[] {random.nextLong(), -1});
            case 4 -> new net.minecraft.nbt.ByteArrayTag(new byte[] {-1, -1, -1, -1, 7, 0, 1});
            case 5 -> vector(numbers[random.nextInt(numbers.length)], numbers[random.nextInt(numbers.length)], numbers[random.nextInt(numbers.length)]);
            case 6 -> ints(numbers[random.nextInt(numbers.length)], numbers[random.nextInt(numbers.length)], numbers[random.nextInt(numbers.length)]);
            default -> IntTag.valueOf(numbers[random.nextInt(numbers.length)]);
        };
    }

    // --- too large

    /** 2 to the power of 66 blocks are 0 blocks for a computer that does not look twice. */
    @Test
    void giantSizesAreRefused() throws Exception {
        int[][] sizes = {{1 << 22, 1 << 22, 1 << 22}, {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, {1 << 30, 1 << 30, 16}, {5000, 5000, 5000},
            {-1, -1, 1}, {0, 5, 5}, {Integer.MIN_VALUE, 1, 1}, {Integer.MIN_VALUE, 2, 1}};
        for (int[] size : sizes) {
            String what = size[0] + " x " + size[1] + " x " + size[2];
            refused("a structure of " + what, file("giant.nbt", structure(size[0], size[1], size[2], "minecraft:stone")));
            if (size[0] != -1) { // Litematica counts from the other end then
                refused("a litematic of " + what, file("giant.litematic", litematic(region(vector(0, 0, 0), vector(size[0], size[1], size[2]), new long[4], "minecraft:stone"))));
            }
        }
        refused("a schematic of 65535 cubed", file("giant.schem", sponge(-1, -1, -1, new byte[4])));
        refused("regions far apart", file("apart.litematic", litematic(region(vector(-2_000_000_000, 0, 0), vector(1, 1, 1), new long[1], "minecraft:stone"),
            region(vector(2_000_000_000, 0, 0), vector(1, 1, 1), new long[1], "minecraft:stone"))));
    }

    @Test
    void numbersOfBlocksThatFillTheMemoryAreRefused() throws Exception {
        for (int number : new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE - 8, 1 << 30, -1}) {
            CompoundTag tag = sponge(1, 1, 1, new byte[] {0});
            tag.getCompoundOrEmpty("Palette").putInt("minecraft:stone", number);
            refused("block number " + number, file("number.schem", tag));
        }
        CompoundTag tag = sponge(1, 1, 1, new byte[] {-1, -1, -1, -1, 127});
        tag.getCompoundOrEmpty("Palette").putInt("minecraft:stone", 0);
        refused("a block that is not in the list", file("missing.schem", tag));
        byte[] endless = new byte[1000];
        java.util.Arrays.fill(endless, (byte) -1);
        refused("a number without an end", file("endless.schem", sponge(1, 1, 1, endless)));
    }

    /** Zeros take no room in a packed file. */
    @Test
    void aGigabyteOfNothingIsRefused() throws Exception {
        {
            Path file = folder.resolve("gigabyte.schem");
            try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(file)), 1 << 16))) {
                out.writeByte(10);
                out.writeUTF("");
                out.writeByte(7);
                out.writeUTF("BlockData");
                out.writeInt(1 << 30);
                byte[] zeros = new byte[1 << 20];
                for (int i = 0; i < 1024; i++) {
                    out.write(zeros);
                }
                out.writeByte(0);
            }
            assertTrue(Files.size(file) < 2 << 20);
            refused("a gigabyte in " + Files.size(file) + " bytes", file);
        }
        // Says it is long, but is not
        Path file = folder.resolve("claims.schem");
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(7);
            out.writeUTF("BlockData");
            out.writeInt(Integer.MAX_VALUE);
        }
        refused("claims two gigabytes", file);
    }

    /** Every region alone is small enough, but there are many of them in the same place. */
    @Test
    void manyRegionsInOnePlaceDoNotTakeForever() throws Exception {
        int side = 280;
        long[] data = new long[side * side * side / 32 + 1];
        CompoundTag[] regions = new CompoundTag[3];
        for (int i = 0; i < regions.length; i++) {
            regions[i] = region(vector(0, 0, 0), vector(side, side, side), data, "minecraft:stone", "minecraft:dirt");
        }
        refused("3 regions of 22 million blocks", file("many.litematic", litematic(regions)));
    }

    @Test
    void endlessPalettesDoNotTakeForever() throws Exception {
        CompoundTag structure = structure(1, 1, 1);
        structure.putInt("DataVersion", 1519);
        CompoundTag sponge = sponge(1, 1, 1, new byte[1]);
        sponge.putInt("DataVersion", 1519);
        for (int i = 0; i < 200_000; i++) {
            structure.getListOrEmpty("palette").add(block("minecraft:stone"));
            sponge.getCompoundOrEmpty("Palette").putInt("a:" + i, i);
        }
        refused("200,000 kinds of blocks", file("palette.nbt", structure));
        refused("200,000 kinds of blocks", file("palette.schem", sponge));
    }

    @Test
    void theLargestBuildingIsStillFast() throws Exception {
        CompoundTag tag = sponge(400, 150, 400, new byte[24_000_000]);
        tag.getCompoundOrEmpty("Palette").putInt("minecraft:stone", 0);
        Path file = file("large.schem", tag);
        long start = System.nanoTime();
        Blueprint read = BlueprintFiles.read(file);
        long loaded = System.nanoTime();
        Blueprint turned = read.turned(1, true);
        long turning = System.nanoTime();
        assertEquals(24_000_000, turned.count());
        String picture = Picture.draw(turned);
        System.out.println("LARGEST read " + (loaded - start) / 1_000_000 + " ms, turned " + (turning - loaded) / 1_000_000 + " ms, picture "
            + (System.nanoTime() - turning) / 1_000_000 + " ms, " + picture.length() + " characters");
        assertTrue(System.nanoTime() - start < SOON.toNanos());
    }

    // --- things that are not true

    @Test
    void blocksOutsideTheBoxAreRefused() throws Exception {
        for (int[] pos : new int[][] {{3, 0, 0}, {0, 3, 0}, {0, 0, 3}, {-1, 1, 0}, {Integer.MAX_VALUE, 0, 0}}) {
            CompoundTag tag = structure(3, 3, 3, "minecraft:stone");
            tag.getListOrEmpty("blocks").add(at(0, pos[0], pos[1], pos[2]));
            refused("a block at " + pos[0] + " " + pos[1] + " " + pos[2], file("outside.nbt", tag));
        }
        CompoundTag tag = structure(3, 3, 3, "minecraft:stone");
        tag.getListOrEmpty("blocks").add(at(7, 0, 0, 0));
        refused("a block that is not in the list", file("unlisted.nbt", tag));
        refused("too little data", file("short.litematic", litematic(region(vector(0, 0, 0), vector(9, 9, 9), new long[1], "minecraft:stone"))));
    }

    /** What nobody knows leaves the world as it is. It must not count as air, because air is cleared. */
    @Test
    void unknownBlocksSayNothing() throws Exception {
        String[] names = {"othermod:machine", "othermod:oak_chair", "othermod:stair", "minecraft:nonsense", "", ":", "../../stone", "minecraft:STONE", "a b c", "\u0000",
            "minecraft:structure_void", "minecraft:jigsaw", "minecraft:structure_block"};
        CompoundTag tag = structure(names.length + 2, 1, 1, names);
        tag.getListOrEmpty("palette").add(block("minecraft:air"));
        tag.getListOrEmpty("palette").add(block("minecraft:cave_air"));
        CompoundTag sponge = sponge(names.length, 1, 1, new byte[names.length]);
        for (int i = 0; i < names.length + 2; i++) {
            tag.getListOrEmpty("blocks").add(at(i, i, 0, 0));
        }
        for (int i = 0; i < names.length; i++) {
            sponge.getCompoundOrEmpty("Palette").putInt(names[i], i);
            sponge.getByteArray("BlockData").orElseThrow()[i] = (byte) i;
        }
        Blueprint fromStructure = BlueprintFiles.read(file("unknown.nbt", tag));
        Blueprint fromSponge = BlueprintFiles.read(file("unknown.schem", sponge));
        for (int i = 0; i < names.length; i++) {
            assertNull(fromStructure.get(i), "in a structure: " + names[i]);
            assertNull(fromSponge.get(i), "in a schematic: " + names[i]);
        }
        assertTrue(fromStructure.get(names.length).isAir() && fromStructure.get(names.length + 1).isAir(), "but air is air");
    }

    /** What is in a chest of a file, or what a command block of it does, does not even get into the building. */
    @Test
    void onlyBlocksComeOutOfAFile() throws Exception {
        CompoundTag tag = structure(4, 1, 1, "minecraft:chest", "minecraft:command_block", "minecraft:spawner", "minecraft:barrel");
        for (int i = 0; i < 4; i++) {
            CompoundTag data = new CompoundTag();
            data.putString("id", i == 1 ? "minecraft:command_block" : "minecraft:chest");
            data.putString("Command", "/give @a diamond 64");
            data.putBoolean("auto", true);
            CompoundTag diamonds = block("minecraft:diamond");
            diamonds.putInt("count", 64);
            ListTag items = new ListTag();
            items.add(diamonds);
            data.put("Items", items);
            CompoundTag block = at(i, i, 0, 0);
            block.put("nbt", data);
            tag.getListOrEmpty("blocks").add(block);
        }
        Blueprint read = BlueprintFiles.read(file("treasure.nbt", tag));
        assertEquals(Blocks.CHEST.defaultBlockState(), read.get(0));
        Path again = folder.resolve("again.nbt");
        BlueprintFiles.write(read, again);
        String text = NbtIo.readCompressed(again, net.minecraft.nbt.NbtAccounter.unlimitedHeap()).toString();
        assertTrue(!text.contains("diamond") && !text.contains("give"), text);
        for (int i = 0; i < 4; i++) {
            assertNotNull(Materials.clean(read.get(i)));
        }
    }
}
