package betterminecraft.inventory;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * More room for a player, bought in columns of nine. Every window with the player's inventory gets all of the slots, so
 * that both sides always count the same, but only the bought ones can be used.
 */
public final class ExtraSlots extends SimpleContainer {
    public static final int ROWS = 9;
    /** What each further column costs, in cents. */
    private static final long[] PRICES = {50_000_00L, 100_000_00L, 150_000_00L, 250_000_00L, 400_000_00L, 600_000_00L};
    public static final int COLUMNS = PRICES.length;
    /** Main inventory and hotbar, without armor and off-hand. */
    private static final int INVENTORY_SLOTS = 36;

    /** Players have one, see PlayerMixin. */
    public interface Owner {
        ExtraSlots betterMinecraftMod$extraSlots();
    }

    private final Player player;
    private int columns;
    /** Only on the client: how many columns there is room for beside the open window. */
    private int shown = COLUMNS;

    public ExtraSlots(Player player) {
        super(ROWS * COLUMNS);
        this.player = player;
    }

    public static ExtraSlots of(Player player) {
        return ((Owner) player).betterMinecraftMod$extraSlots();
    }

    /** Bought columns. */
    public int columns() {
        return columns;
    }

    public int size() {
        return columns * ROWS;
    }

    /** Of the next column, or 0 if there is none left. */
    public long price() {
        return columns < COLUMNS ? PRICES[columns] : 0;
    }

    public static long price(int column) {
        return PRICES[column];
    }

    public void buy() {
        columns = Math.min(COLUMNS, columns + 1);
    }

    /** Columns to draw in a window with this much room on its right. */
    public int show(int room) {
        shown = player.hasInfiniteMaterials() ? 0 : Math.max(0, Math.min(columns, (room - ExtraPanel.BORDER) / ExtraPanel.SLOT));
        return shown;
    }

    public int shown() {
        return Math.min(columns, shown);
    }

    // --- in windows

    /** Adds the slots to a window that shows the player's inventory, unless it has them. */
    public static void addTo(AbstractContainerMenu menu, Player player, int windowWidth) {
        ExtraSlots extra = of(player);
        int main = 0;
        for (Slot slot : menu.slots) {
            if (slot instanceof Place) {
                return;
            }
            main += slot.container instanceof Inventory && slot.getContainerSlot() < INVENTORY_SLOTS ? 1 : 0;
        }
        if (main == INVENTORY_SLOTS) {
            ((MenuAccess) menu).betterMinecraftMod$add(extra, windowWidth);
        }
    }

    /** What is not public in a window, see AbstractContainerMenuMixin. */
    public interface MenuAccess {
        void betterMinecraftMod$add(ExtraSlots extra, int windowWidth);
    }

    /** Tells the client how many were bought. */
    public DataSlot count() {
        return new DataSlot() {
            @Override
            public int get() {
                return columns;
            }

            @Override
            public void set(int value) {
                columns = Math.max(0, Math.min(COLUMNS, value));
            }
        };
    }

    /** One of the slots. */
    public static final class Place extends Slot {
        private final ExtraSlots extra;

        public Place(ExtraSlots extra, int index, int windowWidth) {
            super(extra, index, windowWidth + ExtraPanel.GAP + ExtraPanel.EDGE + 1 + index / ROWS * ExtraPanel.SLOT,
                ExtraPanel.EDGE + 1 + index % ROWS * ExtraPanel.SLOT, Section.INVENTORY);
            this.extra = extra;
        }

        private boolean isBought() {
            return getContainerSlot() < extra.size();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return isBought();
        }

        @Override
        public boolean mayPickup(Player player) {
            return isBought();
        }

        @Override
        public boolean isActive() {
            return getContainerSlot() < extra.shown() * ROWS;
        }
    }

    /** Puts as much as possible of a shift-clicked stack into the slots of a window. */
    public static boolean fill(AbstractContainerMenu menu, ItemStack stack) {
        ExtraSlots extra = null;
        for (Slot slot : menu.slots) {
            if (slot instanceof Place place) {
                if (slot.getItem() == stack) {
                    return false; // it comes from here
                }
                extra = place.extra;
            }
        }
        return extra != null && extra.insert(stack);
    }

    // --- contents

    /** Takes as much of a stack as fits, and says whether that was anything. */
    public boolean insert(ItemStack stack) {
        int before = stack.getCount();
        for (int i = 0; i < size() && !stack.isEmpty() && stack.isStackable(); i++) {
            ItemStack there = getItem(i);
            if (!there.isEmpty() && ItemStack.isSameItemSameComponents(there, stack)) {
                int moved = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
                if (moved > 0) {
                    there.grow(moved);
                    stack.shrink(moved);
                }
            }
        }
        for (int i = 0; i < size() && !stack.isEmpty(); i++) {
            if (getItem(i).isEmpty()) {
                setItem(i, stack.split(stack.getMaxStackSize()));
            }
        }
        if (stack.getCount() == before) {
            return false;
        }
        setChanged();
        return true;
    }

    /** On death. */
    public void dropAll() {
        for (int i = 0; i < getContainerSize(); i++) {
            ItemStack stack = removeItemNoUpdate(i);
            if (!stack.isEmpty() && player instanceof ServerPlayer && !EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) { // Curse of Vanishing
                ItemEntity entity = player.createItemStackToDrop(stack, true, false);
                if (entity != null) {
                    player.level().addFreshEntity(entity);
                }
            }
        }
    }

    public void copy(ExtraSlots other) {
        columns = other.columns;
        for (int i = 0; i < getContainerSize(); i++) {
            setItem(i, other.getItem(i));
        }
    }

    public void save(ValueOutput output) {
        if (columns > 0) {
            ValueOutput child = output.child("bmm_extra_slots");
            child.putInt("columns", columns);
            ContainerHelper.saveAllItems(child, getItems());
        }
    }

    public void load(ValueInput input) {
        clearContent();
        columns = 0;
        input.child("bmm_extra_slots").ifPresent(child -> {
            columns = Math.max(0, Math.min(COLUMNS, child.getIntOr("columns", 0)));
            ContainerHelper.loadAllItems(child, getItems());
        });
    }
}
