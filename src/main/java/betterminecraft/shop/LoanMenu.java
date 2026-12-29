package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /loan window: the terms, then borrow in the upper row and repay in the lower one. */
final class LoanMenu extends ButtonMenu {
    private static final int INFO = 4;
    private static final int INTERVALS = 9;
    private static final int COUNTS = 13;
    private static final int TIMER = 12;
    private static final int POSTPONE = 14;
    private static final int BORROW = 19;
    private static final int REPAY = 28;
    private static final int BACK = 45;
    private static final int STATUS = 49;
    /** In cents. The button after the last one takes as much as possible. */
    private static final long[] AMOUNTS = {1_000_00, 2_000_00, 5_000_00, 10_000_00, 20_000_00, 50_000_00};

    private final UUID id;
    private int installments = Economy.USUAL_INSTALLMENTS;
    private int every = Economy.USUAL_INTERVAL;

    LoanMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        super(id, inventory, player, server, economy, gray("Click an amount"));
        this.id = player.getUUID();
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, (String) null));
        } else if (slot == TIMER && economy.debt(id) > 0) {
            economy.switchTimer(id);
            succeed(gray(economy.isTimerShown(id) ? "The countdown is at the top of your screen" : "The countdown is hidden"));
        } else if (slot == POSTPONE && economy.canPostpone(id)) {
            economy.postpone(id);
            succeed(Compat.text("The next installment is due in " + LoanTimer.time(economy, id, Compat.now(server)), ChatFormatting.GREEN));
        } else if (economy.debt(id) == 0 && slot >= INTERVALS && slot < INTERVALS + Economy.INTERVALS.size()) {
            every = Economy.INTERVALS.get(slot - INTERVALS);
            succeed(gray("You pay " + interval(every)));
        } else if (economy.debt(id) == 0 && slot >= COUNTS && slot < COUNTS + Economy.INSTALLMENTS.size()) {
            installments = Economy.INSTALLMENTS.get(slot - COUNTS);
            succeed(gray("You repay in " + installments + " installments"));
        } else if (slot >= BORROW && slot <= BORROW + AMOUNTS.length) {
            int i = slot - BORROW;
            show(borrow(economy, id, i < AMOUNTS.length ? AMOUNTS[i] : Long.MAX_VALUE, installments, every, Compat.now(server)));
        } else if (slot >= REPAY && slot <= REPAY + AMOUNTS.length) {
            int i = slot - REPAY;
            show(repay(economy, id, i < AMOUNTS.length ? AMOUNTS[i] : Long.MAX_VALUE, Compat.now(server)));
        }
    }

    static String interval(int days) {
        return days == 1 ? "every day" : days == 7 ? "every week" : "every " + days + " days";
    }

    private void show(Result result) {
        if (result.done) {
            succeed(Compat.text(result.message, ChatFormatting.GREEN));
        } else {
            fail(result.message);
        }
    }

    // --- shared with the commands

    static final class Result {
        final boolean done;
        final String message;

        private Result(boolean done, String message) {
            this.done = done;
            this.message = message;
        }
    }

    /** @param cents what to borrow, or Long.MAX_VALUE for as much as the bank allows */
    static Result borrow(Economy economy, UUID player, long cents, int installments, int every, long now) {
        long credit = economy.credit(player);
        long amount = cents == Long.MAX_VALUE ? credit : cents;
        if (credit == 0) {
            return new Result(false, "Repay your loan first. You owe " + Money.format(economy.debt(player)));
        }
        if (!economy.borrow(player, amount, installments, every, now)) {
            return new Result(false, "You can borrow at most " + Money.format(credit));
        }
        return new Result(true, "Borrowed " + Money.format(amount) + ". The bank takes " + Money.format(economy.nextPayment(player))
            + " " + interval(every) + ", " + installments + " times");
    }

    /** @param cents what to repay, or Long.MAX_VALUE for as much as possible */
    static Result repay(Economy economy, UUID player, long cents, long now) {
        if (economy.debt(player) == 0) {
            return new Result(false, "You have no debt");
        }
        if (cents != Long.MAX_VALUE && Math.min(cents, economy.payoff(player)) > economy.balance(player)) {
            return new Result(false, "You do not have that much money");
        }
        long limit = economy.limit(player);
        long paid = economy.repay(player, cents);
        if (paid == 0) {
            return new Result(false, "You do not have any money");
        }
        long left = economy.debt(player);
        return new Result(true, "Repaid " + Money.format(paid) + (left > 0 ? ". You still owe " + Money.format(left) + ", the next "
            + Money.format(economy.nextPayment(player)) + " in " + LoanTimer.time(economy, player, now)
            : economy.limit(player) > limit ? ". You can now borrow " + Money.format(economy.limit(player)) : ". You are free of debt"));
    }

    // --- drawing

    @Override
    protected void draw() {
        long debt = economy.debt(id);
        long credit = economy.credit(id);
        long overdue = economy.overdue(id);
        String time = LoanTimer.time(economy, id, Compat.now(server));
        slots.setItem(INFO, debt == 0
            ? button(Items.PAPER, Compat.text("You can borrow up to " + Money.format(credit), ChatFormatting.GREEN),
                gray("Choose how often you pay, and how many times."),
                gray("A day is 20 minutes. The longer it takes, the more it costs."),
                gray("Repay it on time or early, and you can borrow that much more next time."),
                economy.missionLimit(id) > 0 ? gray(Money.format(economy.missionLimit(id)) + " of your limit is for the missions you finished.")
                    : gray("Missions in /jobs raise your limit too."),
                Compat.text("Without enough money on the day,", ChatFormatting.RED),
                Compat.text("10% interest is added to the whole debt,", ChatFormatting.RED),
                Compat.text("and half of every sale goes to the bank.", ChatFormatting.RED))
            : button(Items.PAPER, Compat.text("You owe " + Money.format(debt), ChatFormatting.RED),
                Compat.text("Next installment: " + Money.format(economy.nextPayment(id)) + " in "
                    + time, ChatFormatting.YELLOW),
                overdue > 0 ? Compat.text("Overdue: " + Money.format(overdue) + ". Half of every sale goes to the bank", ChatFormatting.RED)
                    : gray("Have the money ready, or 10% interest is added"),
                gray("Repay early in parts of any size: every " + Money.format(economy.installment(id))),
                gray("in total gives you " + (economy.interval(id) == 1 ? "a day" : economy.interval(id) + " days") + " more until the next installment"),
                gray("Paying everything today: " + Money.format(economy.payoff(id))),
                economy.limitAfterLoan(id) == 0 ? gray("An installment was late, so your limit stays at " + Money.format(economy.limit(id)))
                    : Compat.text("When it is repaid, you can borrow " + Money.format(economy.limitAfterLoan(id)), ChatFormatting.GREEN),
                gray("Only a loan that runs for at least 5 minutes raises the limit")));

        if (debt > 0) {
            ItemStack clock = button(Items.CLOCK, Compat.text(time + " left", ChatFormatting.YELLOW),
                gray("Then the bank takes " + Money.format(economy.nextPayment(id)) + " from your balance"),
                gray(economy.isTimerShown(id) ? "Click to hide the countdown on your screen" : "Click to show the countdown on your screen"));
            clock.setCount((int) Math.max(1, Math.min(64, economy.untilPayment(id, Compat.now(server)) / 1200)));
            slots.setItem(TIMER, clock);
        }
        if (economy.canPostpone(id)) {
            slots.setItem(POSTPONE, button(Items.TOTEM_OF_UNDYING, Compat.text("You died. Postpone the next installment", ChatFormatting.GREEN),
                gray("All installments move back by " + (economy.interval(id) == 1 ? "a day" : economy.interval(id) + " days")),
                gray("Free, but only once per loan")));
        }
        for (int i = 0; i < Economy.INTERVALS.size() && debt == 0; i++) {
            int days = Economy.INTERVALS.get(i);
            ItemStack icon = button(Goods.item(days == every ? "lime_dye" : "gray_dye"),
                Compat.text("Pay " + interval(days), days == every ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                gray("That is every " + LoanTimer.time(days * Economy.DAY) + " of playing"));
            icon.setCount(days);
            slots.setItem(INTERVALS + i, icon);
        }
        for (int i = 0; i < Economy.INSTALLMENTS.size() && debt == 0; i++) {
            int count = Economy.INSTALLMENTS.get(i);
            ItemStack icon = button(Goods.item(count == installments ? "lime_dye" : "gray_dye"),
                Compat.text(count + " installments", count == installments ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                gray("The loan costs " + percent(count, every) + " and takes " + count * every + " days"));
            icon.setCount(count);
            slots.setItem(COUNTS + i, icon);
        }
        Component limit = debt == 0 ? gray("Your limit: " + Money.format(credit)) : gray("Repay your loan first");
        for (int i = 0; i < AMOUNTS.length; i++) {
            boolean allowed = AMOUNTS[i] <= credit;
            slots.setItem(BORROW + i, thousands(AMOUNTS[i], button(Items.EMERALD,
                Compat.text("Borrow " + Money.format(AMOUNTS[i]), allowed ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
                allowed ? parts(AMOUNTS[i]) : limit, allowed ? total(AMOUNTS[i]) : gray(""))));
            slots.setItem(REPAY + i, thousands(AMOUNTS[i], button(Items.GOLD_INGOT,
                Compat.text("Repay " + Money.format(AMOUNTS[i]), debt > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY))));
        }
        slots.setItem(BORROW + AMOUNTS.length, button(Items.EMERALD_BLOCK, Compat.text("Borrow as much as possible",
            credit > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
            credit > 0 ? parts(credit) : limit, credit > 0 ? total(credit) : gray("")));
        slots.setItem(REPAY + AMOUNTS.length, button(Items.GOLD_BLOCK, Compat.text("Repay as much as possible",
            debt > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY),
            gray(Money.format(Math.min(economy.payoff(id), economy.balance(id))))));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }

    private Component parts(long cents) {
        return Compat.text(installments + " installments of " + Money.format(Economy.installment(cents, installments, every)) + ", "
            + interval(every), ChatFormatting.YELLOW);
    }

    private Component total(long cents) {
        return Compat.text("You pay back " + Money.format(cents + Economy.cost(cents, installments, every)) + ", less if you repay early",
            ChatFormatting.GOLD);
    }

    /** What a loan costs, such as "9.5%". */
    private static String percent(int installments, int every) {
        long tenths = Economy.cost(1000, installments, every);
        return tenths / 10 + (tenths % 10 == 0 ? "" : "." + tenths % 10) + "%";
    }

    /** Shows the amount as the number on the icon. */
    private static ItemStack thousands(long cents, ItemStack icon) {
        icon.setCount((int) (cents / 1_000_00));
        return icon;
    }
}
