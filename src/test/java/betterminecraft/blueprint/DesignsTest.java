package betterminecraft.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The buildings that come with the mod, and what happens to a building on its way into a file and back. */
class DesignsTest {
    @BeforeAll
    static void start() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everythingInTheDesignsCanBeBuilt() throws Exception {
        for (Designs design : Designs.values()) {
            Blueprint plan = design.build();
            System.out.println("DESIGN " + design.id + " " + plan.width + "x" + plan.height + "x" + plan.length + " " + plan.count());
            for (int i = 0; i < plan.size(); i++) {
                BlockState state = plan.get(i);
                assertTrue(state == null || Materials.clean(state) != null, design + " has " + state);
            }
            for (int turns : new int[] {0, 2}) {
                String picture = Picture.draw(plan.turned(turns, false));
                assertFalse(picture.isEmpty(), design.id);
                Path file = Path.of("build", "designs", design.id + turns + ".png");
                Files.createDirectories(file.getParent());
                Files.write(file, Base64.getDecoder().decode(picture));
            }
        }
    }

    private static void assertSame(Blueprint expected, Blueprint actual) {
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i), actual.get(i));
        }
    }

    @Test
    void fourTurnsOrTwoMirrorsChangeNothing() {
        Blueprint plan = Designs.COTTAGE.build();
        assertSame(plan, plan.turned(1, false).turned(1, false).turned(2, false));
        assertSame(plan, plan.turned(3, false).turned(1, false));
        assertSame(plan, plan.turned(0, true).turned(0, true));
    }

    @Test
    void filesKeepTheBuilding() throws Exception {
        Path file = Files.createTempFile("blueprint", ".nbt");
        BlueprintFiles.write(Designs.TOWER.build(), file);
        assertSame(Designs.TOWER.build(), BlueprintFiles.read(file));
        Files.delete(file);
    }

    /** A Sponge schematic as older versions of the game wrote it, with a block that has another name now. */
    @Test
    void oldFilesAreUnderstood() throws Exception {
        CompoundTag palette = new CompoundTag();
        palette.putInt("minecraft:grass", 0); // short_grass since 1.20.3
        palette.putInt("minecraft:oak_stairs[facing=east,half=top]", 1);
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", 2586); // 1.16.5
        tag.putShort("Width", (short) 2);
        tag.putShort("Height", (short) 1);
        tag.putShort("Length", (short) 1);
        tag.put("Palette", palette);
        tag.putByteArray("BlockData", new byte[] {0, 1});
        Path file = Files.createTempFile("blueprint", ".schem");
        NbtIo.writeCompressed(tag, file);
        Blueprint read = BlueprintFiles.read(file);
        Files.delete(file);
        assertEquals(Blocks.SHORT_GRASS, read.get(0, 0, 0).getBlock());
        assertEquals(BlueprintFiles.block("oak_stairs[facing=east,half=top]"), read.get(1, 0, 0));
    }

    /** Litematica counts from the other end if a size is negative, and packs the numbers tightly. */
    @Test
    void litematicaFilesAreUnderstood() throws Exception {
        ListTag palette = new ListTag();
        for (String name : new String[] {"minecraft:air", "minecraft:stone", "minecraft:oak_planks"}) {
            CompoundTag block = new CompoundTag();
            block.putString("Name", name);
            palette.add(block);
        }
        CompoundTag region = new CompoundTag();
        region.put("Position", vector(0, 0, 0));
        region.put("Size", vector(-40, 1, 1));
        region.put("BlockStatePalette", palette);
        // 40 times two bits: stone everywhere, planks at the end
        region.putLongArray("BlockStates", new long[] {0x5555555555555555L, 0x9555L});
        CompoundTag regions = new CompoundTag();
        regions.put("wall", region);
        CompoundTag tag = new CompoundTag();
        tag.putInt("MinecraftDataVersion", 3465); // 1.20.1
        tag.put("Regions", regions);
        Path file = Files.createTempFile("blueprint", ".litematic");
        NbtIo.writeCompressed(tag, file);
        Blueprint read = BlueprintFiles.read(file);
        Files.delete(file);
        assertEquals(40, read.width);
        assertEquals(Blocks.STONE, read.get(38, 0, 0).getBlock());
        assertEquals(Blocks.OAK_PLANKS, read.get(39, 0, 0).getBlock());
    }

    private static CompoundTag vector(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }
}
