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

/** The /loan window: borrow in the upper row, repay in the lower one. */
final class LoanMenu extends ButtonMenu {
    private static final int INFO = 4;
    private static final int[] CHOICES = {11, 12, 14, 15};
    private static final int TIMER = 13;
    private static final int BORROW = 19;
    private static final int REPAY = 28;
    private static final int BACK = 45;
    private static final int STATUS = 49;
    /** In cents. The button after the last one takes as much as possible. */
    private static final long[] AMOUNTS = {1_000_00, 2_000_00, 5_000_00, 10_000_00, 20_000_00, 50_000_00};

    private final UUID id;
    private int installments = Economy.USUAL_INSTALLMENTS;

    LoanMenu(int id, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy) {
        super(id, inventory, player, server, economy, gray("Click an amount"));
        this.id = player.getUUID();
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, null));
        } else if (slot == TIMER && economy.debt(id) > 0) {
            economy.switchTimer(id);
            succeed(gray(economy.isTimerShown(id) ? "The countdown is at the top of your screen" : "The countdown is hidden"));
        } else if (economy.debt(id) == 0 && choice(slot) >= 0) {
            installments = Economy.INSTALLMENTS.get(choice(slot));
            succeed(gray("You repay in " + installments + " installments"));
        } else if (slot >= BORROW && slot <= BORROW + AMOUNTS.length) {
            int i = slot - BORROW;
            show(borrow(economy, id, i < AMOUNTS.length ? AMOUNTS[i] : Long.MAX_VALUE, installments, Compat.now(server)));
        } else if (slot >= REPAY && slot <= REPAY + AMOUNTS.length) {
            int i = slot - REPAY;
            show(repay(economy, id, i < AMOUNTS.length ? AMOUNTS[i] : Long.MAX_VALUE, Compat.now(server)));
        }
    }

    private static int choice(int slot) {
        for (int i = 0; i < CHOICES.length; i++) {
            if (CHOICES[i] == slot) {
                return i;
            }
        }
        return -1;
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
    static Result borrow(Economy economy, UUID player, long cents, int installments, long now) {
        long credit = economy.credit(player);
        long amount = cents == Long.MAX_VALUE ? credit : cents;
        if (credit == 0) {
            return new Result(false, "Repay your loan first. You owe " + Money.format(economy.debt(player)));
        }
        if (!economy.borrow(player, amount, installments, now)) {
            return new Result(false, "You can borrow at most " + Money.format(credit));
        }
        return new Result(true, "Borrowed " + Money.format(amount) + ". The bank takes " + Money.format(economy.nextPayment(player))
            + " a day for " + installments + " days");
    }

    /** @param cents what to repay, or Long.MAX_VALUE for as much as possible */
    static Result repay(Economy economy, UUID player, long cents, long now) {
        if (economy.debt(player) == 0) {
            return new Result(false, "You have no debt");
        }
        if (cents != Long.MAX_VALUE && Math.min(cents, economy.debt(player)) > economy.balance(player)) {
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
                gray("You repay in " + installments + " installments,"),
                gray("one every Minecraft day (20 minutes)."),
                gray("Loans repaid on time raise your limit, up to " + Money.format(Economy.HIGHEST_LIMIT) + "."),
                Compat.text("Without enough money on the day,", ChatFormatting.RED),
                Compat.text("10% interest is added to the whole debt,", ChatFormatting.RED),
                Compat.text("and half of every sale goes to the bank.", ChatFormatting.RED))
            : button(Items.PAPER, Compat.text("You owe " + Money.format(debt), ChatFormatting.RED),
                Compat.text("Next installment: " + Money.format(economy.nextPayment(id)) + " in "
                    + time, ChatFormatting.YELLOW),
                overdue > 0 ? Compat.text("Overdue: " + Money.format(overdue) + ". Half of every sale goes to the bank", ChatFormatting.RED)
                    : gray("Have the money ready, or 10% interest is added"),
                gray("Your limit: " + Money.format(economy.limit(id)))));

        if (debt > 0) {
            ItemStack clock = button(Items.CLOCK, Compat.text(time + " left", ChatFormatting.YELLOW),
                gray("Then the bank takes " + Money.format(economy.nextPayment(id)) + " from your balance"),
                gray(economy.isTimerShown(id) ? "Click to hide the countdown on your screen" : "Click to show the countdown on your screen"));
            clock.setCount((int) Math.max(1, Math.min(64, economy.untilPayment(id, Compat.now(server)) / 1200)));
            slots.setItem(TIMER, clock);
        }
        for (int i = 0; i < CHOICES.length && debt == 0; i++) {
            int count = Economy.INSTALLMENTS.get(i);
            ItemStack icon = button(Goods.item(count == installments ? "lime_dye" : "gray_dye"),
                Compat.text(count + " installments", count == installments ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                gray(Money.format(Economy.installment(credit, count)) + " a day if you borrow " + Money.format(credit)));
            icon.setCount(count);
            slots.setItem(CHOICES[i], icon);
        }
        Component limit = debt == 0 ? gray("Your limit: " + Money.format(credit)) : gray("Repay your loan first");
        for (int i = 0; i < AMOUNTS.length; i++) {
            boolean allowed = AMOUNTS[i] <= credit;
            slots.setItem(BORROW + i, thousands(AMOUNTS[i], button(Items.EMERALD,
                Compat.text("Borrow " + Money.format(AMOUNTS[i]), allowed ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
                allowed ? daily(AMOUNTS[i]) : limit)));
            slots.setItem(REPAY + i, thousands(AMOUNTS[i], button(Items.GOLD_INGOT,
                Compat.text("Repay " + Money.format(AMOUNTS[i]), debt > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY))));
        }
        slots.setItem(BORROW + AMOUNTS.length, button(Items.EMERALD_BLOCK, Compat.text("Borrow as much as possible",
            credit > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY),
            credit > 0 ? daily(credit) : limit));
        slots.setItem(REPAY + AMOUNTS.length, button(Items.GOLD_BLOCK, Compat.text("Repay as much as possible",
            debt > 0 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY),
            gray(Money.format(Math.min(debt, economy.balance(id))))));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
    }

    private Component daily(long cents) {
        return Compat.text(installments + " installments of " + Money.format(Economy.installment(cents, installments)), ChatFormatting.YELLOW);
    }

    /** Shows the amount as the number on the icon. */
    private static ItemStack thousands(long cents, ItemStack icon) {
        icon.setCount((int) (cents / 1_000_00));
        return icon;
    }
}
