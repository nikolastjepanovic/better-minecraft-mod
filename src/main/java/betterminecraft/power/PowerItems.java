package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.furniture.Furniture;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.VehicleItem;
import betterminecraft.vehicle.Vehicles;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Registers the blocks and items. Called at the end of the game's own lists, before the registries are closed. */
public final class PowerItems {
    private static final String ENERGY = "energy:";
    private static final String REPULSOR = ";repulsor:";
    private static final String HOME = ";home:";
    private static final Map<Machine, PowerBlock> BLOCKS = new EnumMap<>(Machine.class);
    private static final Map<Machine, Block> POLES = new EnumMap<>(Machine.class);
    private static final Map<Machine, Item> ITEMS = new EnumMap<>(Machine.class);
    private static final Map<EnergyWeapon.Kind, Item> WEAPONS = new EnumMap<>(EnergyWeapon.Kind.class);
    private static final Map<SuitPiece.Kind, Item> SUIT = new EnumMap<>(SuitPiece.Kind.class);
    private static boolean itemsWaiting;
    private static final Map<Portable, Item> PORTABLES = new EnumMap<>(Portable.class);
    private static Item returnRemote;
    private static Item uraniumRod;
    private static Item drone;
    private static Item droneController;
    private static Item surveyor;

    private PowerItems() {
    }

    public static void registerBlocks() {
        for (Machine machine : Machine.values()) {
            Block.Properties properties = Compat.blockProperties(machine.id, machine.isThin() || machine.isStreetLight(), machine == Machine.LAMP);
            PowerBlock block = machine == Machine.CONDUIT ? new PowerBlock.Conduit(machine, properties)
                : machine == Machine.FENCE ? new PowerBlock.Fence(properties)
                : machine.isStreetLight() ? new StreetLight(machine, properties) : new PowerBlock(machine, properties);
            register(machine.id, block);
            BLOCKS.put(machine, block);
            if (machine.isStreetLight()) {
                StreetLight.Pole pole = new StreetLight.Pole(machine, Compat.blockProperties(machine.id + "_pole", true, false)
                    .noLootTable().lightLevel(state -> StreetLight.Pole.isLight(state) ? 15 : 0));
                register(machine.id + "_pole", pole);
                POLES.put(machine, pole);
            }
        }
        Furniture.registerBlocks();
        if (itemsWaiting) {
            registerItems();
        }
    }

    private static void register(String name, Block block) {
        Compat.register(name, block);
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            Block.BLOCK_STATE_REGISTRY.add(state);
            state.initCache();
        }
    }

    public static void registerItems() {
        // Creating a block can make the game load its item list in the middle of registerBlocks
        itemsWaiting = !Furniture.isReady();
        if (itemsWaiting) {
            return;
        }
        for (Machine machine : Machine.values()) {
            BlockItem item = new BlockItem(BLOCKS.get(machine), Compat.itemProperties(machine.id, true));
            Compat.register(machine.id, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            ITEMS.put(machine, item);
        }
        Furniture.registerItems();
        Vehicles.registerItems();
        for (Portable size : Portable.values()) {
            PortableBattery battery = new PortableBattery(size, Compat.itemProperties(size.id, false).stacksTo(1));
            Compat.register(size.id, battery);
            PORTABLES.put(size, battery);
        }
        returnRemote = new ReturnRemote(Compat.itemProperties("return_remote", false).stacksTo(1));
        Compat.register("return_remote", returnRemote);
        for (EnergyWeapon.Kind kind : EnergyWeapon.Kind.values()) {
            EnergyWeapon weapon = new EnergyWeapon(kind, Compat.itemProperties(kind.id, false).stacksTo(1));
            Compat.register(kind.id, weapon);
            WEAPONS.put(kind, weapon);
        }
        uraniumRod = new Item(Compat.itemProperties("uranium_rod", false));
        Compat.register("uranium_rod", uraniumRod);
        drone = new Drone(Compat.itemProperties("drone", false).stacksTo(1));
        Compat.register("drone", drone);
        droneController = new Item(Compat.itemProperties("drone_controller", false).stacksTo(1));
        Compat.register("drone_controller", droneController);
        surveyor = new Surveyor(Compat.itemProperties("surveyor", false).stacksTo(1));
        Compat.register("surveyor", surveyor);
        for (SuitPiece.Kind kind : SuitPiece.Kind.values()) {
            SuitPiece piece = new SuitPiece(kind, Compat.itemProperties(kind.id, false));
            Compat.register(kind.id, piece);
            SUIT.put(kind, piece);
        }
    }

    /** The upper part of a street light. */
    static Block pole(Machine machine) {
        return POLES.get(machine);
    }

    static PowerBlock block(Machine machine) {
        return BLOCKS.get(machine);
    }

    public static Item item(Machine machine) {
        return ITEMS.get(machine);
    }

    public static Item returnRemote() {
        return returnRemote;
    }

    public static Item uraniumRod() {
        return uraniumRod;
    }

    /** Only in the hands of a {@link Pilot}. */
    public static Item droneController() {
        return droneController;
    }

    /** Copies buildings into blueprints. */
    public static Item surveyor() {
        return surveyor;
    }

    public static ItemStack createDrone(long energy) {
        return charged(new ItemStack(drone), energy);
    }

    public static boolean isPortable(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof PortableBattery;
    }

    /** A machine as an item, which keeps the energy inside. */
    public static ItemStack create(Machine machine, long energy) {
        return charged(new ItemStack(ITEMS.get(machine)), energy);
    }

    public static ItemStack createPortable(long energy) {
        return createPortable(Portable.SMALL, energy);
    }

    public static ItemStack createPortable(Portable size, long energy) {
        return charged(new ItemStack(PORTABLES.get(size)), energy);
    }

    public static ItemStack create(EnergyWeapon.Kind kind, long energy) {
        return charged(new ItemStack(WEAPONS.get(kind)), energy);
    }

    public static ItemStack create(SuitPiece.Kind kind, long energy) {
        return charged(new ItemStack(SUIT.get(kind)), energy);
    }

    /** What the shop charges for something electric that it sells ready to use, or the blueprint of a machine that one builds. */
    public static long price(ItemStack stack) {
        for (Map.Entry<Machine, Item> machine : ITEMS.entrySet()) {
            if (stack.getItem() == machine.getValue()) {
                return machine.getKey().cents;
            }
        }
        for (Map.Entry<SuitPiece.Kind, Item> piece : SUIT.entrySet()) {
            if (stack.getItem() == piece.getValue()) {
                return piece.getKey().cents;
            }
        }
        return stack.getItem() instanceof PortableBattery battery ? battery.size.cents : stack.getItem() == drone ? Drone.CENTS : stack.getItem() == surveyor ? Surveyor.CENTS
            : stack.getItem() instanceof VehicleItem vehicle ? vehicle.kind.cents
            : stack.getItem() instanceof EnergyWeapon weapon ? weapon.kind.cents : 0;
    }

    /** How much energy an item can carry around, 0 if it is not made for that. */
    public static int capacity(ItemStack stack) {
        if (hasRepulsor(stack)) {
            return SuitPiece.CAPACITY;
        }
        if (!stack.isEmpty() && stack.getItem() == drone) {
            return Drone.CAPACITY;
        }
        if (!stack.isEmpty() && stack.getItem() instanceof VehicleItem) {
            return ((VehicleItem) stack.getItem()).kind.capacity;
        }
        return isPortable(stack) ? ((PortableBattery) stack.getItem()).size.capacity
            : !stack.isEmpty() && stack.getItem() instanceof EnergyWeapon ? ((EnergyWeapon) stack.getItem()).kind.capacity : 0;
    }

    public static void charge(ItemStack stack, long energy) {
        charged(stack, energy);
    }

    private static ItemStack charged(ItemStack stack, long energy) {
        return charged(stack, energy, repulsor(stack));
    }

    private static ItemStack charged(ItemStack stack, long energy, long repulsor) {
        if (energy > 0 || capacity(stack) > 0) {
            List<Component> lore = new ArrayList<>(Collections.singletonList(Compat.text("Stored: " + format(energy), ChatFormatting.GREEN)));
            if (hasRepulsor(stack)) {
                lore.add(Compat.text("Repulsor: " + repulsor / Repulsor.USE + " of " + Repulsor.SHOTS + " shots", ChatFormatting.AQUA));
            }
            Compat.setMark(stack, ENERGY + energy + (repulsor > 0 ? REPULSOR + repulsor : ""));
            if (stack.getItem() == drone) {
                lore.add(Compat.text(energy < Drone.USE ? "Hold it and sneak + right-click to put batteries in"
                    : "Flies for " + energy / Drone.USE / 60 + " minutes. Right-click to start", ChatFormatting.GRAY));
            }
            if (stack.getItem() instanceof VehicleItem) {
                ElectricVehicle.Kind kind = ((VehicleItem) stack.getItem()).kind;
                lore.add(Compat.text("Runs for " + kind.minutes(energy) + " minutes. Right-click the " + (kind == ElectricVehicle.Kind.BOAT ? "water" : "ground")
                    + " to place it", ChatFormatting.GRAY));
            }
            Compat.icon(stack, null, lore);
        }
        return stack;
    }

    public static long energy(ItemStack stack) {
        String mark = Compat.mark(stack);
        return mark.startsWith(ENERGY) ? Long.parseLong(mark.substring(ENERGY.length()).split(";")[0]) : 0;
    }

    /** Remembers in a flying drone where its player stands, for the display. */
    static void chargeDrone(ItemStack stack, long energy, Drone.Home home) {
        charged(stack, energy);
        Compat.setMark(stack, Compat.mark(stack) + HOME + (int) Math.floor(home.x) + "," + (int) Math.floor(home.y) + "," + (int) Math.floor(home.z));
    }

    /** Where the player of a flying drone stands, or null. */
    public static BlockPos home(ItemStack stack) {
        String mark = Compat.mark(stack);
        int start = mark.indexOf(HOME);
        if (start < 0) {
            return null;
        }
        String[] parts = mark.substring(start + HOME.length()).split(",");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private static boolean hasRepulsor(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == SUIT.get(SuitPiece.Kind.CHESTPLATE);
    }

    /** The energy in the weapon of the suit, which the chestplate keeps apart from its own. */
    public static long repulsor(ItemStack stack) {
        String mark = Compat.mark(stack);
        int start = mark.indexOf(REPULSOR);
        return start < 0 ? 0 : Long.parseLong(mark.substring(start + REPULSOR.length()));
    }

    static void chargeRepulsor(ItemStack stack, long repulsor) {
        charged(stack, energy(stack), repulsor);
    }

    /** Whether the player has something to fly with: the chestplate of the suit, a drone or a helicopter. */
    public static boolean canFly(Player player) {
        for (int slot = 0; slot < Compat.inventory(player).getContainerSize(); slot++) {
            ItemStack stack = Compat.inventory(player).getItem(slot);
            if (hasRepulsor(stack) || !stack.isEmpty() && (stack.getItem() == drone || stack.getItem() == Vehicles.item(ElectricVehicle.Kind.HELICOPTER))) {
                return true;
            }
        }
        return false;
    }

    /** Takes up to this much energy out of the portable batteries of a player. Returns how much it was. */
    public static long takePortable(ServerPlayer player, long wanted) {
        return PortableBattery.take(player, wanted);
    }

    /** How much energy fits into an item, with the weapon of the suit. */
    public static long missing(ItemStack stack) {
        return Math.max(0, capacity(stack) - energy(stack)) + (hasRepulsor(stack) ? Math.max(0, Repulsor.CAPACITY - repulsor(stack)) : 0);
    }

    /** Fills an item. The weapon of the suit comes first. */
    public static void add(ItemStack stack, long energy) {
        long weapon = hasRepulsor(stack) ? Math.min(energy, Repulsor.CAPACITY - repulsor(stack)) : 0;
        charged(stack, energy(stack) + energy - weapon, repulsor(stack) + weapon);
    }

    public static String format(long energy) {
        return String.format(java.util.Locale.ROOT, "%,d E", energy);
    }
}
