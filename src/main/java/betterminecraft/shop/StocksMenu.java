package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.economy.Exchange.Company;
import betterminecraft.economy.Money;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /stocks window: all companies and the news, and a page with a chart for each company. */
public final class StocksMenu extends ButtonMenu {
    /** The item in this slot carries the prices for the chart, which StockChart draws over the rows above it. */
    public static final int CHART = 40;
    public static final String CHART_MARK = "chart:";
    private static final int FIRST_COMPANY = 18;
    private static final int FIRST_NEWS = 36;
    private static final int ALL = 4;
    private static final int BUY = 36;
    private static final int SELL = 41;
    private static final int BACK = 45;
    private static final int RANGE = 47;
    private static final int PREVIOUS = 48;
    private static final int STATUS = 49;
    private static final int NEXT = 50;
    private static final int[] AMOUNTS = {1, 10, 100, Integer.MAX_VALUE};
    private static final int[] DAYS = {10, 3, 1};

    private final Exchange exchange;
    private final UUID id;
    /** Null on the page with all of them. */
    private Company company;
    private int range;
    private int age;

    StocksMenu(int window, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, Exchange exchange) {
        super(window, inventory, player, server, economy, gray("Click a company to buy its shares"));
        this.exchange = exchange;
        this.id = player.getUUID();
        redraw();
    }

    @Override
    public void broadcastChanges() {
        if (++age % 20 == 0) {
            redraw();
        }
        super.broadcastChanges();
    }

    @Override
    protected int firstFilled() {
        return company == null ? 0 : BUY;
    }

    // --- clicks

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        Company[] all = Company.values();
        if (company == null) {
            if (slot == BACK) {
                open(() -> Screens.openShop(player, server, (String) null));
            } else if (slot >= FIRST_COMPANY && slot < FIRST_COMPANY + all.length) {
                company = all[slot - FIRST_COMPANY];
                status = gray(company.about);
            }
        } else if (slot == BACK) {
            company = null;
            status = gray("Click a company to buy its shares");
        } else if (slot == RANGE) {
            range = (range + 1) % DAYS.length;
        } else if (slot == PREVIOUS || slot == NEXT) {
            company = all[Math.floorMod(company.ordinal() + (slot == NEXT ? 1 : -1), all.length)];
            status = gray(company.about);
        } else if (slot >= BUY && slot < BUY + AMOUNTS.length) {
            buy(AMOUNTS[slot - BUY]);
        } else if (slot >= SELL && slot < SELL + AMOUNTS.length) {
            sell(AMOUNTS[slot - SELL]);
        }
    }

    private void buy(int wanted) {
        int possible = exchange.affordable(id, company, economy.balance(id));
        int count = wanted == Integer.MAX_VALUE ? possible : wanted;
        long cost = exchange.cost(company, Math.max(0, count));
        if (!exchange.isOpen(company)) {
            fail("This company is bankrupt. A new one opens soon");
        } else if (count > 0 && count <= possible && exchange.buy(economy, id, company, count)) {
            succeed(Compat.text("Bought " + shares(count) + " for " + Money.format(cost) + ". One costs " + Money.format(exchange.price(company)) + " now", ChatFormatting.GREEN));
        } else if (exchange.shares(id, company) + Math.max(1, count) > Exchange.MOST_SHARES) {
            fail(String.format(Locale.ROOT, "Nobody may own more than %,d shares of a company", Exchange.MOST_SHARES));
        } else {
            fail("You need " + Money.format(exchange.cost(company, Math.max(1, count))) + " for this");
        }
    }

    private void sell(int wanted) {
        int count = Math.min(wanted, exchange.shares(id, company));
        long paid = exchange.proceeds(company, count);
        long gain = count == 0 ? 0 : paid - (exchange.paid(id, company) - exchange.dividends(id, company)) * count / exchange.shares(id, company);
        long kept = wanted != Integer.MAX_VALUE && count < wanted ? -1 : exchange.sell(economy, id, company, count);
        if (kept < 0) {
            fail(count == 0 ? "You have no shares of this company" : "You have only " + shares(count));
        } else {
            succeed(Screens.afterBank(Compat.text("Sold " + shares(count) + " for " + Money.format(paid) + ", " + signed(gain),
                gain < 0 ? ChatFormatting.RED : ChatFormatting.GREEN), kept));
        }
    }

    // --- drawing

    private static String shares(int count) {
        return String.format(Locale.ROOT, "%,d share%s", count, count == 1 ? "" : "s");
    }

    private static String signed(long cents) {
        return cents < 0 ? "a loss of " + Money.format(-cents) : "a profit of " + Money.format(cents);
    }

    private static Component percent(String what, double change) {
        return Compat.join(gray(what + ": "), Compat.text(String.format(Locale.ROOT, "%+.1f%%", change * 100), change < 0 ? ChatFormatting.RED : ChatFormatting.GREEN));
    }

    /** What the player has of one company, or of all of them. */
    private List<Component> own(long value, long paid, long dividends) {
        long gain = value + dividends - paid;
        return java.util.Arrays.asList(Compat.text("Worth " + Money.format(value) + " after the fee", ChatFormatting.GOLD),
            Compat.text((gain < 0 ? "Loss: " : "Profit: ") + Money.format(Math.abs(gain)) + (paid == 0 ? ""
                : String.format(Locale.ROOT, " (%+.1f%%)%s", gain * 100.0 / paid, dividends == 0 ? "" : " with dividends")), gain < 0 ? ChatFormatting.RED : ChatFormatting.GREEN));
    }

    private List<Component> lines(Company which) {
        List<Component> lines = new ArrayList<>();
        lines.add(gray(which.about));
        lines.add(gray("Risk: " + which.risk()));
        if (!exchange.isOpen(which)) {
            lines.add(Compat.text("Bankrupt. A new company opens soon", ChatFormatting.RED));
            return lines;
        }
        lines.add(Compat.text("One share: " + Money.format(exchange.price(which)), ChatFormatting.GOLD));
        lines.add(percent("Since yesterday", exchange.change(which, Exchange.STEPS_PER_DAY)));
        lines.add(percent("Over 10 days", exchange.change(which, Exchange.KEPT)));
        if (exchange.isInDanger(which)) {
            lines.add(Compat.text("Close to bankruptcy!", ChatFormatting.RED));
        }
        int shares = exchange.shares(id, which);
        lines.add(gray(String.format(Locale.ROOT, "Buying 1,000 shares lifts the price by %.1f%%", exchange.push(which, 1000) * 100)));
        lines.add(gray("You have " + shares(shares)));
        if (shares > 0) {
            lines.addAll(own(exchange.value(id, which), exchange.paid(id, which), exchange.dividends(id, which)));
        }
        return lines;
    }

    private static Item icon(Company which) {
        Item item = Goods.item(which.icon);
        return item == null ? Items.PAPER : item;
    }

    @Override
    protected void draw() {
        if (company == null) {
            drawAll();
        } else {
            drawCompany();
        }
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status,
            gray("Prices change in " + exchange.untilNext(Compat.now(server)) / 20 + " seconds")));
    }

    private void drawAll() {
        long paid = 0;
        long dividends = 0;
        for (Company which : Company.values()) {
            slots.setItem(FIRST_COMPANY + which.ordinal(), Compat.icon(new ItemStack(icon(which)),
                Compat.text(which.title, exchange.isOpen(which) && exchange.change(which, Exchange.STEPS_PER_DAY) >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED),
                lines(which)));
            paid += exchange.paid(id, which);
            dividends += exchange.dividends(id, which);
        }
        List<Component> lines = new ArrayList<>(own(exchange.value(id), paid, dividends));
        lines.add(gray("Nobody knows where a price goes next. Shares grow"));
        lines.add(gray("a little over many days, and can also lose nearly everything"));
        lines.add(gray("Buying and selling costs 1% each. Buying a lot lifts"));
        lines.add(gray("the price, and selling a lot pushes it down again"));
        slots.setItem(ALL, button(Items.GOLD_BLOCK, Compat.text("All your shares", ChatFormatting.YELLOW), lines.toArray(new Component[0])));
        List<Exchange.News> news = exchange.news();
        for (int i = 0; i < news.size() && i < 9; i++) {
            Exchange.News item = news.get(i);
            long minutes = Math.max(0, Compat.now(server) - item.time) / 1200;
            slots.setItem(FIRST_NEWS + i, button(Items.PAPER, Compat.text(item.company.title, item.good ? ChatFormatting.GREEN : ChatFormatting.RED),
                Compat.text(item.text, ChatFormatting.WHITE), gray(minutes == 0 ? "Just now" : minutes + " minutes ago")));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
    }

    private static Component average(double cents, int count) {
        return gray(count == 0 ? "" : "On average " + Money.format(Math.round(cents / count)) + " for each share");
    }

    /** What a share costs after the click. */
    private Component after(long price) {
        long now = exchange.price(company);
        double change = now == 0 ? 0 : price / (double) now - 1;
        return Compat.join(gray("The price goes to " + Money.format(price) + " "), Compat.text(String.format(Locale.ROOT, "(%+.1f%%)", change * 100 + 0.0),
            price == now ? ChatFormatting.GRAY : price < now ? ChatFormatting.RED : ChatFormatting.GREEN));
    }

    private void drawCompany() {
        for (int i = 0; i < AMOUNTS.length; i++) {
            boolean most = AMOUNTS[i] == Integer.MAX_VALUE;
            int buys = most ? exchange.affordable(id, company, economy.balance(id)) : AMOUNTS[i];
            ItemStack buy = button(Items.EMERALD, Compat.text(most ? "Buy as many as you can" : "Buy " + shares(buys), ChatFormatting.GREEN),
                gray((most ? shares(buys) + " for " : "For ") + Money.format(exchange.cost(company, buys)) + ", with the fee of 1%"),
                average(exchange.cost(company, buys) / (1 + Exchange.FEE), buys), after(exchange.priceAfter(company, buys)));
            buy.setCount(most ? 64 : Math.min(64, AMOUNTS[i]));
            slots.setItem(BUY + i, buy);
            int sells = most ? exchange.shares(id, company) : AMOUNTS[i];
            long brings = exchange.proceeds(company, sells);
            ItemStack sell = button(Items.REDSTONE, Compat.text(most ? "Sell all" : "Sell " + shares(sells), ChatFormatting.RED),
                gray((most ? shares(sells) + " for " : "For ") + Money.format(brings) + ", less the fee of 1%"),
                average(brings / (1 - Exchange.FEE), sells), after(exchange.priceAfter(company, -sells)));
            sell.setCount(most ? 64 : Math.min(64, AMOUNTS[i]));
            slots.setItem(SELL + i, sell);
        }
        List<Integer> past = exchange.past(company);
        past = past.subList(Math.max(0, past.size() - DAYS[range] * Exchange.STEPS_PER_DAY - 1), past.size());
        ItemStack info = new ItemStack(icon(company));
        Compat.setMark(info, CHART_MARK + company.sign + ":" + past.stream().map(String::valueOf).collect(Collectors.joining(",")));
        slots.setItem(CHART, Compat.icon(info, Compat.text(company.title, ChatFormatting.YELLOW), lines(company)));
        slots.setItem(RANGE, button(Items.CLOCK, Compat.text(DAYS[range] == 1 ? "The last day" : "The last " + DAYS[range] + " days", ChatFormatting.AQUA),
            gray("Click to change what the chart shows")));
        slots.setItem(PREVIOUS, button(Items.ARROW, Compat.text("Previous company", ChatFormatting.AQUA)));
        slots.setItem(NEXT, button(Items.ARROW, Compat.text("Next company", ChatFormatting.AQUA)));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to all companies", ChatFormatting.AQUA)));
    }
}
