package betterminecraft.tools;

import betterminecraft.Compat;
import betterminecraft.economy.ToolPrices;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A tool that is only sold by the shop. To the game it is a netherite tool (diamond before 1.16) with a mark on it,
 * so worlds stay intact when the mod is removed.
 */
public final class SuperTool {
    public static final int MIN_SIZE = 2;
    public static final int MAX_SIZE = 5;
    /** Twice a netherite tool. */
    public static final int DURABILITY = 4062;

    public enum Kind {
        AXE("axe", "Super Axe", 7301),
        SHOVEL("shovel", "Super Shovel", 7302),
        PICKAXE("pickaxe", "Super Pickaxe", 7303);

        public final String key;
        final String title;
        /** Selects the texture before 1.21.2. */
        final int model;

        Kind(String key, String title, int model) {
            this.key = key;
            this.title = title;
            this.model = model;
        }

        private Item item() {
            //? if >=1.16 {
            return this == AXE ? Items.NETHERITE_AXE : this == SHOVEL ? Items.NETHERITE_SHOVEL : Items.NETHERITE_PICKAXE;
            //?} else {
            /*return this == AXE ? Items.DIAMOND_AXE : this == SHOVEL ? Items.DIAMOND_SHOVEL : Items.DIAMOND_PICKAXE;
            *///?}
        }
    }

    public final Kind kind;
    /** Side length of the dug square. 1 for axes, which take the whole tree. */
    public final int size;

    public SuperTool(Kind kind, int size) {
        this.kind = kind;
        this.size = kind == Kind.AXE ? 1 : size;
    }

    /** Null if the stack is anything else. */
    public static SuperTool of(ItemStack stack) {
        String mark = stack.isEmpty() ? "" : Compat.mark(stack);
        for (Kind kind : Kind.values()) {
            if (mark.startsWith(kind.key + ":")) {
                int size = mark.charAt(mark.length() - 1) - '0';
                return new SuperTool(kind, Math.max(1, Math.min(MAX_SIZE, size)));
            }
        }
        return null;
    }

    public String title() {
        return kind == Kind.AXE ? kind.title : kind.title + " " + size + "x" + size;
    }

    /** A new tool with the enchantments that are included in {@link #price()}. */
    public ItemStack create(ServerPlayer player) {
        ItemStack stack = new ItemStack(kind.item());
        mark(stack);
        List<Component> lore = new ArrayList<>(Arrays.asList(
            Compat.text(kind == Kind.AXE ? "Cuts down the whole tree, leaves included" : "Digs " + size + "x" + size + " blocks at once",
                ChatFormatting.GREEN),
            Compat.text("Sneak to break a single block", ChatFormatting.GRAY),
            Compat.text("Can only be repaired with /repair", ChatFormatting.GRAY)));
        Compat.icon(stack, Compat.text(title(), ChatFormatting.GREEN, ChatFormatting.BOLD), lore);
        Enchants.set(player, stack, "efficiency", ToolPrices.INCLUDED_EFFICIENCY);
        Enchants.set(player, stack, "unbreaking", ToolPrices.INCLUDED_UNBREAKING);
        return stack;
    }

    private void mark(ItemStack stack) {
        Compat.markSuperTool(stack, kind.key + ":" + size, "super_" + kind.key, kind.model, DURABILITY);
    }

    /** Brings a tool from a world of an older Minecraft version up to date. */
    void refresh(ItemStack stack) {
        if (Compat.isMarkOutdated(stack, DURABILITY)) {
            double damage = stack.getDamageValue() / (double) stack.getMaxDamage();
            mark(stack);
            stack.setDamageValue((int) (damage * stack.getMaxDamage()));
        }
    }

    /** What the shop charges for a new one. */
    public long price() {
        return ToolPrices.base(kind.key, size)
            + ToolPrices.total("efficiency", ToolPrices.INCLUDED_EFFICIENCY)
            + ToolPrices.total("unbreaking", ToolPrices.INCLUDED_UNBREAKING);
    }

    /** What this one would cost new, with its present enchantments. */
    public long priceOf(ItemStack stack) {
        long price = ToolPrices.base(kind.key, size);
        for (Map.Entry<String, Integer> e : Enchants.get(stack).entrySet()) {
            price += ToolPrices.total(e.getKey(), e.getValue());
        }
        return price;
    }

    public long repairCost(ItemStack stack) {
        return ToolPrices.repair(priceOf(stack), stack.getDamageValue() / (double) stack.getMaxDamage());
    }
}
