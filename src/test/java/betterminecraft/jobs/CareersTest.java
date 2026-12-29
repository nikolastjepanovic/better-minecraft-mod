package betterminecraft.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CareersTest {
    private static final UUID PLAYER = new UUID(1, 2);

    @TempDir
    Path dir;
    private Careers careers;

    @BeforeEach
    void setUp() throws IOException {
        careers = new Careers(dir.resolve("careers.properties"));
    }

    @Test
    void twoCareersAtMost() {
        assertTrue(careers.join(PLAYER, Career.MINER));
        assertFalse(careers.join(PLAYER, Career.MINER));
        assertTrue(careers.join(PLAYER, Career.HUNTER));
        assertFalse(careers.join(PLAYER, Career.FISHER));
        careers.earn(PLAYER, Career.MINER, 1_000_00);
        int level = careers.level(PLAYER, Career.MINER);
        careers.leave(PLAYER, Career.MINER);
        assertEquals(0, careers.activeLevel(PLAYER, Career.MINER));
        assertEquals(level, careers.level(PLAYER, Career.MINER), "the level stays");
        assertTrue(careers.join(PLAYER, Career.FISHER));
    }

    @Test
    void levelsRaiseThePay() {
        assertEquals(1, Career.level(0));
        assertEquals(1, Career.level(Career.needed(1) - 1));
        assertEquals(2, Career.level(Career.needed(1)));
        assertEquals(0, Career.progress(Career.needed(1)));
        assertEquals(Career.HIGHEST_LEVEL, Career.level(Long.MAX_VALUE));
        assertEquals(1, Career.progress(Long.MAX_VALUE));
        assertEquals(120_00, careers.earn(PLAYER, Career.MINER, 120_00));
        careers.earn(PLAYER, Career.MINER, 100_000_00);
        int level = careers.level(PLAYER, Career.MINER);
        assertTrue(level > 40 && level <= 50, "level " + level);
        assertEquals(Career.percent(level), careers.earn(PLAYER, Career.MINER, 100));
    }

    @Test
    void placedBlocksAreNoWork() {
        assertFalse(careers.wasPlaced(PLAYER, "coal_ore", 5), "what was placed long ago is forgiven");
        assertFalse(careers.wasPlaced(PLAYER, "coal_ore", 5));
        assertTrue(careers.wasPlaced(PLAYER, "coal_ore", 7));
        assertTrue(careers.wasPlaced(PLAYER, "coal_ore", 7));
        assertFalse(careers.wasPlaced(PLAYER, "coal_ore", 7), "two were placed, two are gone");
    }

    @Test
    void placedOresNeverPayOnceTheModWatches() {
        careers.watch(PLAYER, "diamond_ore", 5);
        careers.watch(PLAYER, "diamond_ore", 90);
        for (int i = 0; i < 64; i++) {
            assertTrue(careers.wasPlaced(PLAYER, "diamond_ore", 69), "placed before the first one was broken");
        }
        assertFalse(careers.wasPlaced(PLAYER, "diamond_ore", 69), "a real one");
    }

    @Test
    void blocksOfDronesAreNoWork() throws IOException {
        careers.placedFor(PLAYER, "gold_ore"); // not known yet, so nothing to count from
        careers.watch(PLAYER, "gold_ore", 0);
        careers.placedFor(PLAYER, "gold_ore");
        careers.placedFor(PLAYER, "gold_ore");
        careers.save();
        Careers loaded = new Careers(dir.resolve("careers.properties"));
        assertTrue(loaded.wasPlaced(PLAYER, "gold_ore", 0));
        assertTrue(loaded.wasPlaced(PLAYER, "gold_ore", 0));
        assertFalse(loaded.wasPlaced(PLAYER, "gold_ore", 0));
    }

    @Test
    void aBreedingMachineIsPaidLikeAFarm() {
        assertEquals(Wages.BREED, Work.birth(1));
        assertEquals(Wages.BREED, Work.birth(Work.FULL_BIRTHS));
        assertEquals(Wages.BREED / 5, Work.birth(Work.FULL_BIRTHS + 1));
    }

    @Test
    void everythingSurvivesARestart() throws IOException {
        careers.join(PLAYER, Career.EXPLORER);
        careers.join(PLAYER, Career.BUILDER);
        careers.earn(PLAYER, Career.EXPLORER, 777_00);
        assertTrue(careers.find(PLAYER, "overworld/3,-4"));
        assertFalse(careers.find(PLAYER, "overworld/3,-4"));
        assertTrue(careers.find(PLAYER, "at/village_plains@12,-40"));
        careers.wasPlaced(PLAYER, "oak_log", 9);
        careers.save();
        Careers loaded = new Careers(dir.resolve("careers.properties"));
        assertEquals(Arrays.asList(Career.EXPLORER, Career.BUILDER), loaded.chosen(PLAYER));
        assertEquals(777_00, loaded.work(PLAYER, Career.EXPLORER));
        assertFalse(loaded.find(PLAYER, "at/village_plains@12,-40"));
        assertTrue(loaded.wasPlaced(PLAYER, "oak_log", 10));
    }

    @Test
    void aBrokenFileIsNotOverwritten() throws IOException {
        Files.write(dir.resolve("careers.properties"), ("chosen." + PLAYER + "=PIRATE\n").getBytes());
        assertThrows(IOException.class, () -> new Careers(dir.resolve("careers.properties")));
    }

    @Test
    void onlyWhatPeopleBuildWithIsBuilding() {
        for (String id : "oak_planks stone_bricks white_wool glass red_concrete spruce_door polished_andesite stripped_oak_log".split(" ")) {
            assertTrue(Wages.isBuilding(id), id);
        }
        for (String id : "dirt stone cobblestone sand oak_log torch grass_block oak_sapling diamond_ore".split(" ")) {
            assertFalse(Wages.isBuilding(id), id);
        }
        assertTrue(Wages.isTreasure("diamond_ore"));
        assertFalse(Wages.isTreasure("stone"));
        assertEquals(0, Wages.hunting("cow", false));
        assertTrue(Wages.hunting("some_mod:ghoul", true) > 0);
    }
}
