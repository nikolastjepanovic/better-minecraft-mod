package betterminecraft.client;

import betterminecraft.inventory.ExtraPanel;
import betterminecraft.inventory.ExtraSlots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** Draws the panel behind the {@link ExtraSlots}, out of pieces of the inventory's picture. */
public final class ExtraSlotsView {
    private static final int EDGE = ExtraPanel.EDGE;
    private static final int SLOT = ExtraPanel.SLOT;
    private static final int WIDTH = 176;
    private static final int HEIGHT = 166;
    /** The first slot of the main inventory in that picture. */
    private static final int SLOTS_Y = 83;
    private static final int PICTURE_ROWS = 3;

    private ExtraSlotsView() {
    }

    private static boolean has(AbstractContainerMenu menu) {
        Slot last = menu.slots.isEmpty() ? null : menu.slots.get(menu.slots.size() - 1);
        return last instanceof ExtraSlots.Place;
    }

    /** Of the panel and the gap before it. */
    public static int width(AbstractContainerMenu menu) {
        int columns = has(menu) ? ExtraSlots.of(Minecraft.getInstance().player).shown() : 0;
        return columns == 0 ? 0 : ExtraPanel.GAP + ExtraPanel.width(columns);
    }

    public static boolean contains(AbstractContainerMenu menu, double x, double y) {
        return x >= 0 && x < width(menu) && y >= 0 && y < ExtraPanel.HEIGHT;
    }

    public static void draw(GuiGraphicsExtractor graphics, AbstractContainerMenu menu, int right, int top) {
        if (!has(menu)) {
            return;
        }
        int columns = ExtraSlots.of(Minecraft.getInstance().player).show(graphics.guiWidth() - right);
        if (columns == 0) {
            return;
        }
        int x = right + ExtraPanel.GAP;
        int inner = columns * SLOT;
        int bottom = top + EDGE + ExtraSlots.ROWS * SLOT;
        blit(graphics, x, top, 0, 0, EDGE + inner, EDGE);
        blit(graphics, x + EDGE + inner, top, WIDTH - EDGE, 0, EDGE, EDGE);
        blit(graphics, x, bottom, 0, HEIGHT - EDGE, EDGE + inner, EDGE);
        blit(graphics, x + EDGE + inner, bottom, WIDTH - EDGE, HEIGHT - EDGE, EDGE, EDGE);
        for (int row = 0; row < ExtraSlots.ROWS; row++) {
            int from = SLOTS_Y + row % PICTURE_ROWS * SLOT;
            blit(graphics, x, top + EDGE + row * SLOT, 0, from, EDGE + inner, SLOT);
            blit(graphics, x + EDGE + inner, top + EDGE + row * SLOT, WIDTH - EDGE, from, EDGE, SLOT);
        }
    }

    private static void blit(GuiGraphicsExtractor graphics, int x, int y, int fromX, int fromY, int width, int height) {
        graphics.blit(GuiPipeline.TEXTURED, AbstractContainerScreen.INVENTORY_LOCATION, x, y, fromX, fromY, width, height, 256, 256);
    }
}
