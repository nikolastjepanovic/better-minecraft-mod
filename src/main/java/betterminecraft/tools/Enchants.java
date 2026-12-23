package betterminecraft.tools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Enchantments by id, such as "efficiency", because their Java type changes between Minecraft versions. */
public final class Enchants {
    private Enchants() {
    }

    public static final class Kind {
        private final Holder<Enchantment> value;
        public final String id;

        private Kind(Holder<Enchantment> value) {
            this.value = value;
            this.id = value.getRegisteredName().replace("minecraft:", "");
        }

        public int vanillaMax() {
            return value.value().getMaxLevel();
        }

        public Component name(int level) {
            return Enchantment.getFullname(value, level);
        }

        private boolean fits(ItemStack stack) {
            return value.value().canEnchant(stack);
        }

        private boolean compatible(Kind other) {
            return Enchantment.areCompatible(value, other.value);
        }
    }

    private static List<Kind> all(ServerPlayer player) {
        List<Kind> all = new ArrayList<>();
        player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(e -> all.add(new Kind(e)));
        return all;
    }

    /** Levels of everything on the stack. */
    public static Map<String, Integer> get(ItemStack stack) {
        Map<String, Integer> levels = new TreeMap<>();
        EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet().forEach(
            e -> levels.put(e.getKey().getRegisteredName().replace("minecraft:", ""), e.getIntValue()));
        return levels;
    }

    public static void set(ServerPlayer player, ItemStack stack, String id, int level) {
        for (Kind kind : all(player)) {
            if (kind.id.equals(id)) {
                EnchantmentHelper.updateEnchantments(stack, e -> e.set(kind.value, level));
                return;
            }
        }
        throw new IllegalArgumentException("No enchantment " + id);
    }

    /** Undoes the anvil's lowering of bought levels to the normal maximum. Adds no enchantments. */
    public static void keepLevels(ItemStack from, ItemStack result) {
        if (from.isEmpty() || result.isEmpty()) {
            return;
        }
        EnchantmentHelper.updateEnchantments(result, levels -> EnchantmentHelper.getEnchantmentsForCrafting(from).entrySet().forEach(e -> {
            if (levels.getLevel(e.getKey()) > 0) {
                levels.upgrade(e.getKey(), e.getIntValue());
            }
        }));
    }

    /** Everything useful that this kind of item can have, ignoring what is on it already. */
    public static List<Kind> possible(ServerPlayer player, ItemStack stack) {
        List<Kind> possible = new ArrayList<>();
        for (Kind kind : all(player)) {
            if (kind.fits(stack) && !kind.id.contains("curse")) {
                possible.add(kind);
            }
        }
        possible.sort(Comparator.comparing((Kind kind) -> kind.id));
        return possible;
    }

    /** True if something on the stack rules this enchantment out, as Silk Touch does with Fortune. */
    public static boolean blocked(ServerPlayer player, ItemStack stack, Kind wanted) {
        Map<String, Integer> present = get(stack);
        for (Kind kind : all(player)) {
            if (present.containsKey(kind.id) && !kind.id.equals(wanted.id) && !wanted.compatible(kind)) {
                return true;
            }
        }
        return false;
    }
}
