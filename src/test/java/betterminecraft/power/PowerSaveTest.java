package betterminecraft.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Machines must come back exactly as they were saved. */
class PowerSaveTest {
    private static final String OWNER = "6b2f0a52-2a43-4f0e-9d0b-6f3f3c0a1b11";

    @Test
    void savedMachinesComeBackUnchanged(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("electricity.tsv");
        String world = "device\tminecraft:overworld\t";
        List<String> lines = Arrays.asList(
            "# Better Minecraft Mod electricity",
            "blueprint\t" + OWNER + "\tgenerator",
            world + "wireless_link\t-10\t64\t2000000\t" + OWNER + "\t9999\t0\t-12,64,2000001\t\t\ton\t\t0",
            world + "auto_miner\t1\t-5\t3\t" + OWNER + "\t0\t0\tdiamond\t\tcoal=3 diamond=70\toff\tČudo of a miner\t0",
            world + "electric_furnace\t2\t5\t3\t" + OWNER + "\t0\t0\t\tiron_ore=5\t\ton\t\t3700",
            "device\tminecraft:the_nether\tgenerator\t2\t5\t3\t" + OWNER + "\t0\t450\t\t\t\ton\tHot one\t0");
        Files.write(file, lines, StandardCharsets.UTF_8);

        PowerGrid grid = new PowerGrid(file);
        UUID owner = UUID.fromString(OWNER);
        assertTrue(grid.hasBlueprint(owner, Machine.GENERATOR));
        grid.addBlueprint(owner, Machine.GENERATOR); // something has to change before it saves
        grid.save();
        assertEquals(new TreeSet<>(lines), new TreeSet<>(Files.readAllLines(file, StandardCharsets.UTF_8)));
    }

    @Test
    void machinesSavedBeforeFurnacesGaveExperienceStillLoad(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("electricity.tsv");
        String line = "device\tminecraft:overworld\telectric_furnace\t2\t5\t3\t" + OWNER + "\t0\t0\t\tiron_ore=5\t\ton\tKitchen";
        Files.write(file, Arrays.asList(line), StandardCharsets.UTF_8);
        PowerGrid grid = new PowerGrid(file);
        grid.addBlueprint(UUID.fromString(OWNER), Machine.GENERATOR);
        grid.save();
        assertTrue(Files.readAllLines(file, StandardCharsets.UTF_8).contains(line + "\t0"));
    }

    @Test
    void smeltingGivesTheExperienceOfTheGame() {
        assertEquals(700, Smelting.experience("raw_iron"));
        assertEquals(1000, Smelting.experience("raw_gold"));
        assertEquals(350, Smelting.experience("beef"));
        assertEquals(100, Smelting.experience("cobblestone"));
    }
}
