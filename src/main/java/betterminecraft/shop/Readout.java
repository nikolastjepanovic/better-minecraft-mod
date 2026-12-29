package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.economy.Money;
import betterminecraft.power.Device;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * What a machine and all others of its kind in its network do. The client draws it into the window, see MachineReadout.
 * Every line starts with a letter for its color: g is good, r is bad, y is important, w is normal, and % is a bar.
 */
public final class Readout {
    /** The slot whose icon carries the text. */
    public static final int SLOT = 4;
    /** Then follows the first row it covers. */
    public static final String PANEL = "panel:";
    /** Two short texts at both sides of the icon. */
    public static final String SIDES = "sides:";

    private Readout() {
    }

    private static String energy(long amount) {
        return PowerItems.format(amount);
    }

    static List<String> lines(Device device) {
        Machine machine = device.machine;
        Device.Group all = device.network == null ? null : device.network.groups.get(machine);
        List<String> lines = new ArrayList<>();
        if (all == null) {
            lines.add("wStarting...");
            return lines;
        }
        boolean alone = all.count == 1;
        lines.add("y" + (alone ? "The only " + machine.title + " here" : all.count + " x " + machine.title + " connected"));
        if (machine.keepsEnergy()) {
            if (alone) {
                lines.add("gHolds " + energy(all.stored) + " of " + energy(all.capacity));
                lines.add("%" + (all.capacity == 0 ? 0 : all.stored * 1000 / all.capacity));
            } else {
                lines.add("gTogether: " + energy(all.stored) + " of " + energy(all.capacity));
                lines.add("wThis one: " + energy(device.energy) + " of " + energy(machine.capacity));
            }
            if (machine.isBattery()) {
                long gain = device.network.gain;
                lines.add(gain > 0 ? "gFilling up: " + energy(gain) + " per second" : gain < 0 ? "rEmptying: " + energy(-gain) + " per second"
                    : all.stored == all.capacity ? "gFull" : "wNothing flows in or out");
            }
        } else if (machine != Machine.HUB && machine != Machine.RELAY && machine != Machine.SCREEN) {
            boolean makes = machine.isPlant() || all.made > 0;
            String does = machine == Machine.SELLER ? "sells " : makes ? "makes " : "uses ";
            if (!alone) {
                lines.add("gTogether: " + does + energy(makes ? all.made : all.used) + " per second" + earned(machine, all.used));
            }
            lines.add((alone ? "g" : "w") + "This one: " + does + energy(makes ? device.made : device.spent) + " per second" + earned(machine, device.spent));
            if (machine.isPlant()) {
                Device.Group sellers = device.network.groups.get(Machine.SELLER);
                lines.add(sellers == null ? "wNot sold: a Grid Exporter earns money with it"
                    : sellers.used == 0 && device.network.stored < device.network.capacity ? "wFills the batteries first, then it is sold"
                    : earns(device.network, machine, all, sellers));
            }
        }
        String state = PowerGrid.state(device);
        if (!state.isEmpty()) {
            lines.add(state);
        }
        return lines;
    }

    /** What this kind earns, and what everything together earns if that is something else. */
    private static String earns(Device.Network network, Machine machine, Device.Group kind, Device.Group sellers) {
        String own = Money.format(PowerGrid.saleCents(network.soldBy(machine)));
        String all = Money.format(PowerGrid.saleCents(sellers.used));
        return kind.made == 0 ? "wWhole network: " + all + " per second"
            : "y" + (kind.count == 1 ? "It earns " : "These " + kind.count + " earn ") + own + " per second"
                + (own.equals(all) ? "" : "\nwWhole network: " + all + " per second");
    }

    /** Such as 3 h 12 min. */
    static String time(long seconds) {
        return seconds < 60 ? seconds + " s" : seconds < 3600 ? seconds / 60 + " min" : seconds / 3600 + " h " + seconds % 3600 / 60 + " min";
    }

    private static String earned(Machine machine, long energy) {
        return machine == Machine.SELLER ? " for " + Money.format(PowerGrid.saleCents(energy)) : "";
    }

    /** For the description of the icon. */
    static List<Component> lore(Device device) {
        List<Component> lore = new ArrayList<>();
        for (String line : lines(device)) {
            if (line.charAt(0) != '%') {
                lore.add(Compat.text(line.substring(1), switch (line.charAt(0)) {
                    case 'g' -> ChatFormatting.GREEN;
                    case 'r' -> ChatFormatting.RED;
                    case 'y' -> ChatFormatting.GOLD;
                    default -> ChatFormatting.WHITE;
                }));
            }
        }
        return lore;
    }

    /** @param row the first of the rows down to the fifth that are free, or 0 if there is only room beside the icon */
    static ItemStack mark(ItemStack icon, Device device, int row) {
        if (row > 0) {
            Compat.setMark(icon, PANEL + row + String.join("\n", lines(device)));
            return icon;
        }
        Device.Group all = device.network == null ? null : device.network.groups.get(device.machine);
        if (all == null) {
            return icon;
        }
        boolean stores = device.machine.keepsEnergy();
        String left = "";
        String right = "\n";
        if (device.machine == Machine.SCREEN) { // it is about everything
            left = "wAll make\ng" + energy(device.network.produced) + "/s";
            right = "wAll use\ny" + energy(device.network.used) + "/s";
        } else {
            right = all.count == 1 ? "wThe only one" : "y" + all.count + " connected";
            if (device.machine != Machine.HUB) {
                left = "wThis one\ng" + (stores ? energy(device.energy) : energy(device.spent) + "/s");
                right += all.count == 1 ? "" : "\ng" + (stores ? energy(all.stored) : energy(all.used) + "/s");
            }
        }
        Compat.setMark(icon, SIDES + left + "\t" + right);
        return icon;
    }
}
