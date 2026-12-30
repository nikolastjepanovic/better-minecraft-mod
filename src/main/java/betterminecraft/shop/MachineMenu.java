package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.Device;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import betterminecraft.power.Teleporter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The window of a placed machine. Shows what it does and changes along with it. */
final class MachineMenu extends ButtonMenu {
    private static final int INFO = 4;
    private static final int FILL = 20;
    private static final int MODE = 22;
    private static final int EMPTY = 24;
    private static final int INPUT = 9;
    private static final int OUTPUT = 27;
    private static final int GO = 40;
    private static final int NAME = 47;
    private static final int STATUS = 49;
    private static final int SWITCH = 51;
    private static final int BEFORE = 45;
    private static final int ALL_FUEL = 45;
    private static final int NEXT = 53;
    private static final int EXPERIENCE = 53;
    private static final int PAGE = 36;
    private static final int[] STEPS = {-100_000, -10_000, -1000, -100, 0, 100, 1000, 10_000, 100_000};

    private final PowerGrid grid;
    private final Device device;
    private final Machine machine;
    /** The machines shown in the window of a hub or link. */
    private List<Device> shown = new ArrayList<>();
    private int age;
    private int page;

    MachineMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device) {
        super(id, inventory, player, server, economy, gray(""));
        this.grid = grid;
        this.device = device;
        this.machine = device.machine;
        if (machine.keepsFuel()) {
            status = gray("Click coal in your inventory to put it in");
        } else if (machine.burnsFuel()) {
            status = gray("Click " + (machine == Machine.REACTOR ? "Uranium Rods" : "plants")
                + " in your inventory, or put a chest beside it");
        } else if (machine == Machine.CHARGER) {
            status = gray("Click a battery in your inventory to put it into the chest");
        } else if (machine == Machine.FURNACE) {
            status = gray("Click items in your inventory to add them");
        } else if (machine == Machine.MINER) {
            status = gray("Choose what to mine");
        } else if (machine == Machine.FARM) {
            status = gray("Click seeds in your inventory to add them");
        } else if (machine == Machine.LINK) {
            status = gray("Click the machine to power");
        } else if (machine == Machine.HUB || machine == Machine.SCREEN) {
            status = gray("Click a machine to switch it on or off");
        }
        redraw();
    }

    /** Called every tick while the window is open. */
    @Override
    public void broadcastChanges() {
        if (++age % 20 == 0) {
            redraw();
        }
        super.broadcastChanges();
    }

    private boolean exists() {
        return grid.at(Compat.level(player), device.pos) == device;
    }

    // --- clicks

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (!exists()) {
            fail("The machine is gone");
        } else if (slot >= Screens.SIZE) {
            if (grid.insert(device, getItems().get(slot))) {
                Compat.inventory(player).setChanged();
                succeed(Compat.text("Added", ChatFormatting.GREEN));
            }
        } else if (machine.keepsFuel() && slot == ALL_FUEL) {
            putAllFuel();
        } else if (machine.keepsFuel() && slot >= INPUT && slot < INPUT + Machine.FUEL_STACKS) {
            takeFuel(slot - INPUT);
        } else if (slot == NAME) {
            open(() -> Screens.openRename(player, server, grid, device));
        } else if (slot == SWITCH && machine.hasSwitch()) {
            grid.toggle(device);
        } else if (listsMachines() && slot >= INPUT && slot < INPUT + shown.size()) {
            if (machine == Machine.LINK && left) {
                grid.link(device, shown.get(slot - INPUT));
            } else if (shown.get(slot - INPUT).machine.hasSwitch()) {
                grid.toggle(shown.get(slot - INPUT));
            }
        } else if (machine == Machine.SCREEN && (slot == BEFORE || slot == NEXT)) {
            page += slot == NEXT ? 1 : -1;
        } else if (machine == Machine.CHARGER && slot == MODE) {
            grid.choose(device, device.choice.equals("empty") ? "" : "empty");
        } else if (machine == Machine.TELEPORTER && slot >= 9 && slot < 27) {
            int x = targetX() + (slot < 18 ? STEPS[slot - 9] : 0);
            int z = targetZ() + (slot < 18 ? 0 : STEPS[slot - 18]);
            grid.choose(device, limit(x) + "," + limit(z));
        } else if (machine == Machine.TELEPORTER && slot == GO) {
            String problem = Teleporter.send(grid, device, player, targetX(), targetZ());
            if (problem != null) {
                fail(problem);
            } else {
                player.closeContainer();
            }
        } else if (machine == Machine.SELLER && slot == MODE) {
            grid.choose(device, device.choice.equals("all") ? "" : "all");
        } else if (machine == Machine.FURNACE && slot == EXPERIENCE) {
            if (grid.collectExperience(device, player)) {
                succeed(Compat.text("Experience collected", ChatFormatting.GREEN));
            } else {
                fail("No experience yet");
            }
        } else if (slot == FILL && machine.isBattery()) {
            portable(true);
        } else if (slot == emptySlot()) {
            portable(false);
        } else if (machine == Machine.MINER && slot >= INPUT && slot < INPUT + PowerGrid.ores().size()) {
            grid.choose(device, PowerGrid.ores().get(slot - INPUT));
        } else if ((machine == Machine.MINER || machine == Machine.FURNACE || machine == Machine.FARM) && slot >= OUTPUT && slot < 45) {
            take(slot - OUTPUT);
        }
    }

    /** Where the display starts, or 0 if this window needs all of its rows. */
    private int freeRow() {
        return listsMachines() || machine == Machine.TELEPORTER || machine == Machine.MINER || machine == Machine.FURNACE || machine == Machine.FARM
            || machine == Machine.RADAR ? 0 : machine.isBattery() || machine == Machine.SELLER || machine == Machine.CHARGER
            || machine.keepsFuel() ? 3 : 1;
    }

    @Override
    protected boolean isCovered(int slot) {
        int row = freeRow();
        return row > 0 ? slot >= row * 9 && slot < 45 : slot < 9 && slot != INFO;
    }

    private boolean listsMachines() {
        return machine == Machine.HUB || machine == Machine.LINK || machine == Machine.SCREEN;
    }

    /** Where the button for emptying portable batteries is, or -1. */
    private int emptySlot() {
        return machine.isBattery() || machine == Machine.SELLER ? EMPTY : machine == Machine.TELEPORTER ? EMPTY + 9 : machine == Machine.LINK ? 46 : -1;
    }

    private static int limit(int coordinate) {
        return Math.max(-29_000_000, Math.min(29_000_000, coordinate));
    }

    private int targetX() {
        return target()[0];
    }

    private int targetZ() {
        return target()[1];
    }

    /** Where a teleporter goes, x and z. Its own place if nothing is chosen, or if a damaged save file has made it impossible. */
    private int[] target() {
        String[] parts = device.choice.split(",");
        try {
            if (parts.length == 2) {
                return new int[] {limit(Integer.parseInt(parts[0])), limit(Integer.parseInt(parts[1]))};
            }
        } catch (NumberFormatException e) {
            // begins anew
        }
        return new int[] {device.pos.getX(), device.pos.getZ()};
    }

    /** What every slot for fuel shows, one stack each. */
    private List<ItemStack> fuel() {
        List<ItemStack> stacks = new ArrayList<>();
        device.in.forEach((name, count) -> {
            for (int left = count; left > 0; left -= 64) {
                stacks.add(new ItemStack(Goods.item(name), Math.min(64, left)));
            }
        });
        return stacks;
    }

    private void takeFuel(int index) {
        List<ItemStack> stacks = fuel();
        if (index >= stacks.size()) {
            return;
        }
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
            return;
        }
        Compat.give(player, grid.takeFuel(device, Compat.id(stacks.get(index).getItem()).replace("minecraft:", "")));
        succeed(Compat.text("Taken", ChatFormatting.GREEN));
    }

    private void putAllFuel() {
        Inventory inventory = Compat.inventory(player);
        int before = 0;
        int after = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                before += stack.getCount();
                grid.insert(device, stack);
                after += stack.getCount();
            }
        }
        inventory.setChanged();
        if (before == after) {
            fail(fuel().size() >= Machine.FUEL_STACKS ? "It is full" : "You have no coal");
        } else {
            succeed(Compat.text("Added " + (before - after), ChatFormatting.GREEN));
        }
    }

    private void take(int index) {
        List<String> names = new ArrayList<>(device.out.keySet());
        if (index >= names.size()) {
            return;
        }
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
            return;
        }
        Compat.give(player, grid.take(device, names.get(index)));
        grid.collectExperience(device, player);
        succeed(Compat.text("Taken", ChatFormatting.GREEN));
    }

    /** Moves energy between this machine and the portable batteries in the inventory. */
    /** Exporters and teleporters only keep energy for themselves. */
    private long give(long wanted) {
        long amount = -Math.min(-wanted, machine == Machine.SELLER ? Long.MAX_VALUE : machine.capacity - device.energy);
        device.energy -= amount;
        return amount;
    }

    private void portable(boolean fill) {
        long moved = 0;
        Inventory inventory = Compat.inventory(player);
        for (int i = 0; i < 40; i++) { // with what the player wears
            ItemStack stack = inventory.getItem(i);
            if (fill ? PowerItems.capacity(stack) > 0 : PowerItems.isPortable(stack)) {
                long wanted = fill ? PowerItems.missing(stack) : -PowerItems.energy(stack);
                long amount = machine.isBattery() ? grid.draw(device, wanted) : give(wanted);
                if (amount != 0) {
                    PowerItems.add(stack, amount);
                    inventory.setChanged();
                    moved += Math.abs(amount);
                }
            }
        }
        if (moved == 0) {
            fail(fill ? "Nothing to charge, or nothing stored here" : "No charged portable battery, or no room here");
        } else {
            succeed(Compat.text("Moved " + PowerItems.format(moved), ChatFormatting.GREEN));
        }
    }

    // --- drawing

    @Override
    protected void draw() {
        slots.setItem(INFO, Readout.mark(Compat.icon(PowerItems.create(machine, 0), null, info()), device, freeRow()));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        if (machine.isBattery()) {
            slots.setItem(FILL, Compat.icon(PowerItems.createPortable(0), Compat.text("Charge your items", ChatFormatting.AQUA),
                List.of(gray("Portable batteries, weapons and the power suit"), gray("Takes from all connected batteries"))));
        }
        slots.setItem(NAME, button(Items.NAME_TAG, Compat.text("Rename", ChatFormatting.AQUA), gray("Now called " + device.label())));
        if (machine.hasSwitch()) {
            slots.setItem(SWITCH, button(device.enabled ? Items.REDSTONE_TORCH : Items.LEVER, power(device), gray("Click to switch")));
        }
        if (machine == Machine.FURNACE) {
            slots.setItem(EXPERIENCE, button(Items.EXPERIENCE_BOTTLE,
                Compat.text(String.format(java.util.Locale.ROOT, "Experience: %,.1f", device.experience / 1000.0), ChatFormatting.GREEN),
                gray("The same as in a furnace. Click to collect")));
        }
        if (machine.keepsFuel()) {
            List<ItemStack> fuel = fuel();
            for (int i = 0; i < Math.min(Machine.FUEL_STACKS, fuel.size()); i++) {
                slots.setItem(INPUT + i, Compat.icon(fuel.get(i), null, java.util.Collections.singletonList(gray("Click to take"))));
            }
            slots.setItem(ALL_FUEL, button(Items.HOPPER, Compat.text("Put in all your coal", ChatFormatting.AQUA), gray("Also charcoal and coal blocks")));
        }
        if (listsMachines()) {
            drawMachines();
        }
        if (emptySlot() >= 0) {
            slots.setItem(emptySlot(), Compat.icon(PowerItems.createPortable(0),
                Compat.text("Empty portable batteries", ChatFormatting.AQUA), java.util.Collections.singletonList(gray("Puts their energy in here"))));
        }
        if (machine == Machine.CHARGER) {
            boolean empty = device.choice.equals("empty");
            slots.setItem(MODE, button(empty ? Items.REDSTONE : Items.GLOWSTONE_DUST,
                Compat.text(empty ? "Emptying portable batteries into the network" : "Charging what is in the chests", ChatFormatting.GREEN), gray("Click to change")));
        } else if (machine == Machine.RADAR) {
            for (int i = 0; i < Math.min(PAGE, device.signals.size()); i++) {
                slots.setItem(INPUT + i, button(Items.ZOMBIE_HEAD, Compat.text(device.signals.get(i), ChatFormatting.YELLOW)));
            }
        }
        if (machine == Machine.SELLER) {
            boolean all = device.choice.equals("all");
            slots.setItem(MODE, button(all ? Items.EMERALD_BLOCK : Items.EMERALD, Compat.text(all ? "Selling everything" : "Selling the surplus", ChatFormatting.GREEN),
                gray(all ? "Also empties your batteries" : "Only what does not fit into your batteries"), gray("Click to change")));
        } else if (machine == Machine.TELEPORTER) {
            drawTeleporter();
        } else if (machine == Machine.MINER) {
            drawOres();
        } else if (machine == Machine.FURNACE || machine == Machine.FARM) {
            drawItems(INPUT, 18, device.in, machine == Machine.FARM ? "For empty farmland" : "Waiting");
        }
        if (machine == Machine.MINER || machine == Machine.FURNACE || machine == Machine.FARM) {
            drawItems(OUTPUT, 18, device.out, "Click to take");
        }
    }

    private List<Component> info() {
        List<Component> lines = new ArrayList<>();
        for (String line : machine.description) {
            lines.add(gray(line));
        }
        if (machine.burnsFuel() || machine == Machine.LIGHTNING) {
            lines.add(Compat.text("Fuel for " + PowerItems.format(device.allFuel()) + (machine.keepsFuel() ? ", lasts " + Readout.time(device.allFuel() / Machine.GENERATOR_POWER) : ""),
                ChatFormatting.GREEN));
        }
        if (machine == Machine.REACTOR) {
            lines.add(Compat.text("Heat: " + device.heat + "%", device.heat == 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        if (machine == Machine.SELLER) {
            Economy.Quote quote = economy.quote(Compat.now(server));
            lines.add(Compat.text("Price: " + Money.format(quote.add(PowerGrid.ENERGY, 1000, 1)) + " for 1,000 E", ChatFormatting.GOLD));
        }
        lines.addAll(Readout.lore(device));
        Device.Network network = device.network;
        if (network != null && machine == Machine.SCREEN) { // the only one that is about everything
            lines.add(gray("Produced: " + PowerItems.format(network.produced) + " per second"));
            lines.add(gray("Used: " + PowerItems.format(network.used) + " per second"));
            lines.add(gray("Batteries: " + PowerItems.format(network.stored) + " of " + PowerItems.format(network.capacity)));
            long gain = network.produced - network.used;
            if (gain != 0 && (gain < 0 ? network.stored > 0 : network.stored < network.capacity)) {
                long seconds = gain < 0 ? network.stored / -gain : (network.capacity - network.stored) / gain;
                lines.add(Compat.text((gain < 0 ? "Empty in " : "Full in ") + (seconds < 3600 ? seconds / 60 + 1 + " minutes" : seconds / 3600 + " hours"),
                    gain < 0 ? ChatFormatting.RED : ChatFormatting.GREEN));
            }
        }
        return lines;
    }

    private static Component power(Device device) {
        return device.enabled ? Compat.text("Switched on", ChatFormatting.GREEN) : Compat.text("Switched off", ChatFormatting.RED);
    }

    private void drawMachines() {
        if (machine == Machine.SCREEN) {
            shown = device.network == null ? new ArrayList<>() : new ArrayList<>(device.network.machines);
            shown.remove(device);
            shown.sort(java.util.Comparator.comparing((Device d) -> d.machine).thenComparing(d -> d.pos));
            page = Math.max(0, Math.min(page, (shown.size() - 1) / PAGE));
            if (page > 0) {
                slots.setItem(BEFORE, button(Items.ARROW, Compat.text("Previous page", ChatFormatting.AQUA)));
            }
            if (shown.size() > (page + 1) * PAGE) {
                slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next page", ChatFormatting.AQUA)));
            }
            shown = shown.subList(page * PAGE, shown.size());
        } else {
            shown = grid.around(Compat.level(player), device);
        }
        shown = shown.subList(0, Math.min(PAGE, shown.size()));
        for (int i = 0; i < shown.size(); i++) {
            Device other = shown.get(i);
            List<Component> lore = new ArrayList<>();
            lore.add(gray(other.machine.title + " at " + other.pos.getX() + ", " + other.pos.getY() + ", " + other.pos.getZ()
                + (other.isIn(Compat.level(player)) ? "" : " in " + other.dimension())));
            if (other.machine.hasSwitch()) {
                lore.add(power(other));
            }
            lore.add(other.isActive() ? Compat.text("Working", ChatFormatting.GREEN) : gray("Not working"));
            boolean linked = machine == Machine.LINK && device.isLinkedTo(other);
            if (machine == Machine.LINK) {
                lore.add(linked ? Compat.text("Powered by this link", ChatFormatting.GOLD) : gray("Click to power this one"));
                lore.add(gray("Right-click to switch it on or off"));
            } else if (other.machine.hasSwitch()) {
                lore.add(gray("Click to switch"));
            }
            slots.setItem(INPUT + i, Compat.icon(other.enabled ? PowerItems.create(other.machine, 0) : new ItemStack(Items.BARRIER),
                Compat.text((linked ? "> " : "") + other.label(), linked ? ChatFormatting.GOLD : ChatFormatting.WHITE), lore));
        }
    }

    private void drawTeleporter() {
        for (int i = 0; i < STEPS.length; i++) {
            slots.setItem(9 + i, step("X", targetX(), STEPS[i]));
            slots.setItem(18 + i, step("Z", targetZ(), STEPS[i]));
        }
        long cost = Teleporter.cost(device, targetX(), targetZ());
        slots.setItem(GO, button(Items.ENDER_PEARL, Compat.text("Teleport to " + targetX() + ", " + targetZ(), ChatFormatting.GREEN),
            Compat.text("Uses " + PowerItems.format(cost), device.energy >= cost ? ChatFormatting.GOLD : ChatFormatting.RED),
            gray("Or type /teleporter <x> <z> next to it")));
    }

    private static ItemStack step(String axis, int value, int step) {
        return step == 0 ? button(Items.COMPASS, Compat.text(axis + ": " + value, ChatFormatting.YELLOW))
            : button(Goods.item(step < 0 ? "redstone" : "emerald"), Compat.text(axis + " " + String.format(java.util.Locale.ROOT, "%+,d", step), ChatFormatting.AQUA));
    }

    private void drawOres() {
        List<String> ores = PowerGrid.ores();
        for (int i = 0; i < ores.size(); i++) {
            boolean chosen = device.choice.equals(ores.get(i));
            Item item = Goods.item(ores.get(i));
            slots.setItem(INPUT + i, Compat.icon(new ItemStack(item), null, java.util.Arrays.asList(
                gray("About " + String.format(java.util.Locale.ROOT, "%,.0f", PowerGrid.perHour(ores.get(i))) + " per hour"),
                chosen ? Compat.text("Selected", ChatFormatting.GREEN) : gray("Click to select"))));
        }
    }

    private void drawItems(int first, int size, Map<String, Integer> items, String hint) {
        int slot = first;
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            Item item = Goods.item(e.getKey());
            if (item != null && slot < first + size) {
                ItemStack stack = new ItemStack(item);
                stack.setCount(Math.min(e.getValue(), stack.getMaxStackSize()));
                slots.setItem(slot, Compat.icon(stack, null, java.util.Arrays.asList(gray("Amount: " + e.getValue()), gray(hint))));
            }
            slot++;
        }
    }
}
