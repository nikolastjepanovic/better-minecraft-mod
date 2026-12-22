package betterminecraft.tools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
//? if >=1.21 {
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
//?} elif >=1.19.3 {
/*import net.minecraft.core.registries.BuiltInRegistries;
*///?} else {
/*import net.minecraft.core.Registry;
*///?}

/** Enchantments by id, such as "efficiency", because their Java type changes between Minecraft versions. */
public final class Enchants {
    private Enchants() {
    }

    //? if >=1.21 {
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
    //?} else {
    /*public static final class Kind {
        private final Enchantment value;
        public final String id;

        private Kind(Enchantment value) {
            this.value = value;
            //? if >=1.19.3 {
            this.id = String.valueOf(BuiltInRegistries.ENCHANTMENT.getKey(value)).replace("minecraft:", "");
            //?} else {
            /^this.id = String.valueOf(Registry.ENCHANTMENT.getKey(value)).replace("minecraft:", "");
            ^///?}
        }

        public int vanillaMax() {
            return value.getMaxLevel();
        }

        public Component name(int level) {
            return value.getFullname(level);
        }

        private boolean fits(ItemStack stack) {
            return value.canEnchant(stack);
        }

        private boolean compatible(Kind other) {
            return value.isCompatibleWith(other.value);
        }
    }

    private static List<Kind> all(ServerPlayer player) {
        List<Kind> all = new ArrayList<>();
        //? if >=1.19.3 {
        BuiltInRegistries.ENCHANTMENT.forEach(e -> all.add(new Kind(e)));
        //?} else {
        /^Registry.ENCHANTMENT.forEach(e -> all.add(new Kind(e)));
        ^///?}
        return all;
    }
    *///?}

    /** Levels of everything on the stack. */
    public static Map<String, Integer> get(ItemStack stack) {
        Map<String, Integer> levels = new TreeMap<>();
        //? if >=1.20.5 {
        EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet().forEach(
            e -> levels.put(e.getKey().getRegisteredName().replace("minecraft:", ""), e.getIntValue()));
        //?} else {
        /*EnchantmentHelper.getEnchantments(stack).forEach((e, level) -> levels.put(new Kind(e).id, level));
        *///?}
        return levels;
    }

    public static void set(ServerPlayer player, ItemStack stack, String id, int level) {
        for (Kind kind : all(player)) {
            if (kind.id.equals(id)) {
                //? if >=1.20.5 {
                EnchantmentHelper.updateEnchantments(stack, e -> e.set(kind.value, level));
                //?} else {
                /*Map<Enchantment, Integer> levels = EnchantmentHelper.getEnchantments(stack);
                levels.put(kind.value, level);
                EnchantmentHelper.setEnchantments(levels, stack);
                *///?}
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
        //? if >=1.21 {
        EnchantmentHelper.updateEnchantments(result, levels -> EnchantmentHelper.getEnchantmentsForCrafting(from).entrySet().forEach(e -> {
            if (levels.getLevel(e.getKey()) > 0) {
                levels.upgrade(e.getKey(), e.getIntValue());
            }
        }));
        //?} elif >=1.20.5 {
        /*EnchantmentHelper.updateEnchantments(result, levels -> EnchantmentHelper.getEnchantmentsForCrafting(from).entrySet().forEach(e -> {
            if (levels.getLevel(e.getKey().value()) > 0) {
                levels.upgrade(e.getKey().value(), e.getIntValue());
            }
        }));
        *///?} else {
        /*Map<Enchantment, Integer> levels = EnchantmentHelper.getEnchantments(result);
        EnchantmentHelper.getEnchantments(from).forEach((e, level) -> levels.computeIfPresent(e, (same, now) -> Math.max(now, level)));
        EnchantmentHelper.setEnchantments(levels, result);
        *///?}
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
