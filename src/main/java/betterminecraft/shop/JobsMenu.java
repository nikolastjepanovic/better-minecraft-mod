package betterminecraft.shop;

import static betterminecraft.shop.Screens.button;
import static betterminecraft.shop.Screens.gray;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.jobs.Career;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.Mission;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.jobs.Missions;
import betterminecraft.jobs.Work;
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

/** The /jobs window: careers on top, today's missions below, and the one that is under way under them. */
final class JobsMenu extends ButtonMenu {
    private static final int[] CAREERS = {10, 11, 12, 14, 15, 16};
    private static final int[] MISSIONS = {29, 31, 33};
    private static final int CURRENT = 40;
    private static final int BACK = 45;
    private static final int STATUS = 49;
    private static final int HELP = 53;

    private final Careers careers;
    private final MissionBoard board;
    private final UUID id;
    /** The offers in the window. There are others once a new day begins. */
    private List<Mission> shown = new ArrayList<>();

    JobsMenu(int menu, Inventory inventory, ServerPlayer player, MinecraftServer server, Economy economy, Careers careers, MissionBoard board) {
        super(menu, inventory, player, server, economy, gray("Choose up to " + Career.MOST_AT_ONCE + " careers, and a mission for the thrill"));
        this.careers = careers;
        this.board = board;
        id = player.getUUID();
        redraw();
    }

    @Override
    protected void handle(int slot, boolean left, boolean shift) {
        if (slot == BACK) {
            open(() -> Screens.openShop(player, server, (String) null));
        } else if (slot == CURRENT && shift && !left && board.current(id) != null) {
            BetterMinecraftMod.MISSIONS.giveUp(player, board);
            status = gray("You gave up. It cost you nothing");
        } else if (left && !shift) {
            for (int i = 0; i < CAREERS.length; i++) {
                if (slot == CAREERS[i]) {
                    choose(Career.values()[i]);
                }
            }
            for (Mission offer : shown) {
                if (slot == place(offer)) {
                    if (offers().contains(offer)) {
                        begin(offer);
                    } else {
                        fail("A new day has begun. These are the new missions");
                    }
                    return;
                }
            }
        }
    }

    private List<Mission> offers() {
        return board.offers(id, Compat.now(server), kind -> Missions.isPossible(player, kind));
    }

    private static int place(Mission offer) {
        return MISSIONS[offer.level - 1];
    }

    private void choose(Career career) {
        if (careers.has(id, career)) {
            careers.leave(id, career);
            succeed(gray("You are no longer a " + career.title + ". Your level stays for when you come back"));
        } else if (careers.join(id, career)) {
            succeed(Compat.text("You are a " + career.title + " now. " + career.text, ChatFormatting.GREEN));
        } else {
            fail("You can have " + Career.MOST_AT_ONCE + " careers. Click one of yours to leave it");
        }
    }

    private void begin(Mission mission) {
        String problem = Missions.begin(player, board, mission);
        if (problem != null) {
            fail(problem);
        } else {
            succeed(Compat.text("Off you go! The bar at the top shows the way", ChatFormatting.GREEN));
        }
    }

    // --- drawing

    @Override
    protected void draw() {
        for (Career career : Career.values()) {
            slots.setItem(CAREERS[career.ordinal()], draw(career));
            if (careers.has(id, career)) {
                slots.setItem(CAREERS[career.ordinal()] + 9, button(Goods.item("lime_stained_glass_pane"), Compat.text(career.title, ChatFormatting.GREEN)));
            }
        }
        for (int place : MISSIONS) {
            slots.setItem(place, button(Goods.item("light_gray_stained_glass_pane"), gray("Taken"), gray("New missions in "
                + LoanTimer.time(Economy.DAY - Math.floorMod(Compat.now(server), Economy.DAY)))));
        }
        shown = offers();
        for (Mission offer : shown) {
            slots.setItem(place(offer), draw(offer, false));
        }
        Mission current = board.current(id);
        slots.setItem(CURRENT, current != null ? draw(current, true)
            : button(Goods.item("light_gray_stained_glass_pane"), gray("No mission under way"), gray("Click one of the three above")));
        slots.setItem(BACK, button(Items.OAK_DOOR, Compat.text("Back to the shop", ChatFormatting.AQUA)));
        slots.setItem(STATUS, button(Items.GOLD_INGOT, balance(), status));
        slots.setItem(HELP, button(Items.BOOK, Compat.text("How it works", ChatFormatting.AQUA),
            gray("Careers pay at once for what you do anyway."),
            gray("Every level pays 3% more and makes the perk better."),
            gray("Missions have no fee and no time limit. Failing costs nothing."),
            gray("Every Minecraft day (20 minutes) brings three new ones."),
            gray("Each one you finish also lets you borrow more."),
            gray("Missions finished: " + economy.missionsFinished(id))));
    }

    private ItemStack draw(Career career) {
        boolean mine = careers.has(id, career);
        int level = careers.level(id, career);
        long work = careers.work(id, career);
        List<Component> lines = new ArrayList<>();
        lines.add(gray(career.text));
        lines.add(Compat.text("Level " + level + " of " + Career.HIGHEST_LEVEL + ", " + (int) (100 * Career.progress(work)) + "% to the next", ChatFormatting.YELLOW));
        lines.add(Compat.text("Pay: " + Career.percent(level) + "%", ChatFormatting.GOLD));
        lines.add(Compat.text(career.perk, ChatFormatting.AQUA));
        lines.add(gray("Now: " + career.perkAt(level)));
        lines.add(mine ? Compat.text("Yours. Click to leave, your level stays", ChatFormatting.GREEN) : Compat.text("Click to join", ChatFormatting.YELLOW));
        ItemStack icon = new ItemStack(Goods.item(Work.icon(career)));
        return Compat.icon(icon, Compat.text(career.title, mine ? ChatFormatting.GREEN : ChatFormatting.WHITE), lines);
    }

    private ItemStack draw(Mission mission, boolean current) {
        List<Component> lines = new ArrayList<>();
        lines.add(gray(mission.kind.title));
        for (String sentence : mission.kind.text.split("(?<=\\.) ")) {
            lines.add(Compat.text(sentence, ChatFormatting.WHITE));
        }
        lines.add(Compat.text(mission.levelName(), mission.level == 1 ? ChatFormatting.GREEN : mission.level == 2 ? ChatFormatting.YELLOW : ChatFormatting.RED));
        lines.add(Compat.text("Reward: " + Money.format(mission.pay) + " and " + Missions.reward(mission), ChatFormatting.GOLD));
        if (current) {
            lines.add(Compat.text("Now: " + BetterMinecraftMod.MISSIONS.status(player, mission), ChatFormatting.AQUA));
            lines.add(gray("Shift+right-click to give up. It costs nothing"));
        } else {
            lines.add(Compat.text(board.current(id) == null ? "Click to begin" : "Finish your other mission first", ChatFormatting.GREEN));
        }
        return Compat.icon(new ItemStack(icon(mission.kind)), Compat.text(mission.title(), ChatFormatting.LIGHT_PURPLE), lines);
    }

    private static Item icon(Mission.Kind kind) {
        switch (kind) {
            case BOUNTY: return Items.CROSSBOW;
            case BEAST: return Items.BONE;
            case DELIVERY: return Items.CHEST;
            case TREASURE: return Items.FILLED_MAP;
            case DEFENSE: return Items.SHIELD;
            default: return Items.BARREL;
        }
    }
}
