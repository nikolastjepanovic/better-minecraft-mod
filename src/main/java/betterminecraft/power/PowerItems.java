package betterminecraft.power;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Registers the blocks and items. Called at the end of the game's own lists, before the registries are closed. */
public final class PowerItems {
    private static final String ENERGY = "energy:";
    private static final String REPULSOR = ";repulsor:";
    private static final Map<Machine, PowerBlock> BLOCKS = new EnumMap<>(Machine.class);
    private static final Map<Machine, Item> ITEMS = new EnumMap<>(Machine.class);
    private static final Map<EnergyWeapon.Kind, Item> WEAPONS = new EnumMap<>(EnergyWeapon.Kind.class);
    private static final Map<SuitPiece.Kind, Item> SUIT = new EnumMap<>(SuitPiece.Kind.class);
    private static boolean itemsWaiting;
    private static Item portableBattery;
    private static Item returnRemote;
    private static Item uraniumRod;

    private PowerItems() {
    }

    public static void registerBlocks() {
        for (Machine machine : Machine.values()) {
            Block.Properties properties = Compat.blockProperties(machine.id, machine.isThin(), machine == Machine.LAMP);
            PowerBlock block = machine == Machine.CONDUIT ? new PowerBlock.Conduit(machine, properties)
                : machine == Machine.FENCE ? new PowerBlock.Fence(properties) : new PowerBlock(machine, properties);
            Compat.register(machine.id, block);
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                Block.BLOCK_STATE_REGISTRY.add(state);
                state.initCache();
            }
            BLOCKS.put(machine, block);
        }
        if (itemsWaiting) {
            registerItems();
        }
    }

    public static void registerItems() {
        // Creating a block can make the game load its item list in the middle of registerBlocks
        itemsWaiting = BLOCKS.size() < Machine.values().length;
        if (itemsWaiting) {
            return;
        }
        for (Machine machine : Machine.values()) {
            BlockItem item = new BlockItem(BLOCKS.get(machine), Compat.itemProperties(machine.id, true));
            Compat.register(machine.id, item);
            item.registerBlocks(Item.BY_BLOCK, item);
            ITEMS.put(machine, item);
        }
        portableBattery = new PortableBattery(Compat.itemProperties("portable_battery", false).stacksTo(1));
        Compat.register("portable_battery", portableBattery);
        returnRemote = new ReturnRemote(Compat.itemProperties("return_remote", false).stacksTo(1));
        Compat.register("return_remote", returnRemote);
        for (EnergyWeapon.Kind kind : EnergyWeapon.Kind.values()) {
            EnergyWeapon weapon = new EnergyWeapon(kind, Compat.itemProperties(kind.id, false).stacksTo(1));
            Compat.register(kind.id, weapon);
            WEAPONS.put(kind, weapon);
        }
        uraniumRod = new Item(Compat.itemProperties("uranium_rod", false));
        Compat.register("uranium_rod", uraniumRod);
        for (SuitPiece.Kind kind : SuitPiece.Kind.values()) {
            SuitPiece piece = new SuitPiece(kind, Compat.itemProperties(kind.id, false));
            Compat.register(kind.id, piece);
            SUIT.put(kind, piece);
        }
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

    public static boolean isPortable(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == portableBattery;
    }

    /** A machine as an item, which keeps the energy inside. */
    public static ItemStack create(Machine machine, long energy) {
        return charged(new ItemStack(ITEMS.get(machine)), energy);
    }

    public static ItemStack createPortable(long energy) {
        return charged(new ItemStack(portableBattery), energy);
    }

    public static ItemStack create(EnergyWeapon.Kind kind, long energy) {
        return charged(new ItemStack(WEAPONS.get(kind)), energy);
    }

    public static ItemStack create(SuitPiece.Kind kind, long energy) {
        return charged(new ItemStack(SUIT.get(kind)), energy);
    }

    /** How much energy an item can carry around, 0 if it is not made for that. */
    public static int capacity(ItemStack stack) {
        if (hasRepulsor(stack)) {
            return SuitPiece.CAPACITY;
        }
        return isPortable(stack) ? Machine.PORTABLE_CAPACITY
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
            Compat.icon(stack, null, lore);
        }
        return stack;
    }

    public static long energy(ItemStack stack) {
        String mark = Compat.mark(stack);
        return mark.startsWith(ENERGY) ? Long.parseLong(mark.substring(ENERGY.length()).split(REPULSOR)[0]) : 0;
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
