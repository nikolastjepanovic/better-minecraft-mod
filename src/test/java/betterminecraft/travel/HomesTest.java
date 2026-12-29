package betterminecraft.travel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.travel.Homes.Place;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HomesTest {
    private static final UUID PLAYER = new UUID(1, 2);
    private static final Place HERE = new Place("minecraft:overworld", 0.5, 64, 0.5);

    @TempDir
    Path dir;
    private Homes homes;

    @BeforeEach
    void setUp() throws IOException {
        homes = new Homes(dir.resolve("homes.properties"));
    }

    @Test
    void nineHomesEachDearerThanTheOneBefore() {
        assertFalse(homes.set(PLAYER, "home", HERE), "nothing is free");
        long last = 0;
        for (int i = 0; i < Homes.MOST; i++) {
            long price = homes.price(PLAYER);
            assertTrue(price > last);
            last = price;
            homes.buy(PLAYER);
            assertTrue(homes.set(PLAYER, homes.freeName(PLAYER), HERE));
        }
        assertEquals(List.of("home", "home2", "home3", "home4", "home5", "home6", "home7", "home8", "home9"), new ArrayList<>(homes.of(PLAYER).keySet()));
        assertEquals(0, homes.price(PLAYER), "there is no tenth");
        homes.buy(PLAYER);
        assertEquals(Homes.MOST, homes.bought(PLAYER));
        assertFalse(homes.set(PLAYER, "tenth", HERE));
        assertTrue(homes.set(PLAYER, "home9", new Place("minecraft:the_nether", 1, 2, 3)), "but they can be moved");
        assertTrue(homes.remove(PLAYER, "home4"));
        assertFalse(homes.remove(PLAYER, "home4"));
        assertEquals("home4", homes.freeName(PLAYER));
        assertTrue(homes.set(PLAYER, "tenth", HERE), "and what was paid for can be used again");
    }

    @Test
    void namesThatWouldBreakTheFileAreNoNames() {
        for (String name : new String[] {"", " ", "a b", "A", "a=b", "a@b", "a\nb", "a\n", "a:b", "x".repeat(17), "\u00e4", "\u0665", "../a", "%s"}) {
            assertFalse(Homes.isName(name), name);
        }
        for (String name : new String[] {"a", "0", "-", "_", "x".repeat(16), "lost", "bought", "death"}) {
            assertTrue(Homes.isName(name), name);
        }
    }

    /** Names that are also words of the file. */
    @Test
    void everythingComesBackInTheSameOrder() throws IOException {
        for (String name : new String[] {"lost", "bought", "death", "-"}) {
            homes.buy(PLAYER);
            homes.set(PLAYER, name, new Place("some_mod:deep/dark", -29_999_983.123456789, -63.5, 1e-9));
        }
        homes.died(PLAYER, HERE);
        homes.lost(PLAYER, 5_000_00);
        homes.save();
        Homes again = new Homes(dir.resolve("homes.properties"));
        assertEquals(List.of("lost", "bought", "death", "-"), new ArrayList<>(again.of(PLAYER).keySet()));
        Place place = again.of(PLAYER).get("death");
        assertEquals("some_mod:deep/dark", place.dimension);
        assertEquals(-29_999_983.123456789, place.x);
        assertEquals(1e-9, place.z);
        assertEquals(4, again.bought(PLAYER));
        assertEquals(500_00, again.back(PLAYER, Long.MAX_VALUE));
        assertEquals(64, again.death(PLAYER).y);
    }

    @Test
    void tripsHaveALowestAndAHighestPrice() {
        homes.buy(PLAYER);
        homes.buy(PLAYER);
        homes.set(PLAYER, "first", HERE);
        homes.set(PLAYER, "far", new Place("minecraft:overworld", 29_000_000, 64, -29_000_000));
        assertEquals(10_00, homes.trip(PLAYER, "first", new Place("minecraft:the_end", 1e7, 0, 1e7)), "the first one is cheap from everywhere");
        assertEquals(Homes.LONGEST_TRIP, homes.trip(PLAYER, "far", HERE));
        assertEquals(Homes.LONGEST_TRIP, homes.trip(PLAYER, "far", new Place("minecraft:the_nether", 29_000_000, 64, -29_000_000)));
        assertEquals(Homes.TRIP, homes.trip(PLAYER, "far", homes.of(PLAYER).get("far")));
    }

    @Test
    void theWayBackNeverTakesMoreThanHalf() {
        assertNull(homes.death(PLAYER));
        homes.died(PLAYER, HERE);
        assertEquals(100_00, homes.back(PLAYER, 1_000_00));
        assertEquals(50_00, homes.back(PLAYER, 100_00));
        assertEquals(0, homes.back(PLAYER, 1));
        assertEquals(0, homes.back(PLAYER, 0));
        homes.lost(PLAYER, 1_000_000_000_00L);
        assertEquals(10_000_00, homes.back(PLAYER, 1_000_000_00));
        homes.died(PLAYER, new Place("minecraft:the_nether", 1, 2, 3));
        assertEquals(100_00, homes.back(PLAYER, 1_000_000_00), "only the last death counts");
        homes.forgetDeath(PLAYER);
        assertNull(homes.death(PLAYER));
    }

    @Test
    void aWorldWithoutHomesCanBeSavedAndRead() throws IOException {
        homes.save();
        assertTrue(Files.notExists(dir.resolve("homes.properties")), "nothing to save yet");
        homes.lost(PLAYER, 0);
        homes.save();
        assertEquals(0, new Homes(dir.resolve("homes.properties")).bought(PLAYER));
    }
}
