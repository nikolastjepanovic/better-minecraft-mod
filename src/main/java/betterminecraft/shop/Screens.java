package betterminecraft.shop;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Money;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.power.Device;
import betterminecraft.power.PowerGrid;
import betterminecraft.travel.Homes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Opens the shop windows. They are ordinary 6-row chests to the game, which is what makes them work in every version. */
public final class Screens {
    static final int SIZE = 54;

    private Screens() {
    }

    /** @param query words to search for, or null for the start page */
    public static void openShop(ServerPlayer player, MinecraftServer server, String query) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        if (query != null && PotionMenu.isFor(server, query) && !new ShopMenu(0, Compat.inventory(player), player, server, economy, query, null).hasOthers()) {
            openPotions(player, server, query);
            return;
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new ShopMenu(id, inventory, player, server, economy, query, null), Compat.text("Shop")));
    }

    /** The page of one group, on which the way back from its windows ends. */
    static void openShop(ServerPlayer player, MinecraftServer server, ShopMenu.Group group) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new ShopMenu(id, inventory, player, server, economy, null, group), Compat.text("Shop")));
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

    /** Before a player dies or leaves: what is in the /sell window has to share the fate of the inventory. */
    public static void returnGoods(ServerPlayer player) {
        if (player.containerMenu instanceof SellMenu) {
            player.closeContainer();
        }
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

    public static void openStocks(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        Exchange exchange = BetterMinecraftMod.stocks(server);
        if (exchange == null) {
            throw new IOException("The stock exchange of this world cannot be read");
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new StocksMenu(id, inventory, player, server, economy, exchange), Compat.text("Stock Exchange")));
    }

    public static void openHomes(ServerPlayer player, MinecraftServer server) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        Homes homes = BetterMinecraftMod.homes(server);
        if (homes == null) {
            throw new IOException("The homes of this world cannot be read");
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new HomesMenu(id, inventory, player, server, economy, homes), Compat.text("Homes")));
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

    static void openHome(ServerPlayer player, MinecraftServer server, HomeMenu.Tab tab) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new HomeMenu(id, inventory, player, server, economy, tab), Compat.text("Furniture Store")));
    }

    /** Lines that are not too long to read. */
    static java.util.List<Component> wrap(String text) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() + word.length() > 46) {
                lines.add(gray(line.toString()));
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        lines.add(gray(line.toString()));
        return lines;
    }

    static void openBlueprints(ServerPlayer player, MinecraftServer server, BlueprintMenu.Section section) throws IOException {
        Economy economy = BetterMinecraftMod.economy(server);
        PowerGrid grid = BetterMinecraftMod.power(server);
        if (grid == null) {
            throw new IOException("The machines of this world cannot be read");
        }
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, p) -> new BlueprintMenu(id, inventory, player, server, economy, grid, section), Compat.text("Electricity")));
    }

    public static void openMachine(ServerPlayer player, MinecraftServer server, PowerGrid grid, Device device) {
        try {
            Economy economy = BetterMinecraftMod.economy(server);
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> machineMenu(id, inventory, player, server, economy, grid, device),
                Compat.text(device.label())));
        } catch (IOException e) {
            BetterMinecraftMod.LOGGER.error("Could not load the economy", e);
        }
    }

    private static ButtonMenu machineMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device) {
        return switch (device.machine) {
            case STORAGE -> new StorageMenu(id, inventory, player, server, economy, grid, device, "");
            case DRILL -> new DrillMenu(id, inventory, player, server, economy, grid, device);
            case BUILDER -> new BuilderMenu(id, inventory, player, server, economy, grid, device);
            default -> new MachineMenu(id, inventory, player, server, economy, grid, device);
        };
    }

    /** The store again, with only what has this text in its name. */
    static void openStorage(ServerPlayer player, MinecraftServer server, Economy economy, PowerGrid grid, Device device, String search) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new StorageMenu(id, inventory, player, server, economy, grid, device, search),
            Compat.text(device.label())));
    }

    /** Lets the player type a text. */
    public static void openText(ServerPlayer player, MinecraftServer server, String title, String text, String hint, java.util.function.Consumer<String> then) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new TextMenu(id, inventory, player, server, text, hint, then), Compat.text(title)));
    }

    static void openRename(ServerPlayer player, MinecraftServer server, PowerGrid grid, Device device) {
        openText(player, server, "Name this machine", device.label(), "Click to save this name", name -> {
            grid.rename(device, name);
            openMachine(player, server, grid, device);
        });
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
                container.setItem(slot, Compat.withoutTooltip(button(Goods.item("gray_stained_glass_pane"), Compat.text(" "))));
            }
        }
    }
}
