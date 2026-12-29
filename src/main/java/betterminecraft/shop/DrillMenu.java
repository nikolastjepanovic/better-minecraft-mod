package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.power.Device;
import betterminecraft.power.Drill;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** Starts a Laser Drill and shows how far it is. */
final class DrillMenu extends WorkMenu {
    private static final int INFO = 4;
    private static final int SIZE = 10;
    private static final int KEEP = 16;
    private static final int SPEED = 19;
    private static final int PROGRESS = 25;
    private static final int GO = 40;

    DrillMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device) {
        super(id, inventory, player, server, economy, grid, device, "The yellow frame shows where it will dig");
        redraw();
    }

    private Drill drill() {
        return Drill.of(level(), device);
    }

    @Override
    protected void press(int slot, boolean left, boolean shift) {
        Drill.Settings now = drill().settings();
        if (slot >= SIZE && slot < SIZE + Drill.SIZES.length) {
            if (now.running() && !drill().isFinished()) {
                fail("Stop it first");
            } else {
                drill().change(grid, new Drill.Settings(Drill.SIZES[slot - SIZE], now.speed(), now.everything(), false));
            }
        } else if (slot >= SPEED && slot < SPEED + Drill.SPEEDS.length) {
            drill().change(grid, new Drill.Settings(now.size(), Drill.SPEEDS[slot - SPEED], now.everything(), now.running()));
        } else if (slot == KEEP) {
            drill().change(grid, new Drill.Settings(now.size(), now.speed(), !now.everything(), now.running()));
        } else if (slot == GO) {
            boolean start = !now.running() || drill().isFinished();
            if (start && drill().isFinished()) {
                drill().change(grid, new Drill.Settings(now.size(), now.speed(), now.everything(), false));
            }
            drill().change(grid, new Drill.Settings(now.size(), now.speed(), now.everything(), start));
            succeed(start ? Compat.text("Started", ChatFormatting.GREEN) : Compat.text("Stopped", ChatFormatting.YELLOW));
        }
    }

    @Override
    protected void draw() {
        Drill drill = drill();
        drill.show();
        Drill.Settings now = drill.settings();
        slots.setItem(INFO, info());
        for (int i = 0; i < Drill.SIZES.length; i++) {
            int size = Drill.SIZES[i];
            long blocks = (long) size * size * (device.pos.getY() - drill.bottom());
            slots.setItem(SIZE + i, choice(size == now.size()).of(Items.IRON_PICKAXE, size + " x " + size + " blocks",
                String.format(Locale.ROOT, "Up to %,d blocks down to bedrock", blocks), "Up to " + PowerItems.format(blocks * Machine.DRILL_USE),
                String.format(Locale.ROOT, "Room for them: %,d double chests", blocks / (54 * 64) + 1)));
        }
        for (int i = 0; i < Drill.SPEEDS.length; i++) {
            int speed = Drill.SPEEDS[i];
            long minutes = (long) now.size() * now.size() * (device.pos.getY() - drill.bottom()) / speed / 60 + 1;
            slots.setItem(SPEED + i, choice(speed == now.speed()).of(Items.REDSTONE, speed + " blocks per second",
                "Uses " + PowerItems.format(speed * Machine.DRILL_USE) + " per second", "Down to bedrock in about " + minutes + " minutes",
                "Slower if there is less electricity"));
        }
        slots.setItem(KEEP, button(now.everything() ? Items.CHEST : Items.DIAMOND,
            Compat.text(now.everything() ? "Keeps everything" : "Keeps only what is worth something", ChatFormatting.GREEN),
            gray(now.everything() ? "Stone and dirt, too" : "Stone, dirt and the like disappear"), gray("Click to change")));
        slots.setItem(PROGRESS, button(Items.SPYGLASS, Compat.text(drill.status(), ChatFormatting.YELLOW),
            gray(String.format(Locale.ROOT, "Dug: %,d blocks", drill.dug())), gray("Chests, machines and bedrock stay where they are")));
        boolean start = !now.running() || drill.isFinished();
        slots.setItem(GO, button(Goods.item(start ? "emerald_block" : "redstone_block"),
            start ? Compat.text("Start", ChatFormatting.GREEN) : Compat.text("Stop", ChatFormatting.RED),
            gray(start ? "Digs from right below it down to bedrock" : "It can go on later")));
        drawCommon();
    }
}
