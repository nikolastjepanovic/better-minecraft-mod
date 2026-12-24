package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.Drone;
import betterminecraft.power.EnergyWeapon;
import betterminecraft.power.Machine;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import betterminecraft.power.Repulsor;
import betterminecraft.power.SuitPiece;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Vehicles;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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

/** The electricity page of the shop: sells parts and blueprints, and builds machines from materials. */
final class BlueprintMenu extends ButtonMenu {
    private static final int HELICOPTER = 7;
    private static final int BOAT = 8;
    private static final int PORTABLE = 12;
    private static final int ROD = 26;
    private static final int RAYGUN = 42;
    private static final int STUNNER = 43;
    private static final int ARROWS = 44;
    private static final int BACK = 45;
    private static final int DRONE = 47;
    private static final int STATUS = 49;
    private static final int SUIT = 50;
    private static final Map<Integer, Machine> OFFERS = new LinkedHashMap<>();

    static {
        row(0, Machine.STREET_LIGHT, Machine.DOUBLE_STREET_LIGHT, Machine.PARK_LIGHT);
        row(9, Machine.CONDUIT, Machine.LAMP, Machine.FENCE);
        row(13, Machine.LINK, Machine.HUB, Machine.RELAY, Machine.SELLER, Machine.SCREEN);
        row(18, Machine.GENERATOR, Machine.BIOREACTOR, Machine.SOLAR, Machine.WIND, Machine.WATER, Machine.GEOTHERMAL, Machine.LIGHTNING, Machine.REACTOR);
        row(27, Machine.SMALL_BATTERY, Machine.MEDIUM_BATTERY, Machine.LARGE_BATTERY, Machine.VAULT, Machine.CHARGER,
            Machine.FURNACE, Machine.MINER, Machine.FARM, Machine.MAGNET);
        row(36, Machine.REPAIR, Machine.ELEVATOR, Machine.TELEPORTER, Machine.TURRET, Machine.SHIELD, Machine.RADAR);
    }

    private static void row(int slot, Machine... machines) {
        for (Machine machine : machines) {
            OFFERS.put(slot++, machine);
        }
    }

    private final PowerGrid grid;

    BlueprintMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid) {
        super(id, inventory, player, server, economy, gray("A blueprint is bought once, then you build from materials"));
        this.grid = grid;
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, null));
        } else if (slot == PORTABLE) {
            buy(PowerItems.createPortable(0), Machine.PORTABLE_CENTS);
        } else if (slot == HELICOPTER || slot == BOAT) {
            ElectricVehicle.Kind kind = slot == BOAT ? ElectricVehicle.Kind.BOAT : ElectricVehicle.Kind.HELICOPTER;
            buy(Vehicles.create(kind, 0), kind.cents);
        } else if (slot == DRONE) {
            buy(PowerItems.createDrone(0), Drone.CENTS);
        } else if (slot == RAYGUN || slot == STUNNER) {
            EnergyWeapon.Kind kind = slot == RAYGUN ? EnergyWeapon.Kind.RAYGUN : EnergyWeapon.Kind.STUNNER;
            buy(PowerItems.create(kind, 0), kind.cents);
        } else if (slot == ARROWS) {
            buy(Compat.electricArrows(16), 16 * Machine.ELECTRIC_ARROW_CENTS);
        } else if (slot == ROD) {
            int count = shift ? 16 : 1;
            buy(new ItemStack(PowerItems.uraniumRod(), count), count * Machine.ROD_CENTS);
        } else if (slot >= SUIT && slot < Screens.SIZE) {
            SuitPiece.Kind kind = SuitPiece.Kind.values()[slot - SUIT];
            buy(PowerItems.create(kind, 0), kind.cents);
        } else if (OFFERS.containsKey(slot)) {
            Machine machine = OFFERS.get(slot);
            if (!machine.needsBlueprint()) {
                ItemStack stack = PowerItems.create(machine, 0);
                stack.setCount(shift ? 16 : 1);
                buy(stack, machine.cents * stack.getCount());
            } else if (grid.hasBlueprint(player.getUUID(), machine)) {
                build(machine);
            } else if (!economy.pay(player.getUUID(), machine.cents, "Blueprint: " + machine.title, "paper")) {
                fail("You need " + Money.format(machine.cents) + " for this");
            } else {
                grid.addBlueprint(player.getUUID(), machine);
                succeed(Compat.text("You can now build: " + machine.title, ChatFormatting.GREEN));
            }
        }
    }

    private void buy(ItemStack stack, long cents) {
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
        } else if (!economy.pay(player.getUUID(), cents, stack.getCount(), "Bought # x " + stack.getHoverName().getString(), "redstone")) {
            fail("You need " + Money.format(cents) + " for this");
        } else {
            succeed(Compat.text("Bought for " + Money.format(cents), ChatFormatting.GREEN));
            Compat.give(player, stack);
        }
    }

    private void build(Machine machine) {
        for (Map.Entry<String, Integer> e : machine.materials.entrySet()) {
            if (owned(Goods.item(e.getKey())) < e.getValue()) {
                fail("Not enough materials");
                return;
            }
        }
        if (Compat.inventory(player).getFreeSlot() < 0) {
            fail("Not enough room in your inventory");
            return;
        }
        machine.materials.forEach((name, count) -> {
            Item item = Goods.item(name);
            int left = count;
            for (int i = 0; i < 36 && left > 0; i++) {
                ItemStack stack = Compat.inventory(player).getItem(i);
                if (stack.getItem() == item && Goods.isPlain(stack)) {
                    int taken = Math.min(left, stack.getCount());
                    stack.shrink(taken);
                    left -= taken;
                }
            }
        });
        Compat.inventory(player).setChanged();
        Compat.give(player, PowerItems.create(machine, 0));
        succeed(Compat.text("Built: " + machine.title, ChatFormatting.GREEN));
    }

    private int owned(Item item) {
        int count = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = Compat.inventory(player).getItem(i);
            if (stack.getItem() == item && Goods.isPlain(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    @Override
    protected void draw() {
        slots.setItem(4, button(Items.PAPER, Compat.text("Getting started", ChatFormatting.YELLOW),
            gray("1. A generator or solar panel makes electricity"), gray("2. Power Conduits carry it, or place blocks side by side"),
            gray("3. A Grid Exporter sells it, everything else uses it"), gray("Networks with a power source keep working while you are away")));
        OFFERS.forEach((slot, machine) -> slots.setItem(slot, offer(machine)));
        slots.setItem(PORTABLE, Compat.icon(PowerItems.createPortable(0), null, java.util.Arrays.asList(
            gray("Carries " + PowerItems.format(Machine.PORTABLE_CAPACITY) + " in your inventory"),
            gray("Fill and empty it in the window of a battery"),
            Compat.text("Price: " + Money.format(Machine.PORTABLE_CENTS), ChatFormatting.GOLD))));
        slots.setItem(DRONE, Compat.icon(PowerItems.createDrone(0), null, java.util.Arrays.asList(
            gray("Right-click to fly as the drone, while your"), gray("body stays behind with the controller"),
            gray("Holds " + PowerItems.format(Drone.CAPACITY) + ", enough for " + Drone.CAPACITY / Drone.USE / 60 + " minutes"),
            gray("Charge it in the window of a battery, or sneak and"), gray("right-click to put your portable batteries in"),
            Compat.text("Price: " + Money.format(Drone.CENTS), ChatFormatting.GOLD))));
        slots.setItem(HELICOPTER, vehicle(ElectricVehicle.Kind.HELICOPTER, "Flies with a pilot and a passenger"));
        slots.setItem(BOAT, vehicle(ElectricVehicle.Kind.BOAT, "Twice as fast as other boats, for two"));
        slots.setItem(RAYGUN, weapon(EnergyWeapon.Kind.RAYGUN, "Hits what you look at, up to " + EnergyWeapon.Kind.RAYGUN.range + " blocks away"));
        slots.setItem(STUNNER, weapon(EnergyWeapon.Kind.STUNNER, "Freezes what you look at for five seconds"));
        slots.setItem(ARROWS, Compat.icon(Compat.electricArrows(16), Compat.text("16 Electric Arrows", ChatFormatting.GREEN), java.util.Arrays.asList(
            gray("Stun what they hit for five seconds"), gray("For any bow or crossbow"),
            Compat.text("Price: " + Money.format(16 * Machine.ELECTRIC_ARROW_CENTS), ChatFormatting.GOLD))));
        slots.setItem(ROD, Compat.icon(new ItemStack(PowerItems.uraniumRod()), null, java.util.Arrays.asList(
            gray("Fuel for a Nuclear Reactor: " + PowerItems.format(Machine.ROD_ENERGY)),
            Compat.text("Price: " + Money.format(Machine.ROD_CENTS), ChatFormatting.GOLD),
            Compat.text("Shift-click: buy 16", ChatFormatting.DARK_GRAY))));
        for (SuitPiece.Kind kind : SuitPiece.Kind.values()) {
            slots.setItem(SUIT + kind.ordinal(), Compat.icon(PowerItems.create(kind, 0), null, java.util.Arrays.asList(
                gray("Wear all four parts to fly, run fast,"), gray("jump high and fall without harm"),
                gray("Right-click with an empty hand to shoot: " + Repulsor.DAMAGE + " damage, " + Repulsor.SHOTS + " shots"),
                gray("A portable battery in the inventory loads it again"),
                gray(kind == SuitPiece.Kind.CHESTPLATE ? "Holds " + PowerItems.format(SuitPiece.CAPACITY) + ". Charge it in the window of a battery"
                    : "Uses the energy in the chestplate"),
                Compat.text("Price: " + Money.format(kind.cents), ChatFormatting.GOLD))));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }

    private static ItemStack vehicle(ElectricVehicle.Kind kind, String what) {
        return Compat.icon(Vehicles.create(kind, 0), null, java.util.Arrays.asList(gray(what),
            gray("Holds " + PowerItems.format(kind.capacity) + ", enough for " + kind.minutes(kind.capacity) + " minutes"),
            gray("Takes energy from the portable batteries you carry,"), gray("or park it beside a Battery Station"),
            gray("Hit it a few times to pick it up"),
            Compat.text("Price: " + Money.format(kind.cents), ChatFormatting.GOLD)));
    }

    private static ItemStack weapon(EnergyWeapon.Kind kind, String what) {
        return Compat.icon(PowerItems.create(kind, 0), null, java.util.Arrays.asList(gray(what),
            gray(kind.damage + " damage, " + PowerItems.format(kind.use) + " per shot"),
            gray("Holds " + PowerItems.format(kind.capacity) + ". Charge it in the window of a battery"),
            Compat.text("Price: " + Money.format(kind.cents), ChatFormatting.GOLD)));
    }

    private ItemStack offer(Machine machine) {
        List<Component> lore = new ArrayList<>();
        for (String line : machine.description) {
            lore.add(gray(line));
        }
        if (!machine.needsBlueprint()) {
            lore.add(Compat.text("Price: " + Money.format(machine.cents), ChatFormatting.GOLD));
            lore.add(Compat.text("Shift-click: buy 16", ChatFormatting.DARK_GRAY));
        } else {
            boolean known = grid.hasBlueprint(player.getUUID(), machine);
            lore.add(known ? Compat.text("Click to build one from:", ChatFormatting.GREEN)
                : Compat.text("Blueprint: " + Money.format(machine.cents), ChatFormatting.GOLD));
            if (!known) {
                lore.add(gray("Then each one takes:"));
            }
            machine.materials.forEach((name, count) -> {
                Item item = Goods.item(name);
                int owned = owned(item);
                lore.add(Compat.join(Compat.text(owned + "/" + count + " ", owned >= count ? ChatFormatting.GREEN : ChatFormatting.RED),
                    new ItemStack(item).getHoverName()));
            });
        }
        return Compat.icon(PowerItems.create(machine, 0), null, lore);
    }
}
