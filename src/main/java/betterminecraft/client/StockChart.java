package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.economy.Money;
import betterminecraft.shop.StocksMenu;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/** Draws the prices of a company over the upper rows of the window. The server puts them into one of the icons. */
public final class StockChart {
    private static final int LEFT = 7;
    private static final int TOP = 17;
    private static final int WIDTH = 162;
    private static final int HEIGHT = 72;
    /** Everything is drawn this much finer than the window. */
    private static final int FINE = 3;
    private static final int LABELS = 82;
    private static final int EDGE = 8;
    private static final int BACKGROUND = 0xFF12161D;
    private static final int GRID = 0xFF252C38;
    private static final int TEXT = 0xFF9AA6B8;
    private static final int UP = 0xFF2ECC71;
    private static final int DOWN = 0xFFE74C3C;

    private static ItemStack last = ItemStack.EMPTY;
    private static int[] prices = {};

    private StockChart() {
    }

    private static int[] read(AbstractContainerMenu menu) {
        ItemStack stack = menu instanceof ChestMenu && menu.slots.size() > StocksMenu.CHART ? menu.slots.get(StocksMenu.CHART).getItem() : ItemStack.EMPTY;
        if (stack != last) {
            last = stack;
            String mark = stack.isEmpty() ? "" : Compat.mark(stack);
            prices = mark.startsWith(StocksMenu.CHART_MARK) && !mark.endsWith(":")
                ? Arrays.stream(mark.substring(mark.lastIndexOf(':') + 1).split(",")).mapToInt(Integer::parseInt).toArray() : new int[0];
        }
        return prices;
    }

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerMenu menu, int left, int top) {
        int[] shown = read(menu);
        if (shown.length < 2) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        double mouseX = client.mouseHandler.getScaledXPos(client.getWindow()) - left - LEFT;
        double mouseY = client.mouseHandler.getScaledYPos(client.getWindow()) - top - TOP;
        graphics.pose().pushMatrix();
        graphics.pose().translate(left + LEFT, top + TOP);
        graphics.pose().scale(1F / FINE, 1F / FINE);
        draw(graphics, client.font, shown, mouseX >= 0 && mouseX < WIDTH && mouseY >= 0 && mouseY < HEIGHT ? (int) (mouseX * FINE) : -1);
        graphics.pose().popMatrix();
    }

    private static void draw(GuiGraphicsExtractor graphics, Font font, int[] prices, int mouse) {
        int width = WIDTH * FINE;
        int height = HEIGHT * FINE;
        int right = width - LABELS;
        graphics.fill(0, 0, width, height, BACKGROUND);
        double low = Arrays.stream(prices).min().orElse(0);
        double high = Arrays.stream(prices).max().orElse(1);
        double room = Math.max(1, (high - low) * 0.08);
        low = Math.max(0, low - room);
        high += room;
        for (int i = 0; i < 4; i++) {
            double price = low + (high - low) * (i + 0.5) / 4;
            int y = y(price, low, high, height);
            graphics.fill(EDGE, y, right, y + 1, GRID);
            label(graphics, font, Math.round(price), right, y, TEXT, 0);
        }
        int color = prices[prices.length - 1] >= prices[0] ? UP : DOWN;
        int before = y(prices[0], low, high, height);
        for (int x = EDGE; x < right; x++) {
            double at = (x - EDGE) / (double) (right - EDGE - 1) * (prices.length - 1);
            int index = Math.min(prices.length - 2, (int) at);
            int y = y(prices[index] + (prices[index + 1] - prices[index]) * (at - index), low, high, height);
            graphics.fill(x, y, x + 1, height - EDGE, color & 0x00FFFFFF | 0x2E000000);
            graphics.fill(x, Math.min(y, before) - 1, x + 1, Math.max(y, before) + 2, color);
            before = y;
        }
        int now = prices[prices.length - 1];
        label(graphics, font, now, right, y(now, low, high, height), 0xFFFFFFFF, color);
        if (mouse >= EDGE && mouse < right) {
            int index = (int) Math.round((mouse - EDGE) / (double) (right - EDGE - 1) * (prices.length - 1));
            int y = y(prices[index], low, high, height);
            graphics.fill(mouse, EDGE, mouse + 1, height - EDGE, 0x80FFFFFF);
            graphics.fill(mouse - 3, y - 3, mouse + 4, y + 4, 0xFFFFFFFF);
            label(graphics, font, prices[index], right, y, 0xFF12161D, 0xFFFFFFFF);
        }
    }

    private static int y(double price, double low, double high, int height) {
        return height - EDGE - (int) Math.round((price - low) / (high - low) * (height - 2 * EDGE));
    }

    /** A price beside the chart. @param background 0 for none */
    private static void label(GuiGraphicsExtractor graphics, Font font, long cents, int x, int y, int color, int background) {
        String text = Money.format(cents);
        float size = Math.min(1.5F, (LABELS - 8F) / font.width(text));
        if (background != 0) {
            graphics.fill(x, y - 9, x + LABELS, y + 9, background);
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + 5, y - 4 * size);
        graphics.pose().scale(size, size);
        graphics.text(font, text, 0, 0, color, false);
        graphics.pose().popMatrix();
    }
}
