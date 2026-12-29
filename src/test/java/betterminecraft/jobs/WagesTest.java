package betterminecraft.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WagesTest {
    @TempDir
    Path dir;

    @Test
    void everyLevelPaysItsBonus() throws Exception {
        UUID player = new UUID(1, 2);
        Careers careers = new Careers(dir.resolve("careers.properties"));
        careers.join(player, Career.HUNTER);
        int before = careers.level(player, Career.HUNTER);
        careers.earn(player, Career.HUNTER, Wages.hunting("warden", true));
        int after = careers.level(player, Career.HUNTER);
        assertTrue(after > before + 1, "a warden is worth several levels");
        long bonus = 0;
        for (int level = before + 1; level <= after; level++) {
            bonus += Career.LEVEL_BONUS * level;
        }
        assertEquals(bonus, Career.bonus(before, after));
        assertEquals(Career.LEVEL_BONUS * 2, Career.bonus(1, 2));
        assertEquals(0, Career.bonus(7, 7));
    }

    @Test
    void everyKindOfWoodAndStonePays() {
        for (String wood : "oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak poplar".split(" ")) {
            assertEquals(1_50, Wages.HARVEST.get(wood + "_log"), wood);
        }
        for (String stone : "stone deepslate tuff cinnabar sulfur".split(" ")) {
            assertEquals(20, Wages.MINING.get(stone), stone);
        }
    }
}
