package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** What the windows of the storage, the drill and the builder have in common. */
abstract class WorkMenu extends ButtonMenu {
    protected static final int NAME = 47;
    protected static final int STATUS = 49;
    protected static final int SWITCH = 51;

    protected final PowerGrid grid;
    protected final Device device;
    private int age;

    WorkMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device, String hint) {
        super(id, inventory, player, server, economy, gray(hint));
        this.grid = grid;
        this.device = device;
    }

    /** Called every tick while the window is open. */
    @Override
    public void broadcastChanges() {
        if (++age % 20 == 0 && exists()) {
            redraw();
        }
        super.broadcastChanges();
    }

    protected final boolean exists() {
        return grid.at(Compat.level(player), device.pos) == device;
    }

    protected final ServerLevel level() {
        return (ServerLevel) Compat.level(player);
    }

    @Override
    protected final void handle(int slot, boolean left, boolean shift) {
        if (!exists()) {
            fail("The machine is gone");
        } else if (slot == NAME && hasName()) {
            open(() -> Screens.openRename(player, server, grid, device));
        } else if (slot == SWITCH && hasName()) {
            grid.toggle(device);
        } else {
            press(slot, left, shift);
        }
    }

    /** Whether the page that is shown has the buttons for the name and the switch. */
    protected boolean hasName() {
        return true;
    }

    protected abstract void press(int slot, boolean left, boolean shift);

    protected final void drawCommon() {
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        if (hasName()) {
            slots.setItem(NAME, button(Items.NAME_TAG, Compat.text("Rename", ChatFormatting.AQUA), gray("Now called " + device.label())));
            slots.setItem(SWITCH, button(device.enabled ? Items.REDSTONE_TORCH : Items.LEVER,
                device.enabled ? Compat.text("Switched on", ChatFormatting.GREEN) : Compat.text("Switched off", ChatFormatting.RED), gray("Click to switch")));
        }
    }

    /** What the machine does and how its network is, with more lines after that. */
    protected final net.minecraft.world.item.ItemStack info(Component... more) {
        List<Component> lines = new ArrayList<>();
        for (String line : device.machine.description) {
            lines.add(gray(line));
        }
        lines.addAll(Arrays.asList(more));
        lines.addAll(Readout.lore(device));
        return Compat.icon(PowerItems.create(device.machine, 0), null, lines);
    }

    protected static ItemChoice choice(boolean chosen) {
        return new ItemChoice(chosen);
    }

    /** Makes the button of one of several settings. */
    protected record ItemChoice(boolean chosen) {
        net.minecraft.world.item.ItemStack of(net.minecraft.world.item.Item item, String name, String... lore) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(gray(line));
            }
            lines.add(chosen ? Compat.text("Selected", ChatFormatting.GREEN) : gray("Click to select"));
            return Compat.icon(new net.minecraft.world.item.ItemStack(chosen ? Goods.item("lime_stained_glass_pane") : item),
                Compat.text(name, chosen ? ChatFormatting.GREEN : ChatFormatting.AQUA), lines);
        }
    }
}
