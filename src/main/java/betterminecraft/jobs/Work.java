package betterminecraft.jobs;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Pays players for what they do, and gives them the perks of their careers. */
public final class Work {
    /** Monsters that are killed closer together than this come from the same place. */
    private static final double SAME_PLACE = 24;
    /** So many are paid in full at one place. After that it is a farm, and pays {@link #FARM_SHARE} percent. */
    static final int FULL_PAY = 40;
    static final int FARM_SHARE = 20;
    /** So many births a day are paid in full, and the others like a farm. */
    static final int FULL_BIRTHS = 100;
    /** Ticks after which a place is fresh again. */
    private static final long FRESH = 12_000;
    /** Pay within this many ticks is shown as one sum. */
    private static final long TOGETHER = 40;

    private static final class Session {
        long fish = -1;
        /** What was placed but not broken again, for every building block, and the part of it that was paid. */
        long[] built;
        long[] paid;
        String land = "";
        double[] place;
        String dimension = "";
        int killsHere;
        long lastKill;
        long shown;
        long shownAt;
        long birthDay;
        int births;
        boolean watched;
    }

    private final Map<UUID, Session> sessions = new HashMap<>();
    private final List<String> building = new ArrayList<>();
    private MinecraftServer server;
    private long lastLook = -1;

    // --- once in a while

    public void tick(MinecraftServer current, Careers careers) {
        if (server != current) {
            server = current;
            sessions.clear();
            lastLook = -1;
        }
        long now = Compat.now(current) / 10;
        if (now == lastLook) {
            return;
        }
        lastLook = now;
        for (ServerPlayer player : current.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            Session session = session(player);
            if (!session.watched) {
                session.watched = true;
                watch(player, careers);
            }
            long fish = Compat.statistic(player, "fish_caught");
            if (session.fish >= 0 && fish > session.fish) {
                pay(player, Career.FISHER, Wages.FISH * (fish - session.fish));
            }
            session.fish = fish;
            if (!careers.has(id, Career.BUILDER)) {
                session.built = null;
            } else if (now % 2 == 0) {
                build(player, session);
            }
            if (careers.has(id, Career.EXPLORER)) {
                explore(player, session, careers, now);
            }
            perks(player, careers);
        }
    }

    private static void watch(ServerPlayer player, Careers careers) {
        for (Map<String, Long> wages : List.of(Wages.MINING, Wages.HARVEST)) {
            for (String block : wages.keySet()) {
                if (Compat.isItem(block)) {
                    careers.watch(player.getUUID(), block, Compat.used(player, block));
                }
            }
        }
    }

    /** A machine of this player has placed a block. */
    public static void placedFor(MinecraftServer server, UUID owner, BlockState state) {
        Careers careers = BetterMinecraftMod.careers(server);
        if (careers != null) {
            careers.placedFor(owner, Compat.id(state.getBlock()).replace("minecraft:", ""));
        }
    }

    private Session session(ServerPlayer player) {
        return sessions.computeIfAbsent(player.getUUID(), i -> new Session());
    }

    private void build(ServerPlayer player, Session session) {
        if (building.isEmpty()) {
            for (Item item : Compat.items()) {
                String id = Compat.id(item);
                if (id.startsWith("minecraft:") && Wages.isBuilding(id.substring(10)) && Compat.isBlock(id.substring(10))) {
                    building.add(id.substring(10));
                }
            }
        }
        boolean first = session.built == null;
        if (first) {
            session.built = new long[building.size()];
            session.paid = new long[building.size()];
        }
        long blocks = 0;
        for (int i = 0; i < session.built.length; i++) {
            long standing = Compat.used(player, building.get(i)) - Compat.mined(player, building.get(i));
            if (first) {
                session.built[i] = standing;
            } else if (standing - session.built[i] > session.paid[i]) { // breaking and placing again pays nothing
                blocks += standing - session.built[i] - session.paid[i];
                session.paid[i] = standing - session.built[i];
            }
        }
        if (blocks > 0) {
            pay(player, Career.BUILDER, Wages.BUILD * blocks);
        }
    }

    private static void explore(ServerPlayer player, Session session, Careers careers, long now) {
        UUID id = player.getUUID();
        String dimension = Compat.dimension(Compat.level(player)).replace("minecraft:", "");
        String land = dimension + "/" + Math.floorDiv((int) Math.floor(player.getX()), Wages.REGION) + "," + Math.floorDiv((int) Math.floor(player.getZ()), Wages.REGION);
        if (!land.equals(session.land)) {
            session.land = land;
            if (careers.find(id, land)) {
                pay(player, Career.EXPLORER, Wages.LAND);
            }
        }
        if (now % 4 == 0) {
            String biome = Compat.biome(player).replace("minecraft:", "");
            if (!biome.isEmpty() && careers.find(id, "biome/" + biome)) {
                pay(player, Career.EXPLORER, Wages.BIOME);
            }
            String structure = Compat.structure(player);
            if (structure != null && careers.find(id, "at/" + structure)) {
                pay(player, Career.EXPLORER, Wages.structure(structure.substring(0, structure.indexOf('@'))));
            }
        }
    }

    private static void perks(ServerPlayer player, Careers careers) {
        UUID id = player.getUUID();
        String held = Compat.id(player.getMainHandItem().getItem());
        int miner = careers.activeLevel(id, Career.MINER);
        if (miner >= 10 && held.endsWith("pickaxe")) {
            Compat.haste(player, miner >= 30 ? 1 : 0);
        }
        int fisher = careers.activeLevel(id, Career.FISHER);
        if (fisher > 0 && held.endsWith("fishing_rod")) {
            Compat.luck(player, Career.fishingLuck(fisher) - 1);
        }
        Compat.reach(player, Career.reach(careers.activeLevel(id, Career.BUILDER)));
        int explorer = careers.activeLevel(id, Career.EXPLORER);
        Compat.run(player, explorer == 0 ? 0 : Career.speed(explorer) / 100.0);
    }

    // --- what the game tells

    /** Null if the save file cannot be read. */
    private static Careers careers(ServerPlayer player) {
        return BetterMinecraftMod.careers(((ServerLevel) Compat.level(player)).getServer());
    }

    /** @param extra whether a super tool took this block along with another one */
    public static void broke(ServerPlayer player, BlockState state, BlockPos pos, boolean extra) {
        Careers careers = careers(player);
        String block = Compat.id(state.getBlock()).replace("minecraft:", "");
        Career career = Wages.MINING.containsKey(block) ? Career.MINER : Wages.HARVEST.containsKey(block) ? Career.FARMER : null;
        if (career == null || careers == null || !careers.has(player.getUUID(), career)) {
            return;
        }
        if (career == Career.FARMER && Compat.hasAge(state) && !block.equals("sugar_cane") && !block.equals("cactus")) {
            if (!Compat.isRipe(state)) {
                return;
            }
        } else if (Compat.isItem(block) && careers.wasPlaced(player.getUUID(), block, Compat.used(player, block))) {
            return;
        }
        if (career == Career.MINER) {
            if (!extra || Wages.isTreasure(block)) {
                pay(player, career, Wages.MINING.get(block));
            }
            return;
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        if (level.getRandom().nextInt(100) < Career.luck(careers.level(player.getUUID(), career))) {
            for (ItemStack drop : Compat.drops(state, level, pos)) {
                net.minecraft.world.level.block.Block.popResource(level, pos, drop);
            }
        }
        // A super tool fells a whole forest in minutes
        pay(player, career, extra ? Wages.HARVEST.get(block) * FARM_SHARE / 100 : Wages.HARVEST.get(block));
    }

    public static void killed(ServerPlayer player, Entity victim, DamageSource source) {
        Careers careers = careers(player);
        if (careers == null || !careers.has(player.getUUID(), Career.HUNTER)) {
            return;
        }
        long pay = Wages.hunting(Compat.id(victim).replace("minecraft:", ""), Compat.isMonster(victim));
        if (pay == 0) {
            return;
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        if (victim instanceof LivingEntity && level.getRandom().nextInt(100) < Career.luck(careers.level(player.getUUID(), Career.HUNTER))) {
            Compat.dropAgain((LivingEntity) victim, level, source);
        }
        boolean farm = !victim.entityTags().contains(Missions.TAG)
            && isFarm(BetterMinecraftMod.WORK.session(player), Compat.dimension(level), victim.getX(), victim.getZ(), Compat.now(level.getServer()));
        pay(player, Career.HUNTER, farm ? pay * FARM_SHARE / 100 : pay);
    }

    private static boolean isFarm(Session session, String dimension, double x, double z, long now) {
        if (session.place == null || !session.dimension.equals(dimension) || now - session.lastKill > FRESH
                || Math.hypot(x - session.place[0], z - session.place[1]) > SAME_PLACE) {
            session.place = new double[] {x, z};
            session.dimension = dimension;
            session.killsHere = 0;
        }
        session.lastKill = now;
        return ++session.killsHere > FULL_PAY;
    }

    public static void bred(ServerPlayer player) {
        Session session = BetterMinecraftMod.WORK.session(player);
        long day = Compat.now(((ServerLevel) Compat.level(player)).getServer()) / Economy.DAY;
        if (day != session.birthDay) {
            session.birthDay = day;
            session.births = 0;
        }
        pay(player, Career.FARMER, birth(++session.births));
    }

    /** @param number of this birth on its day, beginning with 1 */
    static long birth(int number) {
        return number > FULL_BIRTHS ? Wages.BREED * FARM_SHARE / 100 : Wages.BREED;
    }

    public static void tamed(ServerPlayer player) {
        pay(player, Career.FARMER, Wages.TAME);
    }

    /** @param table the name of the list that filled the chest, such as "chests/igloo_chest" */
    public static void looted(ServerPlayer player, String table) {
        if (table.startsWith("chests/")) {
            pay(player, Career.EXPLORER, Wages.CHEST);
        }
    }

    // --- paying

    /** @param cents what it is worth at level 1. Nothing happens if this is not one of the player's careers. */
    static void pay(ServerPlayer player, Career career, long cents) {
        Careers careers = careers(player);
        UUID id = player.getUUID();
        if (careers == null || !careers.has(id, career)) {
            return;
        }
        MinecraftServer server = ((ServerLevel) Compat.level(player)).getServer();
        Economy economy;
        try {
            economy = BetterMinecraftMod.economy(server);
        } catch (IOException e) {
            return; // the shop has said so already
        }
        int before = careers.level(id, career);
        long pay = careers.earn(id, career, cents);
        economy.earn(id, pay, "Work as " + career.withArticle(), icon(career));

        Session session = BetterMinecraftMod.WORK.session(player);
        long now = Compat.now(server);
        session.shown = now - session.shownAt <= TOGETHER ? session.shown + pay : pay;
        session.shownAt = now;
        int level = careers.level(id, career);
        Compat.hint(player, Compat.join(Compat.text("+" + Money.format(session.shown), ChatFormatting.GREEN),
            Compat.text("  " + career.title + " " + level + " (" + (int) (100 * Career.progress(careers.work(id, career))) + "%)", ChatFormatting.GRAY)));
        if (level > before) {
            long bonus = Career.bonus(before, level);
            economy.earn(id, bonus, "Level " + level + " as " + career.withArticle(), "experience_bottle");
            Compat.tell(player, Compat.join(Compat.text(career.title + " level " + level + "! ", ChatFormatting.GREEN),
                Compat.text("You get " + Money.format(bonus) + ", and work pays " + (Career.percent(level) - 100) + "% more than at first. ", ChatFormatting.GOLD),
                career.perkAt(level).equals(career.perkAt(before)) ? Compat.text("")
                    : Compat.text(career.perk.replaceAll("[:,].*| from level.*", "") + ": " + career.perkAt(level), ChatFormatting.AQUA)));
            Compat.playSound(player, SoundEvents.PLAYER_LEVELUP, 1);
        }
    }

    /** The item that stands for a career. */
    public static String icon(Career career) {
        switch (career) {
            case MINER: return "iron_pickaxe";
            case HUNTER: return "iron_sword";
            case FARMER: return "wheat";
            case FISHER: return "fishing_rod";
            case BUILDER: return "bricks";
            default: return "compass";
        }
    }
}
