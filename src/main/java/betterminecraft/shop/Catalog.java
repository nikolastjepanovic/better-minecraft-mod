package betterminecraft.shop;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.economy.Economy;
import betterminecraft.power.PowerGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Finds what the shop sells on pages of its own: machines, vehicles, the suit, furniture, paintings, flags and super
 * tools. It asks those pages themselves, so whatever they sell can be found.
 */
final class Catalog {
    /**
     * @param place the title of the page that sells it, which finds it as well
     * @param both whether a right-click means something as well
     * @param click buys it and returns what to tell the player
     */
    record Find(String name, String place, ItemStack icon, boolean both, Click click) {
    }

    interface Click {
        Component apply(boolean left, boolean shift);
    }

    private Catalog() {
    }

    static List<Find> all(ServerPlayer player, MinecraftServer server, Economy economy, Inventory inventory) {
        List<Find> all = new ArrayList<>();
        PowerGrid grid = BetterMinecraftMod.power(server); // null if it cannot be read
        if (grid != null) {
            for (BlueprintMenu.Section section : BlueprintMenu.Section.values()) {
                all.addAll(new BlueprintMenu(0, inventory, player, server, economy, grid, section).finds());
            }
        }
        for (HomeMenu.Tab tab : HomeMenu.Tab.values()) {
            all.addAll(new HomeMenu(0, inventory, player, server, economy, tab).finds());
        }
        all.addAll(new ToolsMenu(0, inventory, player, server, economy).finds());
        return all;
    }

    /** How well something fits what was typed: 0 is exactly it, 3 only fits by the name of its page, and -1 does not fit. */
    static int rank(String name, String place, String query) {
        String own = simple(name);
        String wanted = simple(query);
        boolean named = true;
        for (String word : wanted.split(" ")) {
            if (!contains(own, word)) {
                named = false;
                if (word.isEmpty() || !contains(" " + simple(place), " " + word)) {
                    return -1;
                }
            }
        }
        return !named ? 3 : own.equals(wanted) ? 0 : own.startsWith(wanted) ? 1 : 2;
    }

    /** "panels" finds a panel too. */
    private static boolean contains(String text, String word) {
        return text.contains(word) || word.length() > 3 && word.endsWith("s") && text.contains(word.substring(0, word.length() - 1));
    }

    private static String simple(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", " ").trim();
    }
}
