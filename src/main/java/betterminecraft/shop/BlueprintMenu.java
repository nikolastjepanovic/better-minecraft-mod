package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.economy.PriceTable;
import betterminecraft.power.Drone;
import betterminecraft.power.EnergyWeapon;
import betterminecraft.power.Machine;
import betterminecraft.power.Portable;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import betterminecraft.power.Repulsor;
import betterminecraft.power.SuitPiece;
import betterminecraft.power.Surveyor;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Vehicles;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The electricity pages of the shop: sell parts and blueprints, and build machines from materials. */
final class BlueprintMenu extends ButtonMenu {
    private static final int FIRST = 18;
    private static final int GUIDE = 8;
    private static final int BACK = 45;
    private static final int STATUS = 49;

    /** One page each, chosen at the top of the window. */
    enum Section {
        PLANTS("Power Plants", Machine.SOLAR, "Everything that makes electricity"),
        GRID("Cables & Batteries", Machine.LARGE_BATTERY, "Carry it, store it, sell it"),
        MACHINES("Machines", Machine.FURNACE, "Smelt, mine, farm, sort, dig and build"),
        LIGHTS("Lights", Machine.LAMP, "Lamps and street lights"),
        DEFENSE("Defense", Machine.TURRET, "Keep monsters away"),
        VEHICLES("Vehicles", null, "Helicopter, boat and drone"),
        SUIT("Power Suit", null, "Fly, run fast and shoot");

        final String title;
        final String description;
        private final Machine icon;

        Section(String title, Machine icon, String description) {
            this.title = title;
            this.icon = icon;
            this.description = description;
        }

        ItemStack icon() {
            return this == VEHICLES ? Vehicles.create(ElectricVehicle.Kind.HELICOPTER, 0) : this == SUIT ? PowerItems.create(SuitPiece.Kind.HELMET, 0)
                : PowerItems.create(icon, 0);
        }
    }

    private final PowerGrid grid;
    private Section section;
    private interface Click {
        void on(boolean left, boolean shift);
    }

    /** What a click on a slot of this page does. */
    private final Map<Integer, Click> actions = new LinkedHashMap<>();
    /** The slots with machines that are built from materials or paid for. */
    private final Set<Integer> blueprints = new HashSet<>();
    private int next;

    BlueprintMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Section section) {
        super(id, inventory, player, server, economy, gray("A blueprint is bought once, then you build from materials"));
        this.grid = grid;
        this.section = section;
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, ShopMenu.Group.ELECTRICITY));
        } else if (slot >= 0 && slot < Section.values().length) {
            section = Section.values()[slot];
        } else if (slot == GUIDE) {
            buy(Handbook.create(), Handbook.CENTS);
        } else if (actions.containsKey(slot)) {
            actions.get(slot).on(left, shift);
        }
    }

    private void choose(Machine machine, boolean left, boolean shift) {
        if (!machine.needsBlueprint()) {
            ItemStack stack = PowerItems.create(machine, 0);
            stack.setCount(shift ? 16 : 1);
            buy(stack, machine.cents * stack.getCount());
        } else if (grid.hasBlueprint(player.getUUID(), machine)) {
            if (left) {
                build(machine);
            } else {
                buy(PowerItems.create(machine, 0), materialCents(machine));
            }
        } else if (!economy.pay(player.getUUID(), machine.cents, "Blueprint: " + machine.title, "paper")) {
            fail("You need " + Money.format(machine.cents) + " for this");
        } else {
            grid.addBlueprint(player.getUUID(), machine);
            succeed(Compat.text("You can now build: " + machine.title, ChatFormatting.GREEN));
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

    /** What the shop takes for all materials of one machine. */
    static long materialCents(Machine machine) {
        return machine.materials.entrySet().stream().mapToLong(e -> PriceTable.get("minecraft:" + e.getKey()).buyCents * e.getValue()).sum();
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

    /** Everything on this page, for the search of the shop. */
    List<Catalog.Find> finds() {
        List<Catalog.Find> finds = new ArrayList<>();
        actions.forEach((slot, action) -> finds.add(new Catalog.Find(slots.getItem(slot).getHoverName().getString(), section.title, slots.getItem(slot), blueprints.contains(slot), (left, shift) -> {
            action.on(left, shift);
            return status;
        })));
        return finds;
    }

    // --- drawing

    @Override
    protected void draw() {
        for (Section each : Section.values()) {
            ItemStack icon = Compat.icon(each.icon(), Compat.text(each.title, each == section ? ChatFormatting.GREEN : ChatFormatting.AQUA), List.of(gray(each.description)));
            slots.setItem(each.ordinal(), each == section ? Compat.glowing(icon) : icon);
        }
        slots.setItem(GUIDE, Compat.icon(Handbook.icon(), Compat.text("The Handbook", ChatFormatting.YELLOW), List.of(
            gray("Explains every machine: what it does and"), gray("how it has to be placed to work"),
            Compat.text("Price: " + Money.format(Handbook.CENTS), ChatFormatting.GOLD))));
        actions.clear();
        blueprints.clear();
        next = FIRST;
        switch (section) {
            case PLANTS -> {
                offer(Machine.GENERATOR, Machine.BIOREACTOR, Machine.SOLAR, Machine.WIND, Machine.WATER, Machine.GEOTHERMAL, Machine.LIGHTNING);
                row();
                offer(Machine.REACTOR);
                sell(new ItemStack(PowerItems.uraniumRod()), Machine.ROD_CENTS, 16, gray("Fuel for a Nuclear Reactor: " + PowerItems.format(Machine.ROD_ENERGY)));
            }
            case GRID -> {
                offer(Machine.CONDUIT, Machine.LINK, Machine.HUB, Machine.RELAY, Machine.SELLER, Machine.SCREEN, Machine.CHARGER);
                row();
                offer(Machine.SMALL_BATTERY, Machine.MEDIUM_BATTERY, Machine.LARGE_BATTERY, Machine.HUGE_BATTERY, Machine.VAULT, Machine.MEGA_VAULT);
                for (Portable size : Portable.values()) {
                    sell(PowerItems.createPortable(size, 0), size.cents, 1, gray("Carries " + PowerItems.format(size.capacity) + " in your inventory"),
                        gray("Fill and empty it in the window of a battery"));
                }
            }
            case MACHINES -> {
                offer(Machine.FURNACE, Machine.MINER, Machine.FARM, Machine.MAGNET, Machine.REPAIR, Machine.ELEVATOR, Machine.TELEPORTER);
                row();
                offer(Machine.STORAGE, Machine.DRILL, Machine.BUILDER);
                sell(new ItemStack(PowerItems.surveyor()), Surveyor.CENTS, 1, gray("Copies any building into a blueprint for the drones"),
                    gray("of a Builder Station. Right-click two opposite corners,"), gray("then sneak and right-click to save it"));
            }
            case LIGHTS -> offer(Machine.LAMP, Machine.STREET_LIGHT, Machine.DOUBLE_STREET_LIGHT, Machine.PARK_LIGHT);
            case DEFENSE -> {
                offer(Machine.FENCE, Machine.TURRET, Machine.SHIELD, Machine.RADAR);
                row();
                weapon(EnergyWeapon.Kind.RAYGUN, "Hits what you look at, up to " + EnergyWeapon.Kind.RAYGUN.range + " blocks away");
                weapon(EnergyWeapon.Kind.STUNNER, "Freezes what you look at for five seconds");
                ItemStack arrows = Compat.electricArrows(16);
                add(Compat.icon(arrows, Compat.text("16 Electric Arrows", ChatFormatting.GREEN), List.of(gray("Stun what they hit for five seconds"),
                    gray("For any bow or crossbow"), price(16 * Machine.ELECTRIC_ARROW_CENTS))), (left, shift) -> buy(Compat.electricArrows(16), 16 * Machine.ELECTRIC_ARROW_CENTS));
            }
            case VEHICLES -> {
                for (ElectricVehicle.Kind kind : new ElectricVehicle.Kind[] {ElectricVehicle.Kind.HELICOPTER, ElectricVehicle.Kind.BOAT}) {
                    add(vehicle(kind, kind == ElectricVehicle.Kind.BOAT ? "Twice as fast as other boats, for two" : "Flies with a pilot and a passenger"),
                        (left, shift) -> buy(Vehicles.create(kind, 0), kind.cents));
                }
                sell(PowerItems.createDrone(0), Drone.CENTS, 1, gray("Right-click to fly as the drone, while your"), gray("body stays behind with the controller"),
                    gray("Holds " + PowerItems.format(Drone.CAPACITY) + ", enough for " + Drone.CAPACITY / Drone.USE / 60 + " minutes"),
                    gray("Charge it in the window of a battery, or sneak and"), gray("right-click to put your portable batteries in"));
            }
            case SUIT -> {
                for (SuitPiece.Kind kind : SuitPiece.Kind.values()) {
                    sell(PowerItems.create(kind, 0), kind.cents, 1, gray("Wear all four parts to fly, run fast,"), gray("jump high and fall without harm"),
                        gray("Right-click with an empty hand to shoot: " + Repulsor.DAMAGE + " damage, " + Repulsor.SHOTS + " shots"),
                        gray("A portable battery in the inventory loads it again"),
                        gray(kind == SuitPiece.Kind.CHESTPLATE ? "Holds " + PowerItems.format(SuitPiece.CAPACITY) + ". Charge it in the window of a battery"
                            : "Uses the energy in the chestplate"));
                }
            }
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }

    /** Goes to the next row but one. */
    private void row() {
        next = (next / 9 + 2) * 9;
    }

    private void add(ItemStack shown, Click click) {
        slots.setItem(next, shown);
        actions.put(next++, click);
    }

    private void offer(Machine... machines) {
        for (Machine machine : machines) {
            if (machine.needsBlueprint()) {
                blueprints.add(next);
            }
            add(offer(machine), (left, shift) -> choose(machine, left, shift));
        }
    }

    private static Component price(long cents) {
        return Compat.text("Price: " + Money.format(cents), ChatFormatting.GOLD);
    }

    /** @param many how many a click with Shift buys */
    private void sell(ItemStack stack, long cents, int many, Component... description) {
        List<Component> lore = new ArrayList<>(List.of(description));
        lore.add(price(cents));
        if (many > 1) {
            lore.add(Compat.text("Shift-click: buy " + many, ChatFormatting.DARK_GRAY));
        }
        add(Compat.icon(stack.copy(), null, lore), (left, shift) -> buy(stack.copyWithCount(shift ? many : 1), cents * (shift ? many : 1)));
    }

    private void weapon(EnergyWeapon.Kind kind, String what) {
        sell(PowerItems.create(kind, 0), kind.cents, 1, gray(what), gray(kind.damage + " damage, " + PowerItems.format(kind.use) + " per shot"),
            gray("Holds " + PowerItems.format(kind.capacity) + ". Charge it in the window of a battery"));
    }

    private static ItemStack vehicle(ElectricVehicle.Kind kind, String what) {
        return Compat.icon(Vehicles.create(kind, 0), null, java.util.Arrays.asList(gray(what),
            gray("Holds " + PowerItems.format(kind.capacity) + ", enough for " + kind.minutes(kind.capacity) + " minutes"),
            gray("Takes energy from the portable batteries you carry,"), gray("or park it beside a Battery Station"),
            gray("Hit it a few times to pick it up"),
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
            lore.add(known ? Compat.text("Left-click to build one from:", ChatFormatting.GREEN)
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
            String all = Money.format(materialCents(machine)) + " for all of it";
            lore.add(Compat.text(known ? "Right-click to build one for " + all : "or " + all, ChatFormatting.GOLD));
        }
        return Compat.icon(PowerItems.create(machine, 0), null, lore);
    }
}
