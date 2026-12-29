package betterminecraft.economy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Why the money of every player changed. */
public final class History {
    /** Older entries are forgotten. */
    static final int KEPT = 450;
    /** The same thing again within this time, in milliseconds, becomes one entry. */
    static final long TOGETHER = 10 * 60_000;

    /** One change. */
    public static final class Entry {
        /** Negative if it was spent. */
        public final long cents;
        /** What was left afterwards. */
        public final long balance;
        /** When it began, in milliseconds as in {@link System#currentTimeMillis()}. */
        public final long time;
        /** How many items were traded, or 0 if it was not about items. */
        public final int count;
        private final String text;
        /** The id of an item that stands for this change, without the "minecraft:" namespace. */
        public final String icon;

        private Entry(long cents, long balance, long time, int count, String text, String icon) {
            this.cents = cents;
            this.balance = balance;
            this.time = time;
            this.count = count;
            this.text = text;
            this.icon = icon;
        }

        public String text() {
            return count == 0 ? text : text.replaceFirst("#", Integer.toString(count)); // a name after it can have one too
        }
    }

    private final Map<UUID, List<Entry>> entries = new HashMap<>();

    /** @param text what happened, with # in the place of {@code count} if that is not 0 */
    void add(UUID player, long cents, long balance, long time, int count, String text, String icon) {
        List<Entry> all = entries.computeIfAbsent(player, p -> new ArrayList<>());
        String line = text.replaceAll("\\s+", " ");
        Entry last = all.isEmpty() ? null : all.get(all.size() - 1);
        if (last != null && last.text.equals(line) && last.cents < 0 == cents < 0 && time - last.time < TOGETHER) {
            all.set(all.size() - 1, new Entry(last.cents + cents, balance, last.time, last.count + count, line, icon));
            return;
        }
        all.add(new Entry(cents, balance, time, count, line, icon));
        if (all.size() > KEPT) {
            all.remove(0);
        }
    }

    /** The newest entry comes first. */
    public List<Entry> of(UUID player) {
        List<Entry> newest = new ArrayList<>(entries.getOrDefault(player, Collections.emptyList()));
        Collections.reverse(newest);
        return newest;
    }

    /** All entries as text by player. */
    Map<UUID, String> write() {
        Map<UUID, String> texts = new HashMap<>();
        entries.forEach((player, all) -> {
            StringBuilder text = new StringBuilder();
            for (Entry e : all) {
                text.append(e.cents).append('\t').append(e.balance).append('\t').append(e.time).append('\t').append(e.count)
                    .append('\t').append(e.icon).append('\t').append(e.text).append('\n');
            }
            texts.put(player, text.toString());
        });
        return texts;
    }

    void read(UUID player, String text) {
        List<Entry> all = new ArrayList<>();
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t", 6);
            if (parts.length == 6) {
                all.add(new Entry(Long.parseLong(parts[0]), Long.parseLong(parts[1]), Long.parseLong(parts[2]), Integer.parseInt(parts[3]),
                    parts[5], parts[4]));
            }
        }
        entries.put(player, all);
    }
}
