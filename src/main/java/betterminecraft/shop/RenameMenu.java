package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import java.util.Collections;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=26.1 {
import net.minecraft.world.inventory.ContainerInput;
//?} else {
/*import net.minecraft.world.inventory.ClickType;
*///?}

/** Uses the text field of an anvil to name a machine. Costs nothing and takes no items. */
final class RenameMenu extends AnvilMenu {
    private static final int RESULT = 2;

    private final ServerPlayer player;
    private final MinecraftServer server;
    private final PowerGrid grid;
    private final Device device;
    private String text;

    RenameMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, PowerGrid grid, Device device) {
        super(id, inventory, ContainerLevelAccess.NULL);
        this.player = player;
        this.server = server;
        this.grid = grid;
        this.device = device;
        this.text = device.label();
        getSlot(0).set(Compat.icon(new ItemStack(Items.NAME_TAG), Compat.text(text), Collections.emptyList()));
        createResult();
    }

    /** Called for every letter the player types. */
    //? if >=1.20 {
    @Override
    public boolean setItemName(String name) {
        text = name;
        createResult();
        return true;
    }
    //?} else {
    /*@Override
    public void setItemName(String name) {
        text = name;
        createResult();
    }
    *///?}

    @Override
    public void createResult() {
        if (text != null) { // null while the constructor of the anvil runs
            getSlot(RESULT).set(Compat.icon(new ItemStack(Items.NAME_TAG),
                Compat.text(text.trim().isEmpty() ? device.machine.title : text, ChatFormatting.GREEN),
                Collections.singletonList(Screens.gray("Click to save this name"))));
            broadcastChanges();
        }
    }

    //? if >=26.1 {
    @Override
    public void clicked(int slot, int button, ContainerInput type, Player who) {
        click(slot);
    }
    //?} elif >=1.17 {
    /*@Override
    public void clicked(int slot, int button, ClickType type, Player who) {
        click(slot);
    }
    *///?} else {
    /*@Override
    public ItemStack clicked(int slot, int button, ClickType type, Player who) {
        click(slot);
        return ItemStack.EMPTY;
    }
    *///?}

    private void click(int slot) {
        if (slot == RESULT) {
            grid.rename(device, text);
            Compat.openAfterClick(server, () -> Screens.openMachine(player, server, grid, device));
        }
        Compat.resync(this, player);
    }

    @Override
    public boolean stillValid(Player who) {
        return true;
    }

    /** The name tags are only pictures, so they must not end up in the inventory. */
    @Override
    public void removed(Player who) {
        text = null;
        for (int i = 0; i <= RESULT; i++) {
            getSlot(i).set(ItemStack.EMPTY);
        }
        super.removed(who);
    }
}
