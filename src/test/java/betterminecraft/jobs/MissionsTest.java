package betterminecraft.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.economy.Economy;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MissionsTest {
    private static final UUID PLAYER = new UUID(1, 2);

    @TempDir
    Path dir;
    private MissionBoard board;

    @BeforeEach
    void setUp() throws IOException {
        board = new MissionBoard(dir.resolve("missions.properties"), new Random(1));
    }

    private static List<String> texts(List<Mission> missions) {
        List<String> texts = new ArrayList<>();
        missions.forEach(mission -> texts.add(mission.write()));
        return texts;
    }

    @Test
    void threeDifferentMissionsADay() {
        Set<Mission.Kind> seen = EnumSet.noneOf(Mission.Kind.class);
        for (int day = 0; day < 100; day++) {
            List<Mission> offers = board.offers(PLAYER, day * Economy.DAY + 5, kind -> kind != Mission.Kind.DEFENSE);
            List<String> texts = texts(offers);
            assertEquals(3, offers.size());
            Set<Mission.Kind> kinds = EnumSet.noneOf(Mission.Kind.class);
            for (int i = 0; i < 3; i++) {
                assertEquals(i + 1, offers.get(i).level);
                assertTrue(offers.get(i).pay >= MissionBoard.PAY[i] * 0.85 && offers.get(i).pay <= MissionBoard.PAY[i] * 1.25);
                kinds.add(offers.get(i).kind);
            }
            assertEquals(3, kinds.size(), "all different");
            seen.addAll(kinds);
            assertEquals(texts, texts(board.offers(PLAYER, (day + 1) * Economy.DAY - 1, kind -> true)), "the same all day");
        }
        assertEquals(EnumSet.complementOf(EnumSet.of(Mission.Kind.DEFENSE)), seen);
    }

    @Test
    void oneAtATimeAndThenEverybodyLeaves() {
        List<Mission> offers = board.offers(PLAYER, 0, kind -> true);
        Mission first = offers.get(0);
        board.begin(PLAYER, first);
        assertEquals(2, board.offers(PLAYER, 0, kind -> true).size());
        assertThrows(IllegalStateException.class, () -> board.begin(PLAYER, board.offers(PLAYER, 0, kind -> true).get(0)));
        first.enemies.add(new UUID(3, 4));
        first.customer = new UUID(5, 6);
        board.end(PLAYER);
        assertNull(board.current(PLAYER));
        assertEquals(2, board.leaving.size());
    }

    @Test
    void everythingSurvivesARestart() throws IOException {
        for (Mission.Kind kind : Mission.Kind.values()) {
            for (int level = 1; level <= Mission.LEVELS; level++) {
                Mission mission = board.make(kind, level);
                assertEquals(mission.write(), Mission.read(mission.write()).write());
                assertTrue(mission.steps() > 0);
            }
        }
        Mission mission = board.make(Mission.Kind.HEIST, 3);
        List<String> offers = texts(board.offers(PLAYER, 0, kind -> true));
        board.begin(PLAYER, mission);
        mission.step = 2;
        mission.x = -300;
        mission.enemies.add(new UUID(3, 4));
        mission.enemies.add(new UUID(7, 8));
        mission.boss = new UUID(7, 8);
        mission.blocks.add("1,64,-3,campfire");
        mission.blocks.add("1,64,-5,barrel");
        board.leaving.add(new UUID(9, 9));
        board.save();
        MissionBoard loaded = new MissionBoard(dir.resolve("missions.properties"));
        assertEquals(mission.write(), loaded.current(PLAYER).write());
        assertEquals(mission.enemies, loaded.current(PLAYER).enemies);
        assertEquals(mission.blocks, loaded.current(PLAYER).blocks);
        assertEquals(offers, texts(loaded.offers(PLAYER, 0, kind -> true)));
        assertEquals(board.leaving, loaded.leaving);
        assertNotEquals(offers, texts(loaded.offers(PLAYER, Economy.DAY, kind -> true)));
    }

    @Test
    void directionsAreRight() {
        assertEquals("north", Missions.direction(0, -100));
        assertEquals("east", Missions.direction(100, 0));
        assertEquals("south", Missions.direction(0, 100));
        assertEquals("west", Missions.direction(-100, 5));
        assertEquals("north-east", Missions.direction(100, -100));
        assertEquals("\u2191", Missions.arrow(0));
        assertEquals("\u2192", Missions.arrow(90));
        assertEquals("\u2190", Missions.arrow(-90));
        assertEquals("\u2193", Missions.arrow(540));
    }
}
