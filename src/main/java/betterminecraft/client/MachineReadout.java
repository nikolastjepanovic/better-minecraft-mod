package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.shop.Readout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/** Draws a display into the window of a machine: how many of its kind are connected, and what they do. */
public final class MachineReadout {
    private static final int LEFT = 7;
    private static final int TOP = 17;
    private static final int SLOT = 18;
    private static final int WIDTH = 9 * SLOT;
    private static final int EDGE = 0xFF39424F;
    private static final int BACKGROUND = 0xFF12161D;
    private static final int BAR = 0xFF2ECC71;

    private static ItemStack last = ItemStack.EMPTY;
    private static String mark = "";

    private MachineReadout() {
    }

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerMenu menu, int left, int top) {
        ItemStack stack = menu instanceof ChestMenu && menu.slots.size() > Readout.SLOT ? menu.slots.get(Readout.SLOT).getItem() : ItemStack.EMPTY;
        if (stack != last) {
            last = stack;
            mark = stack.isEmpty() ? "" : Compat.mark(stack);
        }
        Font font = Minecraft.getInstance().font;
        if (mark.startsWith(Readout.PANEL)) {
            int row = mark.charAt(Readout.PANEL.length()) - '0';
            panel(graphics, font, mark.substring(Readout.PANEL.length() + 1).split("\n"), left + LEFT, top + TOP + row * SLOT, WIDTH, (5 - row) * SLOT);
        } else if (mark.startsWith(Readout.SIDES)) {
            String[] sides = mark.substring(Readout.SIDES.length()).split("\t", 2);
            for (int i = 0; i < 2; i++) {
                if (!sides[i].isBlank()) {
                    panel(graphics, font, sides[i].stripTrailing().split("\n"), left + LEFT + i * 5 * SLOT, top + TOP, 4 * SLOT, SLOT);
                }
            }
        }
    }

    private static void panel(GuiGraphicsExtractor graphics, Font font, String[] lines, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, EDGE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, BACKGROUND);
        boolean small = height <= SLOT;
        int edge = small ? 1 : height <= 2 * SLOT ? 2 : 3;
        float each = (height - 2 * edge) / (float) lines.length;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            float middle = y + edge + each * (i + 0.5F);
            if (line.charAt(0) == '%') {
                int from = Math.round(middle - 2);
                int full = width - 12;
                graphics.fill(x + 6, from, x + 6 + full, from + 4, EDGE);
                graphics.fill(x + 6, from, x + 6 + Math.round(full * Integer.parseInt(line.substring(1)) / 1000F), from + 4, BAR);
                continue;
            }
            String text = line.substring(1);
            float size = Math.min(small ? 0.8F : i == 0 ? 1.1F : 1, Math.min((width - (small ? 6F : 12F)) / Math.max(1, font.width(text)), each / 9));
            graphics.pose().pushMatrix();
            graphics.pose().translate(small ? x + (width - font.width(text) * size) / 2 : x + 6, middle - 4 * size);
            graphics.pose().scale(size, size);
            graphics.text(font, text, 0, 0, switch (line.charAt(0)) {
                case 'g' -> 0xFF5BE38C;
                case 'r' -> 0xFFFF6B5E;
                case 'y' -> 0xFFF6C445;
                default -> 0xFFD5DCE6;
            }, false);
            graphics.pose().popMatrix();
        }
    }
}
