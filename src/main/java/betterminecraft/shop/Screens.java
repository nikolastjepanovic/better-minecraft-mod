package betterminecraft.shop;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Opens the shop windows. They are ordinary 6-row chests to the game, which is what makes them work in every version. */
public final class Screens {
    static final int SIZE = 54;

    private Screens() {
    }

    /** @param query words to search for, or null for the start page */
    public static void openShop(ServerPlayer player, MinecraftServer server, String query) throws IOException {
        if (query != null && PotionMenu.isFor(server, query)) {
            openPotions(player, server, query);
            return;
        }
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new ShopMenu(id, inventory, player, server, economy, query), Compat.text("Shop")));
    }

    /** @param query words to search for, or an empty text for all potions */
    static void openPotions(ServerPlayer player, MinecraftServer server, String query) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new PotionMenu(id, inventory, player, server, economy, query), Compat.text("Potions")));
    }

    public static void openSell(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new SellMenu(id, inventory, player, server, economy), Compat.text("Sell items")));
    }

    public static void openLoan(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new LoanMenu(id, inventory, player, server, economy), Compat.text("Bank loan")));
    }

    public static void openHistory(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new HistoryMenu(id, inventory, player, server, economy), Compat.text("History")));
    }

    public static void openJobs(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        Careers careers = BetterMinecraftMod.careers(server);
        MissionBoard board = BetterMinecraftMod.missions(server);
        if (careers == null || board == null) {
            throw new IOException("The careers and missions of this world cannot be read");
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new JobsMenu(id, inventory, player, server, economy, careers, board), Compat.text("Careers and Missions")));
    }

    static void openSlots(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new SlotsMenu(id, inventory, player, server, economy), Compat.text("Extra Inventory")));
    }

    static void openTools(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new ToolsMenu(id, inventory, player, server, economy), Compat.text("Super Tools")));
    }

    /** @param item a stack that is in the player's inventory */
    static void openUpgrade(ServerPlayer player, MinecraftServer server, ItemStack item) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new UpgradeMenu(id, inventory, player, server, economy, item), Compat.text("Upgrade")));
    }

    static void openBlueprints(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        PowerGrid grid = BetterMinecraftMod.power(server);
        if (grid == null) {
            throw new IOException("The machines of this world cannot be read");
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new BlueprintMenu(id, inventory, player, server, economy, grid), Compat.text("Electricity")));
    }

    public static void openMachine(ServerPlayer player, MinecraftServer server, PowerGrid grid, Device device) {
        try {
            Economy economy = BetterMinecraftMod.economy(server);
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new MachineMenu(id, inventory, player, server, economy, grid, device),
                Compat.text(device.label())));
        } catch (IOException e) {
            BetterMinecraftMod.LOGGER.error("Could not load the economy", e);
        }
    }

    static void openRename(ServerPlayer player, MinecraftServer server, PowerGrid grid, Device device) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new RenameMenu(id, inventory, player, server, grid, device),
            Compat.text("Name this machine")));
    }

    static ItemStack button(Item item, Component name, Component... lore) {
        List<Component> lines = new ArrayList<>();
        for (Component line : lore) {
            lines.add(line);
        }
        return Compat.icon(new ItemStack(item), name, lines);
    }

    /** The balance, and the debt if there is one. */
    static Component balance(Economy economy, ServerPlayer player) {
        Component balance = Compat.text("Balance: " + Money.format(economy.balance(player.getUUID())), ChatFormatting.GOLD);
        long debt = economy.debt(player.getUUID());
        return debt == 0 ? balance : Compat.join(balance, Compat.text("  Debt: " + Money.format(debt), ChatFormatting.RED));
    }

    /** Adds what the bank kept to the message about a sale. */
    static Component afterBank(Component sold, long kept) {
        return kept == 0 ? sold : Compat.join(sold, Compat.text(", " + Money.format(kept) + " of it went to the bank", ChatFormatting.RED));
    }

    static Component gray(String text) {
        return Compat.text(text, ChatFormatting.GRAY);
    }

    static void fillEmpty(Container container, int from, int to) {
        for (int slot = from; slot < to; slot++) {
            if (container.getItem(slot).isEmpty()) {
                container.setItem(slot, button(Goods.item("gray_stained_glass_pane"), Compat.text(" ")));
            }
        }
    }
}
