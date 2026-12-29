package betterminecraft.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CatalogTest {
    @Test
    void ranksBetterMatchesFirst() {
        assertEquals(0, Catalog.rank("Solar Panel", "Power Plants", "solar panel"));
        assertEquals(1, Catalog.rank("Solar Panel", "Power Plants", " Solar"));
        assertEquals(2, Catalog.rank("Solar Panel", "Power Plants", "panels"));
        assertEquals(3, Catalog.rank("Solar Panel", "Power Plants", "plants"));
        assertEquals(3, Catalog.rank("Red Sofa", "Living Room", "living sofa"));
        assertEquals(0, Catalog.rank("oak_stairs", "", "oak stairs"));
        assertEquals(2, Catalog.rank("stick", "", "sticks"));
    }

    @Test
    void doesNotFindOtherThings() {
        assertEquals(-1, Catalog.rank("Solar Panel", "Power Plants", "turbine"));
        assertEquals(-1, Catalog.rank("Solar Panel", "Power Plants", "solar turbine"));
        assertEquals(-1, Catalog.rank("Bathtub", "Bathroom", "room"), "only the beginning of a word of the page");
        assertTrue(Catalog.rank("Bathtub", "Bathroom", "bath") > 0);
    }
}
