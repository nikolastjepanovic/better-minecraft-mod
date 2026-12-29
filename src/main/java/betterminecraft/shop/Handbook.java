package betterminecraft.shop;

import betterminecraft.Compat;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * A book that explains every machine and how it has to be placed. The text is in handbook.txt: "#" starts a chapter,
 * "##" an entry, "|" a row of a drawing where every letter is a block, and "{X}" explains the letter X.
 */
public final class Handbook {
    public static final long CENTS = 1000_00;
    private static final int LINES = 14;
    /** In pixels. */
    private static final int WIDTH = 114;
    private static final String BLOCK = "\u2588";
    /** What the letters in a drawing look like. */
    private static final String KEYS = ".g=GMCBWTS~#PLFRKXHYEDVbOIZe:fAwJ";
    private static final int[] COLORS = {0xE9E2CC, 0x6E8F4B, 0x3A3F47, 0xE0A21B, 0xC2502E, 0x8A5A2B, 0x35B44A, 0xDADDE2, 0xE0A21B, 0x1F4FC4, 0x74A9F0,
        0x8D8D8D, 0xE0A21B, 0xF0601A, 0x9ACD32, 0xC7D02A, 0xB07CD8, 0x18A0A8, 0x9440C8, 0x5B2A9E, 0xD8432E, 0xB98A50, 0x20C060, 0x222222, 0x1E9C6A,
        0xD9A25C, 0x2E7FD0, 0x18A0A8, 0xF2C94C, 0x7A5230, 0xE0A21B, 0xA9744A, 0xBBBBBB};

    /** @param machines the ids of what it explains, which HandbookTest checks */
    record Entry(String chapter, String title, List<String> machines, List<String> lines) {
    }

    private static List<Filterable<Component>> pages;

    private Handbook() {
    }

    public static ItemStack create() {
        if (pages == null) {
            pages = pages().stream().map(Filterable::passThrough).toList();
        }
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("The Handbook"), "Better Minecraft", 0, pages, true));
        return stack;
    }

    /** For windows, without the many pages. */
    static ItemStack icon() {
        return new ItemStack(Items.WRITTEN_BOOK);
    }

    static List<Entry> entries() {
        String text;
        try (InputStream in = Handbook.class.getResourceAsStream("/betterminecraft/handbook.txt")) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<Entry> entries = new ArrayList<>();
        String chapter = "";
        for (String line : text.lines().toList()) {
            if (line.startsWith("# ")) {
                chapter = line.substring(2);
            } else if (line.startsWith("## ")) {
                String[] parts = line.substring(3).split(" = ");
                entries.add(new Entry(chapter, parts[0], parts.length > 1 ? List.of(parts[1].split(" ")) : List.of(), new ArrayList<>()));
            } else {
                entries.get(entries.size() - 1).lines.add(line);
            }
        }
        return entries;
    }

    // --- pages

    /** The cover, the contents, where every line can be clicked, and then every entry on pages of its own. */
    static List<Component> pages() {
        List<Entry> entries = entries();
        List<List<Component>> texts = new ArrayList<>();
        for (Entry entry : entries) {
            texts.add(split(entry));
        }
        // A line for every chapter and entry
        int contents = contents(entries, new int[entries.size()]).size();
        int[] starts = new int[entries.size()];
        int page = 2 + contents;
        for (int i = 0; i < starts.length; i++) {
            starts[i] = page;
            page += texts.get(i).size();
        }
        List<Component> all = new ArrayList<>();
        all.add(cover());
        all.addAll(contents(entries, starts));
        texts.forEach(all::addAll);
        return all;
    }

    private static Component cover() {
        return Component.literal("\n\n\n").append(colored("  The Handbook\n", 0x9A5B00).withStyle(ChatFormatting.BOLD)).append(colored("\n Every machine: what\n it does, and how it\n has to be placed.\n", 0x333333))
            .append(colored("\n\n Click a line on the\n next pages to go\n there, and a title\n to come back.", 0x777777));
    }

    private static List<Component> contents(List<Entry> entries, int[] starts) {
        List<Component> found = new ArrayList<>();
        MutableComponent page = Component.empty();
        int used = 0;
        String chapter = "";
        for (int i = 0; i < starts.length; i++) {
            Entry entry = entries.get(i);
            boolean first = !entry.chapter.equals(chapter);
            // A chapter does not start on the last lines of a page
            if (used + (first ? 3 : 1) > LINES) {
                found.add(page);
                page = Component.empty();
                used = 0;
            }
            if (first) {
                if (used > 0) {
                    page.append("\n");
                    used++;
                }
                chapter = entry.chapter;
                page.append(colored(chapter + "\n", 0x9A5B00).withStyle(ChatFormatting.BOLD));
                used++;
            }
            page.append(link(" " + entry.title + "\n", 0x1F4FA8, starts[i], "Page " + starts[i]));
            used++;
        }
        found.add(page);
        return found;
    }

    private static MutableComponent colored(String text, int color) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color));
    }

    private static MutableComponent link(String text, int color, int page, String hint) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color).withClickEvent(new ClickEvent.ChangePage(Math.max(1, page)))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint))));
    }

    /** One line on the page, and whether it is part of a drawing that must not be torn apart. */
    private record Line(Component text, boolean drawing) {
    }

    private static List<Component> split(Entry entry) {
        List<List<Line>> blocks = new ArrayList<>();
        List<Line> block = new ArrayList<>();
        for (String line : entry.lines) {
            boolean drawing = line.startsWith("|");
            if (line.isBlank() || drawing && !block.isEmpty() && !block.get(block.size() - 1).drawing && block.size() > 2) {
                if (!block.isEmpty()) {
                    blocks.add(block);
                }
                block = new ArrayList<>();
            }
            if (drawing) {
                block.add(new Line(drawing(line.substring(1).stripTrailing()), true));
            } else if (!line.isBlank()) {
                for (String part : wrap(line)) {
                    block.add(new Line(text(part), false));
                }
            }
        }
        if (!block.isEmpty()) {
            blocks.add(block);
        }
        List<Component> pages = new ArrayList<>();
        MutableComponent page = title(entry);
        int used = 2;
        boolean fresh = true;
        for (List<Line> lines : blocks) {
            int gap = fresh ? 0 : 1;
            // A drawing stays in one piece, and of a text at least two lines
            boolean drawn = lines.stream().anyMatch(Line::drawing);
            if (!fresh && used + gap + (drawn ? lines.size() : Math.min(2, lines.size())) > LINES) {
                pages.add(page);
                page = Component.empty();
                used = 0;
                gap = 0;
            }
            if (gap > 0) {
                page.append("\n");
                used++;
            }
            for (Line line : lines) {
                if (used == LINES) {
                    pages.add(page);
                    page = Component.empty();
                    used = 0;
                }
                page.append(line.text).append("\n");
                used++;
            }
            fresh = false;
        }
        pages.add(page);
        return pages;
    }

    private static MutableComponent title(Entry entry) {
        return Component.empty().append(link(entry.title, 0x9A5B00, 2, "Back to the contents").withStyle(ChatFormatting.BOLD)).append("\n\n");
    }

    private static Component drawing(String row) {
        MutableComponent line = colored(" ", 0);
        for (char key : row.toCharArray()) {
            line.append(colored(BLOCK, color(key)));
        }
        return line;
    }

    static int color(char key) {
        int index = KEYS.indexOf(key);
        if (index < 0) {
            throw new IllegalArgumentException("No color for " + key);
        }
        return COLORS[index];
    }

    /** Text in which "{X}" is the block of a drawing. */
    private static Component text(String line) {
        MutableComponent all = Component.empty();
        int at = 0;
        for (int i = line.indexOf('{'); i >= 0; i = line.indexOf('{', at)) {
            all.append(colored(line.substring(at, i), 0x222222)).append(colored(BLOCK, color(line.charAt(i + 1))));
            at = i + 3;
        }
        return all.append(colored(line.substring(at), 0x222222));
    }

    // --- widths

    private static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        String line = "";
        // A block and what it stands for stay together
        for (String word : text.replace("} ", "}\u0001").split(" ")) {
            word = word.replace('\u0001', ' ');
            if (!line.isEmpty() && width(line + " " + word) > WIDTH) {
                lines.add(line);
                line = text.startsWith("- ") ? "  " + word : word;
            } else {
                line = line.isEmpty() ? word : line + " " + word;
            }
        }
        lines.add(line);
        return lines;
    }

    /** In pixels, with the font of the game. */
    static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{') {
                width += 9;
                i += 2;
            } else {
                width += "i!,.:;|'".indexOf(c) >= 0 ? 2 : c == 'l' ? 3 : "tI[] \"()*".indexOf(c) >= 0 ? 4 : "fk<>".indexOf(c) >= 0 ? 5 : c == '~' || c == '@' ? 7 : 6;
            }
        }
        return width;
    }
}
