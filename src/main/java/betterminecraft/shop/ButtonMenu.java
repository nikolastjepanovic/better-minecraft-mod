package betterminecraft.shop;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import java.io.IOException;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;

/** A window in which every slot is a button, including the player's own inventory. Nothing can be moved. */
abstract class ButtonMenu extends ChestMenu {
    protected final SimpleContainer slots;
    protected final ServerPlayer player;
    protected final MinecraftServer server;
    protected final Economy economy;
    /** Shown below the balance: what the last click did. */
    protected Component status;

    ButtonMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, Component status) {
        this(id, inventory, player, server, economy, status, new SimpleContainer(Screens.SIZE));
    }

    private ButtonMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy,
            Component status, SimpleContainer slots) {
        super(MenuType.GENERIC_9x6, id, inventory, slots, 6);
        this.slots = slots;
        this.player = player;
        this.server = server;
        this.economy = economy;
        this.status = status;
    }

    /** A left or right click, with or without Shift. */
    protected abstract void handle(int slot, boolean left, boolean shift);

    /** Fills {@link #slots}, which are empty at this point. */
    protected abstract void draw();

    protected final void redraw() {
        slots.clearContent();
        draw();
        Screens.fillEmpty(slots, firstFilled(), Screens.SIZE);
        for (int slot = 0; slot < Screens.SIZE; slot++) {
            if (isCovered(slot)) {
                slots.setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }

    /** Whether something is drawn over this slot. */
    protected boolean isCovered(int slot) {
        return false;
    }

    /** The slots before this one stay empty where there is no button. */
    protected int firstFilled() {
        return 0;
    }

    @Override
    public void clicked(int slot, int button, ContainerInput type, Player who) {
        click(slot, button, type == ContainerInput.PICKUP, type == ContainerInput.QUICK_MOVE);
    }

    private void click(int slot, int button, boolean plain, boolean shift) {
        if (slot >= 0 && slot < getItems().size() && (plain || shift)) {
            handle(slot, button == 0, shift);
        }
        // The new window has its own sync if a click opened one.
        if (player.containerMenu == this) {
            redraw();
            Compat.resync(this, player);
        }
    }

    protected interface Window {
        void open() throws IOException;
    }

    protected final void open(Window window) {
        Compat.openAfterClick(server, () -> {
            try {
                window.open();
            } catch (IOException e) {
                BetterMinecraftMod.LOGGER.error("Could not open a window", e);
            }
        });
    }

    protected final Component balance() {
        return Screens.balance(economy, player);
    }

    protected final void succeed(Component message) {
        status = message;
        Compat.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1);
    }

    protected final void fail(String message) {
        status = Compat.text(message, ChatFormatting.RED);
        Compat.playSound(player, SoundEvents.VILLAGER_NO, 1);
    }
}
