package betterminecraft.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** What the history of the money says about work. */
class CareerTextsTest {
    @Test
    void theHistorySpeaksEnglish() {
        assertEquals("a miner, a hunter, a farmer, a fisher, a builder, an explorer",
            Arrays.stream(Career.values()).map(Career::withArticle).collect(Collectors.joining(", ")));
    }
}
