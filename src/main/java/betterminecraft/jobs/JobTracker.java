package betterminecraft.jobs;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.PowerItems;
import betterminecraft.shop.Goods;
import betterminecraft.shop.LoanTimer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Watches the jobs that players have taken.
 *
 * <p>Most of it is a look at the statistics that the game keeps anyway, twice a second and only for players with a job.
 * The rest is told by the mixins when it happens.
 */
public final class JobTracker {
    private static final String OVERWORLD = "minecraft:overworld";
    /** Places have to be this far from where the job was taken. */
    private static final int FAR_BIOME = 500;
    private static final int FAR_STRUCTURE = 300;
    /** A parcel is delivered this close to the destination. */
    private static final int DELIVERED = 25;
    /** Nobody flies this far in half a second. It was a teleport. */
    private static final double JUMP = 60;
    /** Main inventory and hotbar, without armor and off-hand. */
    private static final int INVENTORY_SLOTS = 36;

    private static final class Bar {
        final ServerPlayer player;
        final ServerBossEvent event;

        Bar(ServerPlayer player) {
            this.player = player;
            event = new ServerBossEvent(UUID.randomUUID(), Compat.text(""), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
            event.addPlayer(player);
        }
    }

    private final Map<UUID, Bar> bars = new HashMap<>();
    private final Map<UUID, double[]> positions = new HashMap<>();
    private final Map<UUID, Long> deaths = new HashMap<>();
    private long lastLook = -1;

    // --- looking

    public void tick(MinecraftServer server, Economy economy, JobBoard board) {
        long now = Compat.now(server);
        if (now / 10 == lastLook) {
            return;
        }
        lastLook = now / 10;
        bars.values().removeIf(bar -> {
            boolean gone = server.getPlayerList().getPlayer(bar.player.getUUID()) != bar.player;
            if (gone) {
                bar.event.removeAllPlayers();
            }
            return gone;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            long died = Compat.statistic(player, "deaths");
            if (died > deaths.getOrDefault(id, died)) {
                economy.died(id);
            }
            deaths.put(id, died);
            if (!board.contracts(id).isEmpty()) {
                double[] flown = flown(player);
                for (Contract contract : new ArrayList<>(board.contracts(id))) {
                    look(player, contract, economy, board, now, flown[0], flown[1] > 0);
                }
            }
            show(player, board, now);
        }
    }

    private void look(ServerPlayer player, Contract contract, Economy economy, JobBoard board, long now, double flown, boolean flies) {
        Job job = contract.job;
        if (flies && (job.target.equals("fly") || job.rule == Job.Rule.NOFLY)) {
            contract.count += job.target.equals("fly") ? Math.round(flown * 100) : 1;
            board.changed();
        }
        contract.progress = progress(player, contract, now);
        String broken = broken(player, contract);
        if (broken != null) {
            fail(player, contract, economy, board, broken);
        } else if (contract.progress >= contract.amount && job.goal != Job.Goal.SUPPLY) {
            finish(player, contract, economy, board);
        } else if (now >= contract.deadline) {
            fail(player, contract, economy, board, "The time is up");
        }
    }

    /** How far the player has moved through the air since the last look, and whether it was flying. */
    private double[] flown(ServerPlayer player) {
        double[] here = {player.getX(), player.getY(), player.getZ(), Compat.isFlying(player) ? 1 : 0};
        double[] before = positions.put(player.getUUID(), here);
        double way = before == null || before[3] == 0 || here[3] == 0 ? 0 : Math.hypot(here[0] - before[0], here[2] - before[2]);
        return new double[] {way < JUMP ? way : 0, here[3]};
    }

    // --- progress

    /** What the player's statistics say about the goal of a job. */
    private static long statistics(ServerPlayer player, Job job) {
        long sum = 0;
        switch (job.goal) {
            case MINE:
            case BUILD:
                for (String block : job.targets()) { // blocks that were placed and broken again do not count
                    sum += Compat.mined(player, block) - Compat.used(player, block);
                }
                return job.goal == Job.Goal.MINE ? sum : -sum;
            case PLANT:
            case USE:
                for (String item : job.targets()) {
                    sum += Compat.used(player, item);
                }
                return sum;
            case STAT:
                return Compat.statistic(player, job.target);
            case DISTANCE:
                return job.target.equals("fly") ? 0 : Compat.statistic(player, job.target);
            default:
                return 0;
        }
    }

    private static long progress(ServerPlayer player, Contract contract, long now) {
        Job job = contract.job;
        ServerLevel level = (ServerLevel) Compat.level(player);
        boolean reached = contract.progress > 0;
        switch (job.goal) {
            case SUPPLY:
                return Math.max(0, count(player, contract) - (contract.needed() - contract.amount));
            case DELIVER:
                double left = Math.hypot(contract.toX - player.getX(), contract.toZ - player.getZ());
                boolean arrived = left <= DELIVERED && Compat.dimension(level).equals(OVERWORLD);
                return arrived ? contract.amount : Math.max(0, Math.min(contract.amount - 1, Math.round(contract.amount - left)));
            case BIOME:
                return reached || now % 40 < 10 && isFar(player, contract, FAR_BIOME) && Compat.biome(player).equals("minecraft:" + job.target) ? 1 : 0;
            case STRUCTURE:
                return reached || now % 40 < 10 && isFar(player, contract, FAR_STRUCTURE) && Compat.isInStructure(player, job.target) ? 1 : 0;
            case HEIGHT:
                int height = Integer.parseInt(job.target);
                return Compat.dimension(level).equals(OVERWORLD) && (height > 0 ? player.getY() >= height : player.getY() <= height) ? 1 : 0;
            case DISTANCE:
                return (statistics(player, job) - contract.base + contract.count) / 100;
            default:
                return statistics(player, job) - contract.base + contract.count;
        }
    }

    private static boolean isFar(ServerPlayer player, Contract contract, int blocks) {
        return contract.isFar(Compat.dimension(Compat.level(player)), player.getX(), player.getZ(), blocks);
    }

    private static long rule(ServerPlayer player, Job.Rule rule) {
        switch (rule) {
            case UNHURT:
                return Compat.statistic(player, "damage_taken");
            case QUIET:
                return Compat.statistic(player, "mob_kills");
            case NOJUMP:
                return Compat.statistic(player, "jump");
            case NOSPRINT:
                return Compat.statistic(player, "sprint_one_cm");
            case DRY:
                return Compat.statistic(player, "swim_one_cm") + Compat.statistic(player, "walk_under_water_one_cm")
                    + Compat.statistic(player, "walk_on_water_one_cm");
            default:
                return 0;
        }
    }

    /** Null if everything is fine. */
    private static String broken(ServerPlayer player, Contract contract) {
        long more = rule(player, contract.job.rule) - contract.ruleBase;
        switch (contract.job.rule) {
            case UNHURT:
                if (more > 0) {
                    return "You took damage";
                }
                break;
            case QUIET:
                if (more > 0) {
                    return "You killed something";
                }
                break;
            case NOJUMP:
                if (more > JobRules.JUMPS) {
                    return "You jumped too often";
                }
                break;
            case NOSPRINT:
                if (more > JobRules.SPRINT * 100) {
                    return "You sprinted";
                }
                break;
            case DRY:
                if (more > JobRules.SWIM * 100) {
                    return "It got wet";
                }
                break;
            case OVERWORLD:
                if (!Compat.dimension(Compat.level(player)).equals(OVERWORLD)) {
                    return "You left the Overworld";
                }
                break;
            case NOFLY:
                if (contract.count > JobRules.FLIGHT) {
                    return "You flew";
                }
                break;
            default:
                break;
        }
        return contract.job.goal == Job.Goal.DELIVER && Compat.statistic(player, "deaths") > contract.deathBase
            ? "You died and lost the parcel" : null;
    }

    // --- what the game tells

    private interface Match {
        boolean test(Contract contract);
    }

    private static void count(ServerPlayer player, Match match) {
        JobBoard board = BetterMinecraftMod.jobs(((ServerLevel) Compat.level(player)).getServer());
        if (board == null) {
            return;
        }
        for (Contract contract : board.contracts(player.getUUID())) {
            if (match.test(contract)) {
                contract.count++;
                board.changed();
            }
        }
    }

    private static boolean isTarget(Job job, Entity entity) {
        String id = Compat.id(entity).replace("minecraft:", "");
        for (String target : job.targets()) {
            if (target.equals(id) || target.equals("any") || target.equals("monster") && Compat.isMonster(entity)) {
                return true;
            }
        }
        return false;
    }

    /** @param weapon what the damage was done with, also from a distance */
    public static void killed(ServerPlayer player, Entity victim, ItemStack weapon, boolean direct) {
        count(player, c -> c.job.goal == Job.Goal.KILL && isTarget(c.job, victim) && isWay(player, c.job.way(), weapon, direct));
    }

    private static boolean isWay(ServerPlayer player, String way, ItemStack weapon, boolean direct) {
        ServerLevel level = (ServerLevel) Compat.level(player);
        switch (way) {
            case "":
                return true;
            case "hand":
                return direct && player.getMainHandItem().isEmpty();
            case "riding":
                return player.isPassenger();
            case "sneaking":
                return Compat.isSneaking(player);
            case "naked":
                return !Compat.wearsArmor(player);
            case "night":
                return Compat.dimension(level).equals(OVERWORLD) && !Compat.isDay(level);
            case "day":
                return Compat.dimension(level).equals(OVERWORLD) && Compat.isDay(level);
            case "rain":
                return level.isRaining() && Compat.dimension(level).equals(OVERWORLD);
            case "deep":
                return player.getY() < 0;
            case "high":
                return player.getY() > 120 && Compat.dimension(level).equals(OVERWORLD);
            default:
                if (weapon == null || weapon.isEmpty()) {
                    return false;
                }
                String id = Compat.id(weapon.getItem());
                return id.equals("minecraft:" + way) || id.endsWith("_" + way);
        }
    }

    public static void bred(ServerPlayer player, Entity parent, Entity child) {
        count(player, c -> c.job.goal == Job.Goal.BREED && isTarget(c.job, child == null ? parent : child));
    }

    public static void tamed(ServerPlayer player, Entity animal) {
        count(player, c -> c.job.goal == Job.Goal.TAME && isTarget(c.job, animal));
    }

    /** @param table the name of the list that filled the chest, such as "chests/igloo_chest" */
    public static void looted(ServerPlayer player, String table) {
        count(player, c -> c.job.goal == Job.Goal.LOOT && table.startsWith("chests/")
            && table.substring("chests/".length()).matches(c.job.target));
    }

    /** Planting something and digging it up again does not count. Harvesting what is ripe is fine. */
    public static void broke(ServerPlayer player, BlockState state) {
        JobBoard board = BetterMinecraftMod.jobs(((ServerLevel) Compat.level(player)).getServer());
        if (board == null || board.contracts(player.getUUID()).isEmpty()) {
            return;
        }
        String id = Compat.id(state.getBlock()).replace("minecraft:", "");
        for (Contract contract : board.contracts(player.getUUID())) {
            if (contract.job.goal == Job.Goal.PLANT && id.equals(contract.job.plantedBlock()) && !Compat.isRipe(state)
                    && progress(player, contract, 1) > 0) {
                contract.count--;
                board.changed();
            }
        }
    }

    // --- taking and ending jobs

    /** Whether the player has got far enough for a job, and the running version has what it is about. */
    public static boolean isPossible(ServerPlayer player, Job job) {
        if (job.goal == Job.Goal.SUPPLY && (Goods.item(job.target) == null || !Offer.price(job).buyable)) {
            return false;
        }
        switch (job.need) {
            case "":
                return true;
            case "iron":
                return Compat.hasAdvancement(player, "story/smelt_iron");
            case "diamond":
                return Compat.hasAdvancement(player, "story/mine_diamond");
            case "nether":
                return Compat.hasAdvancement(player, "story/enter_the_nether");
            case "end":
                return Compat.hasAdvancement(player, "story/enter_the_end");
            case "elytra":
                return Compat.hasAdvancement(player, "end/elytra");
            case "flight":
                return PowerItems.canFly(player);
            default:
                return Compat.pickedUp(player, job.need) > 0;
        }
    }

    public static List<Offer> offers(ServerPlayer player, JobBoard board, Job.Type type, long now) {
        return board.offers(player.getUUID(), type, now, job -> isPossible(player, job), job -> statistics(player, job));
    }

    /** Null if it worked, otherwise what is wrong. */
    public static String accept(ServerPlayer player, JobBoard board, Economy economy, Offer offer, long now) {
        Job job = offer.job;
        ServerLevel level = (ServerLevel) Compat.level(player);
        if (offer.isTaken()) {
            return "You have taken this job already";
        }
        if (board.contracts(player.getUUID()).size() >= JobBoard.MOST_AT_ONCE) {
            return "You can have " + JobBoard.MOST_AT_ONCE + " jobs at once. Finish one first";
        }
        if ((job.goal == Job.Goal.DELIVER || job.rule == Job.Rule.OVERWORLD) && !Compat.dimension(level).equals(OVERWORLD)) {
            return "You can only take this job in the Overworld";
        }
        Contract contract = board.accept(player.getUUID(), offer, economy, now, Compat.dimension(level),
            (int) Math.floor(player.getX()), (int) Math.floor(player.getZ()));
        if (contract == null) {
            return "You need " + Money.format(offer.fee) + " for the entry fee";
        }
        // Blocks that were placed after the offer was made have to be mined on top of the others.
        long base = statistics(player, job);
        contract.base = job.goal == Job.Goal.MINE ? Math.max(base, offer.base) : base;
        contract.ruleBase = rule(player, job.rule);
        contract.deathBase = Compat.statistic(player, "deaths");
        if (job.goal == Job.Goal.DELIVER) {
            aim(level, contract);
        }
        contract.progress = progress(player, contract, 1);
        return null;
    }

    /** Picks the destination of a parcel, inside the world border. */
    private static void aim(ServerLevel level, Contract contract) {
        for (int i = 0; i < 20; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            contract.toX = contract.x + (int) Math.round(Math.cos(angle) * contract.amount);
            contract.toZ = contract.z + (int) Math.round(Math.sin(angle) * contract.amount);
            if (Compat.isInsideBorder(level, contract.toX, contract.toZ)) {
                return;
            }
        }
        contract.toX = 0;
        contract.toZ = 0;
    }

    private static void finish(ServerPlayer player, Contract contract, Economy economy, JobBoard board) {
        long kept = board.finish(player.getUUID(), contract, economy);
        long now = contract.pay - contract.pay / 2;
        Compat.tell(player, Compat.join(Compat.text("Job \"" + contract.job.title + "\" done. ", ChatFormatting.GREEN),
            Compat.text("You get " + Money.format(now) + " and your fee of " + Money.format(contract.fee) + " back. The other "
                + Money.format(contract.pay / 2) + " come on payday", ChatFormatting.GOLD),
            Compat.text(kept > 0 ? ". " + Money.format(kept) + " went to the bank" : "", ChatFormatting.RED)));
        Compat.playSound(player, SoundEvents.PLAYER_LEVELUP, 1);
    }

    private static void fail(ServerPlayer player, Contract contract, Economy economy, JobBoard board, String reason) {
        board.fail(player.getUUID(), contract, economy);
        Compat.tell(player, Compat.text("Job \"" + contract.job.title + "\" failed. " + reason + ". Your fee of " + Money.format(contract.fee)
            + " is lost", ChatFormatting.RED));
        Compat.playSound(player, SoundEvents.VILLAGER_NO, 1);
    }

    public static void giveUp(ServerPlayer player, Contract contract, Economy economy, JobBoard board) {
        fail(player, contract, economy, board, "You gave up");
    }

    /** Takes the goods of a supply job. Null if it worked, otherwise what is wrong. */
    public static String handIn(ServerPlayer player, Contract contract, Economy economy, JobBoard board) {
        int missing = contract.needed() - count(player, contract);
        if (missing > 0) {
            return missing + " missing. Things with a name, damage or enchantments do not count";
        }
        Item item = Goods.item(contract.job.target);
        Inventory inventory = Compat.inventory(player);
        int left = contract.amount;
        for (int slot = 0; slot < INVENTORY_SLOTS && left > 0; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() == item && Goods.isPlain(stack)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        finish(player, contract, economy, board);
        return null;
    }

    private static int count(ServerPlayer player, Contract contract) {
        Item item = Goods.item(contract.job.target);
        Inventory inventory = Compat.inventory(player);
        int count = 0;
        for (int slot = 0; slot < INVENTORY_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() == item && Goods.isPlain(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Parcels do not survive a teleporter. Otherwise nobody would need couriers. */
    public static boolean carriesParcel(ServerPlayer player) {
        JobBoard board = BetterMinecraftMod.jobs(((ServerLevel) Compat.level(player)).getServer());
        return board != null && board.contracts(player.getUUID()).stream().anyMatch(c -> c.job.goal == Job.Goal.DELIVER);
    }

    // --- the bar at the top of the screen

    private void show(ServerPlayer player, JobBoard board, long now) {
        Contract contract = board.watched(player.getUUID());
        if (contract == null) {
            Bar bar = bars.remove(player.getUUID());
            if (bar != null) {
                bar.event.removeAllPlayers();
            }
            return;
        }
        ServerBossEvent bar = bars.computeIfAbsent(player.getUUID(), i -> new Bar(player)).event;
        long left = Math.max(0, contract.deadline - now);
        boolean hurry = left < 3 * 1200;
        bar.setName(Compat.text(contract.job.title + ": " + status(player, contract) + "  (" + LoanTimer.time(left) + ")",
            hurry ? ChatFormatting.RED : ChatFormatting.WHITE));
        bar.setColor(hurry ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.BLUE);
        bar.setProgress(contract.progress() / (float) contract.amount);
    }

    public boolean isShown(UUID player) {
        return bars.containsKey(player);
    }

    /** How far the job is, in a few words. */
    public static String status(ServerPlayer player, Contract contract) {
        switch (contract.job.goal) {
            case DELIVER:
                double x = contract.toX - player.getX();
                double z = contract.toZ - player.getZ();
                if (!Compat.dimension(Compat.level(player)).equals(OVERWORLD)) {
                    return "to " + contract.toX + ", " + contract.toZ + " in the Overworld";
                }
                return Math.round(Math.hypot(x, z)) + " blocks " + arrow(Math.toDegrees(Math.atan2(-x, z)) - player.getYRot())
                    + " to " + contract.toX + ", " + contract.toZ;
            case BIOME:
            case STRUCTURE:
            case HEIGHT:
                return contract.job.describe(contract.amount);
            case SUPPLY:
                return contract.progress() >= contract.amount ? "hand it in with /jobs" : contract.progress() + " / " + contract.amount;
            default:
                return String.format(java.util.Locale.ROOT, "%,d / %,d", contract.progress(), contract.amount);
        }
    }

    /** @param degrees where it is, clockwise from where the player looks */
    static String arrow(double degrees) {
        return "\u2191\u2197\u2192\u2198\u2193\u2199\u2190\u2196".charAt(Math.floorMod(Math.round(degrees / 45), 8)) + "";
    }
}
