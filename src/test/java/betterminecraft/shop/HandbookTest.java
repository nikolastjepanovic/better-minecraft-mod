package betterminecraft.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import betterminecraft.power.Machine;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class HandbookTest {
    @Test
    void explainsEveryMachine() {
        Set<String> explained = new HashSet<>();
        Handbook.entries().forEach(entry -> explained.addAll(entry.machines()));
        Set<String> all = new HashSet<>();
        for (Machine machine : Machine.values()) {
            all.add(machine.id);
        }
        assertEquals(all, explained);
    }

    /** A page has room for 14 lines of 114 pixels. */
    @Test
    void fitsOnItsPages() {
        List<Component> pages = Handbook.pages();
        assertTrue(pages.size() <= 125, pages.size() + " pages");
        for (Component page : pages) {
            List<String> lines = page.getString().stripTrailing().lines().toList();
            assertTrue(lines.size() <= 14, page.getString());
            for (String line : lines) {
                assertTrue(line.contains("\u2588") || Handbook.width(line) <= 114, line);
            }
        }
    }

    @Test
    void hasShortTitles() {
        for (Handbook.Entry entry : Handbook.entries()) {
            assertTrue(Handbook.width(entry.title()) + entry.title().length() <= 114, entry.title());
            assertTrue(Handbook.width(entry.chapter()) + entry.chapter().length() <= 114, entry.chapter());
        }
    }

    /** Every letter below a drawing is in the drawing. */
    @Test
    void explainsItsDrawings() {
        for (Handbook.Entry entry : Handbook.entries()) {
            String drawn = String.join("", entry.lines().stream().filter(line -> line.startsWith("|")).toList());
            for (String line : entry.lines()) {
                for (int i = line.indexOf('{'); i >= 0; i = line.indexOf('{', i + 1)) {
                    assertTrue(drawn.indexOf(line.charAt(i + 1)) >= 0, entry.title() + ": " + line);
                }
            }
        }
    }
}
