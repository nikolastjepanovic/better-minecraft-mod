package betterminecraft.shop;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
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
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
//? if >=26.1 {
import net.minecraft.world.inventory.ContainerInput;
//?} else {
/*import net.minecraft.world.inventory.ClickType;
*///?}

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
        Screens.fillEmpty(slots, 0, Screens.SIZE);
    }

    //? if >=26.1 {
    @Override
    public void clicked(int slot, int button, ContainerInput type, Player who) {
        click(slot, button, type == ContainerInput.PICKUP, type == ContainerInput.QUICK_MOVE);
    }
    //?} elif >=1.17 {
    /*@Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        click(slot, button, type == ClickType.PICKUP, type == ClickType.QUICK_MOVE);
    }
    *///?} else {
    /*@Override
    public ItemStack clicked(int slot, int button, ClickType type, Player who) {
        click(slot, button, type == ClickType.PICKUP, type == ClickType.QUICK_MOVE);
        return ItemStack.EMPTY;
    }
    *///?}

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
        return Compat.text("Balance: " + Money.format(economy.balance(player.getUUID())), ChatFormatting.GOLD);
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
