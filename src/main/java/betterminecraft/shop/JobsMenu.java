package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.jobs.Contract;
import betterminecraft.jobs.Job;
import betterminecraft.jobs.JobBoard;
import betterminecraft.jobs.JobTable;
import betterminecraft.jobs.JobTracker;
import betterminecraft.jobs.Offer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The /jobs window: the types of jobs on top, today's offers of one type below, and the player's own jobs under them. */
final class JobsMenu extends ButtonMenu {
    private static final int[] OFFERS = {20, 22, 24};
    private static final int[] MINE = {38, 40, 42};
    private static final int BACK = 45;
    private static final int WAGES = 47;
    private static final int STATUS = 49;
    private static final int HELP = 51;

    private final JobBoard board;
    private final UUID id;
    /** Null until the player has chosen one. */
    private Job.Type type;

    JobsMenu(int menu, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, JobBoard board) {
        super(menu, inventory, player, server, economy, gray("What do you want to do? Choose a type above"));
        this.board = board;
        id = player.getUUID();
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot < Job.Type.values().length) {
            type = Job.Type.values()[slot];
            status = gray(type.text);
        } else if (slot == BACK) {
            open(() -> Screens.openShop(player, server, null));
        } else if (slot < Screens.SIZE) {
            Offer offer = at(OFFERS, slot, type == null ? new ArrayList<>() : offers());
            Contract contract = at(MINE, slot, board.contracts(id));
            if (offer != null && left && !shift) {
                accept(offer);
            } else if (contract != null) {
                handle(contract, left, shift);
            }
        }
    }

    private static <T> T at(int[] places, int slot, List<T> things) {
        for (int i = 0; i < places.length && i < things.size(); i++) {
            if (places[i] == slot) {
                return things.get(i);
            }
        }
        return null;
    }

    private List<Offer> offers() {
        return JobTracker.offers(player, board, type, Compat.now(server));
    }

    private void accept(Offer offer) {
        String problem = JobTracker.accept(player, board, economy, offer, Compat.now(server));
        if (problem != null) {
            fail(problem);
        } else {
            succeed(Compat.text("You have the job! " + offer.job.describe(offer.amount), ChatFormatting.GREEN));
        }
    }

    private void handle(Contract contract, boolean left, boolean shift) {
        if (shift && !left) {
            JobTracker.giveUp(player, contract, economy, board);
            status = Compat.text("You gave up \"" + contract.job.title + "\"", ChatFormatting.RED);
        } else if (shift) {
            return;
        } else if (left && contract.job.goal == Job.Goal.SUPPLY) {
            String problem = JobTracker.handIn(player, contract, economy, board);
            if (problem != null) {
                fail(problem);
            } else {
                status = Compat.text("Job done: " + contract.job.title, ChatFormatting.GREEN);
            }
        } else {
            board.watch(id, contract);
            succeed(gray(board.watched(id) == contract ? "This job is at the top of your screen" : "The bar is hidden"));
        }
    }

    // --- drawing

    @Override
    protected void draw() {
        long now = Compat.now(server);
        for (Job.Type one : Job.Type.values()) {
            slots.setItem(one.ordinal(), button(icon(one), Compat.text(one.title, one == type ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                gray(one.text), gray(JobTable.of(one).size() + " different jobs"),
                one == type ? Compat.text("Selected", ChatFormatting.GREEN) : Compat.text("Click to see today's offers", ChatFormatting.YELLOW)));
        }
        if (type != null) {
            slots.setItem(type.ordinal() + 9, button(Goods.item("lime_stained_glass_pane"), Compat.text(type.title, ChatFormatting.GREEN), gray(type.text)));
            List<Offer> offers = offers();
            for (int i = 0; i < offers.size(); i++) {
                slots.setItem(OFFERS[i], draw(offers.get(i)));
            }
        }
        List<Contract> contracts = board.contracts(id);
        for (int i = 0; i < MINE.length; i++) {
            slots.setItem(MINE[i], i < contracts.size() ? draw(contracts.get(i), now)
                : button(Goods.item("light_gray_stained_glass_pane"), gray("No job"), gray("You can have " + MINE.length + " at once")));
        }
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(WAGES, wages(now));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        slots.setItem(HELP, button(Items.BOOK, Compat.text("How it works", ChatFormatting.AQUA),
            gray("You pay a fee to get a job. It comes back when you finish."),
            gray("If you fail, are too late or give up, only the fee is lost."),
            gray("Half of the pay comes at once, the other half on payday."),
            gray("There are new offers every Minecraft day (20 minutes)."),
            gray("No job comes back before you have seen all others of its type."),
            gray("Goods for a job must be your own: the shop does not count.")));
    }

    private ItemStack wages(long now) {
        int jobs = economy.jobsThisWeek(id);
        int next = Economy.jobsForNextBonus(jobs);
        long extra = economy.jobLimit(id);
        return button(Items.CLOCK, Compat.text("Payday in " + LoanTimer.time(Economy.untilPayday(now)), ChatFormatting.YELLOW),
            Compat.text("Waiting for you: " + Money.format(economy.wages(id)), ChatFormatting.GOLD),
            gray("Jobs this week: " + jobs + (Economy.bonus(jobs) > 0 ? ", bonus +" + Economy.bonus(jobs) + "%" : "")),
            gray(next == 0 ? "This is the highest bonus" : next - jobs + " more for a bonus of +" + Economy.bonus(next) + "%"),
            gray("Jobs finished: " + economy.jobsFinished(id) + ", success " + economy.success(id) + "%"),
            extra > 0 ? Compat.text("You can borrow " + Money.format(extra) + " more for your work", ChatFormatting.GREEN)
                : gray(Economy.JOBS_FOR_LIMIT + " jobs with " + Economy.SUCCESS_FOR_LIMIT + "% success raise your loan limit"));
    }

    private ItemStack draw(Offer offer) {
        Job job = offer.job;
        List<Component> lines = new ArrayList<>();
        lines.add(Compat.text(job.describe(offer.amount), ChatFormatting.WHITE));
        if (!job.rule.text.isEmpty()) {
            lines.add(Compat.text(job.rule.text, ChatFormatting.RED));
        }
        if (offer.boughtGoods() > 0) {
            lines.add(Compat.text("You bought some today. Those do not count: bring " + offer.boughtGoods() + " more", ChatFormatting.RED));
        }
        lines.add(Compat.text("Pay: " + Money.format(offer.pay) + ", half now and half on payday", ChatFormatting.GOLD));
        lines.add(Compat.text("Entry fee: " + Money.format(offer.fee) + ", back when you finish", ChatFormatting.YELLOW));
        lines.add(gray("Time: " + LoanTimer.time(offer.time()) + "   Level: " + job.levelName()));
        lines.add(offer.isTaken() ? Compat.text("Taken. New offers in "
            + LoanTimer.time(Economy.DAY - Math.floorMod(Compat.now(server), Economy.DAY)), ChatFormatting.DARK_GRAY)
            : Compat.text("Click to apply", ChatFormatting.GREEN));
        return icon(job, offer.amount, Compat.text(job.title, offer.isTaken() ? ChatFormatting.DARK_GRAY : ChatFormatting.GREEN), lines);
    }

    private ItemStack draw(Contract contract, long now) {
        Job job = contract.job;
        List<Component> lines = new ArrayList<>();
        lines.add(Compat.text(job.describe(contract.amount), ChatFormatting.WHITE));
        if (!job.rule.text.isEmpty()) {
            lines.add(Compat.text(job.rule.text, ChatFormatting.RED));
        }
        lines.add(Compat.text("Now: " + JobTracker.status(player, contract), ChatFormatting.AQUA));
        if (contract.needed() > contract.amount) {
            lines.add(Compat.text("You bought some, so you need " + contract.needed() + " to hand it in", ChatFormatting.RED));
        }
        lines.add(Compat.text("Pay: " + Money.format(contract.pay) + ", and your fee of " + Money.format(contract.fee) + " back", ChatFormatting.GOLD));
        lines.add(Compat.text("Time left: " + LoanTimer.time(Math.max(0, contract.deadline - now)), ChatFormatting.YELLOW));
        if (job.goal == Job.Goal.SUPPLY) {
            lines.add(Compat.text("Left-click to hand in the goods", ChatFormatting.GREEN));
        }
        lines.add(gray((job.goal == Job.Goal.SUPPLY ? "Right-click" : "Click") + (board.watched(id) == contract ? " to hide the bar" : " to show it at the top of the screen")));
        lines.add(gray("Shift+right-click to give up. The fee is lost"));
        return icon(job, contract.amount, Compat.text(job.title, ChatFormatting.AQUA), lines);
    }

    private static Item icon(Job.Type type) {
        switch (type) {
            case HUNTING: return Items.IRON_SWORD;
            case MINING: return Items.IRON_PICKAXE;
            case FARMING: return Items.WHEAT;
            case SUPPLY: return Items.CHEST;
            case COURIER: return Items.PAPER;
            case EXPLORING: return Items.COMPASS;
            case TRAVELLING: return Items.LEATHER_BOOTS;
            case BUILDING: return Items.BRICKS;
            default: return Items.TARGET;
        }
    }

    private static ItemStack icon(Job job, int amount, Component name, List<Component> lines) {
        String target = job.targets()[0];
        Item item = job.goal == Job.Goal.KILL || job.goal == Job.Goal.BREED || job.goal == Job.Goal.TAME
            ? Compat.item(target + "_spawn_egg") : Compat.item(target);
        ItemStack icon = new ItemStack(item == null ? icon(job.type) : item);
        if (item != null) { // the others are about distances and places
            icon.setCount(Math.max(1, Math.min(amount, icon.getMaxStackSize())));
        }
        return Compat.icon(icon, name, lines);
    }
}
