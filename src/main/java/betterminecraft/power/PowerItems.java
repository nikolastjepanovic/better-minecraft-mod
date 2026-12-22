package betterminecraft.power;

import betterminecraft.Compat;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Registers the blocks and items. Called at the end of the game's own lists, before the registries are closed. */
public final class PowerItems {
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
        portableBattery = new Item(Compat.itemProperties("portable_battery", false).stacksTo(1));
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
        if (!stack.isEmpty() && stack.getItem() == SUIT.get(SuitPiece.Kind.CHESTPLATE)) {
            return SuitPiece.CAPACITY;
        }
        return isPortable(stack) ? Machine.PORTABLE_CAPACITY
            : !stack.isEmpty() && stack.getItem() instanceof EnergyWeapon ? ((EnergyWeapon) stack.getItem()).kind.capacity : 0;
    }

    public static void charge(ItemStack stack, long energy) {
        charged(stack, energy);
    }

    private static ItemStack charged(ItemStack stack, long energy) {
        if (energy > 0 || capacity(stack) > 0) {
            Compat.setMark(stack, "energy:" + energy);
            Compat.icon(stack, null, Collections.singletonList(Compat.text("Stored: " + format(energy), ChatFormatting.GREEN)));
        }
        return stack;
    }

    public static long energy(ItemStack stack) {
        String mark = Compat.mark(stack);
        return mark.startsWith("energy:") ? Long.parseLong(mark.substring("energy:".length())) : 0;
    }

    public static String format(long energy) {
        return String.format(java.util.Locale.ROOT, "%,d E", energy);
    }
}
