package betterminecraft.jobs;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.inventory.ExtraSlots;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Runs the missions: where they lead, who waits there, and when they are over. Looks twice a second. */
public final class Missions {
    /** Carried by everybody who belongs to a mission. */
    static final String TAG = "bmm_mission";
    /** Marks the stolen goods of a heist. */
    private static final String STOLEN = "stolen goods";
    private static final String OVERWORLD = "minecraft:overworld";
    /** People appear when the player is this close. */
    private static final int NEAR = 44;
    private static final int LOOKS_PER_SECOND = 2;
    /** So long the next wave takes. */
    private static final int PAUSE = 8 * LOOKS_PER_SECOND;
    /** A defender may be this far away for {@link #PATIENCE} looks. */
    private static final int FAR = 100;
    private static final int PATIENCE = 30 * LOOKS_PER_SECOND;
    private static final int VILLAGE_RANGE = 1200;

    private static final double[] BANDIT_HEALTH = {20, 28, 40};
    private static final double[] BOSS_HEALTH = {80, 180, 350};
    private static final double[] BOSS_DAMAGE = {6, 9, 13};
    private static final double[] BEAST_SCALE = {2, 2.6, 3};
    private static final String[] METAL = {"iron", "diamond", "netherite"};
    private static final String[] TREASURE = {"shipwreck_treasure", "buried_treasure", "bastion_treasure"};
    private static final String[] CLUES = {
        "The old map says: go %s, where the ravens gather", "A torn page: \"I buried my best friend %s of here\"",
        "Scratched into a stone: go %s, and do not look back", "A bottle with a note: \"Walk %s until your feet hurt\""};
    private static final String[] DIRECTIONS = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};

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
    private final Map<UUID, Long> deaths = new HashMap<>();
    private MinecraftServer server;
    private long lastLook = -1;

    public void tick(MinecraftServer current, Economy economy, MissionBoard board) {
        if (server != current) {
            server = current;
            deaths.clear();
            lastLook = -1;
        }
        long now = Compat.now(current);
        if (now / 10 == lastLook) {
            return;
        }
        lastLook = now / 10;
        bars.values().removeIf(bar -> {
            boolean gone = current.getPlayerList().getPlayer(bar.player.getUUID()) != bar.player;
            if (gone) {
                bar.event.removeAllPlayers();
            }
            return gone;
        });
        sendAway(board);
        for (ServerPlayer player : current.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            long count = Compat.statistic(player, "deaths");
            boolean died = count > deaths.getOrDefault(id, count);
            deaths.put(id, count);
            if (died) {
                economy.died(id);
            }
            Mission mission = board.current(id);
            if (mission != null) {
                look(player, mission, economy, board, died);
                board.changed();
            }
            show(player, board.current(id));
        }
    }

    /** Those who are left over from missions that have ended. */
    private void sendAway(MissionBoard board) {
        for (UUID id : new ArrayList<>(board.leaving)) {
            Entity entity = Compat.find(server, id);
            if (entity != null) {
                Compat.puff((ServerLevel) entity.level(), entity);
                Compat.vanish(entity);
                board.leaving.remove(id);
                board.changed();
            }
        }
    }

    // --- beginning and ending

    /** What can be done where the player is. */
    public static boolean isPossible(ServerPlayer player, Mission.Kind kind) {
        return kind != Mission.Kind.DEFENSE || isOverworld(player) && village(player) != null;
    }

    private static BlockPos village(ServerPlayer player) {
        BlockPos village = Compat.village((ServerLevel) Compat.level(player), player.blockPosition());
        return village != null && Math.hypot(village.getX() - player.getX(), village.getZ() - player.getZ()) < VILLAGE_RANGE ? village : null;
    }

    private static boolean isOverworld(ServerPlayer player) {
        return Compat.dimension(Compat.level(player)).equals(OVERWORLD);
    }

    /** Null if it worked, otherwise what is wrong. */
    public static String begin(ServerPlayer player, MissionBoard board, Mission mission) {
        if (board.current(player.getUUID()) != null) {
            return "One mission at a time. Finish the other one or give it up";
        }
        if (!isOverworld(player)) {
            return "Missions begin in the Overworld";
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return "There are no bandits on Peaceful. Choose another difficulty";
        }
        int x = (int) Math.floor(player.getX());
        int z = (int) Math.floor(player.getZ());
        int[] to;
        switch (mission.kind) {
            case DEFENSE:
                BlockPos village = village(player);
                to = village == null ? null : new int[] {village.getX() + 8, village.getZ() + 8};
                break;
            case DELIVERY:
                to = place(level, x, z, 300 + 200 * mission.level, 400 + 200 * mission.level);
                break;
            case TREASURE:
                to = place(level, x, z, 120, 200);
                break;
            default:
                to = place(level, x, z, 200, 350);
        }
        if (to == null) {
            return mission.kind == Mission.Kind.DEFENSE ? "The village is too far away from here" : "There is no land near here. Try it somewhere else";
        }
        mission.x = to[0];
        mission.z = to[1];
        mission.startX = x;
        mission.startZ = z;
        board.begin(player.getUUID(), mission);
        Compat.tell(player, Compat.join(Compat.text(mission.title() + ". ", ChatFormatting.GOLD), Compat.text(mission.kind.text, ChatFormatting.WHITE)));
        if (mission.kind == Mission.Kind.TREASURE) {
            clue(player, mission, x, z);
        }
        return null;
    }

    /** Somewhere on land between two distances, or null. */
    private static int[] place(ServerLevel level, int x, int z, int least, int most) {
        for (int i = 0; i < 60; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            double distance = least + level.getRandom().nextDouble() * (most - least);
            int toX = x + (int) Math.round(Math.cos(angle) * distance);
            int toZ = z + (int) Math.round(Math.sin(angle) * distance);
            if (Compat.isInsideBorder(level, toX, toZ) && Compat.isLand(level, toX, toZ)) {
                return new int[] {toX, toZ};
            }
        }
        return null;
    }

    public void giveUp(ServerPlayer player, MissionBoard board) {
        Mission mission = board.current(player.getUUID());
        if (mission != null) {
            end(player, mission, board);
            Compat.tell(player, Compat.text("You gave up \"" + mission.title() + "\". It cost you nothing", ChatFormatting.GRAY));
        }
    }

    private void fail(ServerPlayer player, Mission mission, MissionBoard board, String reason) {
        end(player, mission, board);
        Compat.tell(player, Compat.text(mission.title() + ": failed. " + reason + ". It cost you nothing, try another one", ChatFormatting.RED));
        Compat.playSound(player, SoundEvents.VILLAGER_NO, 1);
    }

    private void finish(ServerPlayer player, Mission mission, Economy economy, MissionBoard board) {
        end(player, mission, board);
        long kept = economy.finishMission(player.getUUID(), mission.pay, mission.level, mission.title());
        Compat.give(player, new ItemStack(Compat.item(mission.item), mission.count));
        Compat.tell(player, Compat.join(Compat.text("Mission done: " + mission.title() + ". ", ChatFormatting.GREEN),
            Compat.text("You get " + Money.format(mission.pay) + " and " + reward(mission), ChatFormatting.GOLD),
            Compat.text(kept > 0 ? ". " + Money.format(kept) + " went to the bank" : "", ChatFormatting.RED)));
        Compat.playSound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value(), 1);
    }

    private void end(ServerPlayer player, Mission mission, MissionBoard board) {
        board.end(player.getUUID());
        ServerLevel level = server.overworld();
        for (String block : mission.blocks) { // only what still stands as it was put there
            String[] f = block.split(",");
            BlockPos pos = new BlockPos(Integer.parseInt(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]));
            if (Compat.id(level.getBlockState(pos).getBlock()).equals("minecraft:" + f[3])) {
                if (level.getBlockEntity(pos) instanceof Container box) {
                    stolen(box, true);
                    if (!box.isEmpty()) {
                        continue; // the player keeps something in it
                    }
                }
                level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
        stolen(player, true);
    }

    /** The reward in kind, such as "2 x Golden Apple". */
    public static String reward(Mission mission) {
        return mission.count + " x " + Compat.item(mission.item).getName(new ItemStack(Compat.item(mission.item))).getString();
    }

    // --- looking

    private void look(ServerPlayer player, Mission mission, Economy economy, MissionBoard board, boolean died) {
        if (died && (mission.kind == Mission.Kind.DELIVERY || mission.kind == Mission.Kind.DEFENSE)) {
            fail(player, mission, board, mission.kind == Mission.Kind.DELIVERY ? "You died and lost the parcel" : "You fell in the fight");
            return;
        }
        if (!isOverworld(player) || !player.isAlive()) {
            return;
        }
        ServerLevel level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL) { // the game takes them all away, and no others can come
            fail(player, mission, board, "There are no bandits on Peaceful");
            return;
        }
        double distance = Math.hypot(mission.x + 0.5 - player.getX(), mission.z + 0.5 - player.getZ());
        if (mission.lastDistance >= 0 && Math.abs(distance - mission.lastDistance) > 0.5) {
            mission.closer = distance < mission.lastDistance;
        }
        mission.lastDistance = distance;
        boolean there = distance < NEAR && level.isPositionEntityTicking(new BlockPos(mission.x, player.getBlockY(), mission.z));
        findLost(level, player, mission, board, there);
        switch (mission.kind) {
            case BOUNTY:
            case BEAST:
                if (hunt(level, player, mission, there)) {
                    finish(player, mission, economy, board);
                }
                break;
            case DELIVERY:
                if (deliver(level, player, mission, distance, there)) {
                    finish(player, mission, economy, board);
                }
                break;
            case TREASURE:
                if (dig(level, player, mission, distance)) {
                    finish(player, mission, economy, board);
                }
                break;
            case DEFENSE:
                mission.away = mission.step > 0 && distance > FAR ? mission.away + 1 : 0;
                if (mission.away > PATIENCE) {
                    fail(player, mission, board, "You left the village alone");
                } else if (mission.away == 1) {
                    Compat.tell(player, Compat.text("The village needs you! Come back within 30 seconds", ChatFormatting.RED));
                } else if (defend(level, player, mission, there)) {
                    finish(player, mission, economy, board);
                }
                break;
            default:
                if (steal(level, player, mission, there)) {
                    finish(player, mission, economy, board);
                }
        }
    }

    /** Somebody who should be here but is not, for example because the game took them away, counts as beaten after a while. */
    private void findLost(ServerLevel level, ServerPlayer player, Mission mission, MissionBoard board, boolean there) {
        Set<UUID> lost = new HashSet<>();
        for (UUID id : mission.enemies) {
            if (Compat.find(server, id) == null) {
                lost.add(id);
            }
        }
        if (!lost.isEmpty()) {
            findChanged(level, player, mission, board, lost);
        }
        mission.missing = there && !lost.isEmpty() ? mission.missing + 1 : 0;
        if (mission.missing > PATIENCE) {
            mission.enemies.removeAll(lost);
            board.leaving.addAll(lost);
            mission.missing = 0;
        }
    }

    /** A husk that drowns or a skeleton that freezes goes on as somebody new, with the same name. */
    private static void findChanged(ServerLevel level, ServerPlayer player, Mission mission, MissionBoard board, Set<UUID> lost) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FAR), mob -> mob.isAlive() && mob.entityTags().contains(TAG))) {
            UUID id = mob.getUUID();
            if (lost.isEmpty() || board.leaving.contains(id)
                    || board.all().values().stream().anyMatch(other -> other.enemies.contains(id) || id.equals(other.customer))) {
                continue;
            }
            boolean boss = lost.contains(mission.boss) && mob.hasCustomName() && mob.getCustomName().getString().equals(mission.name);
            UUID before = boss ? mission.boss : lost.stream().filter(one -> !one.equals(mission.boss)).findFirst().orElse(null);
            if (before != null) {
                lost.remove(before);
                mission.enemies.remove(before);
                mission.enemies.add(id);
                mission.boss = boss ? id : mission.boss;
            }
        }
    }

    /** True when the boss is dead. */
    private boolean hunt(ServerLevel level, ServerPlayer player, Mission mission, boolean there) {
        if (mission.step == 0) {
            if (there) {
                mission.step = 1;
                boss(level, mission);
                for (int i = 0; i < mission.level + 1; i++) {
                    boolean beast = mission.kind == Mission.Kind.BEAST;
                    if (!beast) {
                        bandit(level, mission, i, mission.x, mission.z, 7);
                    } else if (mission.subject.contains("spider") || mission.subject.equals("husk")) { // its young
                        enemy(level, mission, mission.subject, mission.x, mission.z, 7);
                    }
                }
                Compat.playSound(player, SoundEvents.RAID_HORN.value(), 1);
                Compat.tell(player, Compat.text(mission.name + " is close!", ChatFormatting.RED));
            }
            return false;
        }
        if (!mission.enemies.contains(mission.boss)) {
            return true;
        }
        Entity boss = Compat.find(server, mission.boss);
        if (boss != null && boss.level() == level) { // it may have moved
            mission.x = boss.getBlockX();
            mission.z = boss.getBlockZ();
        }
        chase(player, mission, 26);
        return false;
    }

    /** True when the customer has the parcel. */
    private boolean deliver(ServerLevel level, ServerPlayer player, Mission mission, double left, boolean there) {
        double all = Math.hypot(mission.x - mission.startX, mission.z - mission.startZ);
        if (mission.step < mission.steps() && !Compat.isFlying(player) && (left < NEAR || left < all * (1 - (mission.step + 1.0) / (mission.steps() + 1)))) {
            double x = player.getX() + (mission.x - player.getX()) / Math.max(1, left) * Math.min(16, left);
            double z = player.getZ() + (mission.z - player.getZ()) / Math.max(1, left) * Math.min(16, left);
            if (level.isPositionEntityTicking(new BlockPos((int) x, player.getBlockY(), (int) z))) {
                mission.step++;
                for (int i = 0; i < mission.level + 1; i++) {
                    bandit(level, mission, i, (int) x, (int) z, 5);
                }
                Compat.playSound(player, SoundEvents.RAID_HORN.value(), 1);
                Compat.tell(player, Compat.text("An ambush! They want the parcel", ChatFormatting.RED));
            }
        }
        chase(player, mission, 48);
        if (!there || mission.step < mission.steps() || near(player, mission, 32) > 0) {
            return false;
        }
        Entity customer = mission.customer == null ? null : Compat.find(server, mission.customer);
        if (mission.customer == null) {
            Mob villager = Compat.mob(level, "villager");
            put(level, villager, mission.x, mission.z);
            villager.setNoAi(true);
            villager.setPermanentlyInvulnerable(true);
            villager.setCustomName(Compat.text("Customer", ChatFormatting.GREEN));
            villager.setCustomNameVisible(true);
            mission.customer = villager.getUUID();
            return false;
        }
        return customer != null ? customer.distanceTo(player) < 4 : left < 4;
    }

    /** True when the chest is open. */
    private boolean dig(ServerLevel level, ServerPlayer player, Mission mission, double distance) {
        int last = mission.steps();
        if (mission.step < last - 1) {
            if (distance < 8) {
                mission.step++;
                int x = mission.x;
                int z = mission.z;
                int[] next = place(level, x, z, 110, 220);
                if (next != null) {
                    mission.x = next[0];
                    mission.z = next[1];
                    clue(player, mission, x, z);
                }
                Compat.playSound(player, SoundEvents.PLAYER_LEVELUP, 1.5F);
            }
            return false;
        }
        if (mission.step == last - 1) {
            if (distance < 14 && level.isPositionEntityTicking(new BlockPos(mission.x, player.getBlockY(), mission.z))) {
                mission.step = last;
                settle(level, mission);
                int top = mission.y;
                if (Compat.isWild(level.getBlockState(new BlockPos(mission.x, top - 1, mission.z)))
                        && Compat.isWild(level.getBlockState(new BlockPos(mission.x, top - 3, mission.z)))) {
                    mission.y = top - 3; // two blocks of earth on top
                }
                Compat.treasure(level, new BlockPos(mission.x, mission.y, mission.z), TREASURE[mission.level - 1]);
                for (int i = 0; i < mission.level + 2; i++) {
                    Mob guard = enemy(level, mission, i % 2 == 0 ? "husk" : "skeleton", mission.x, mission.z, 6);
                    guard.setCustomName(Compat.text("Cursed Guard", ChatFormatting.DARK_AQUA));
                    arm(guard, METAL[mission.level - 1], i % 2 == 0 ? METAL[mission.level - 1] + "_sword" : "bow", false);
                }
                Compat.playSound(player, SoundEvents.RAID_HORN.value(), 1);
                Compat.tell(player, Compat.text("This is it! Dig where the flames are. But something guards the treasure", ChatFormatting.GOLD));
            }
            return false;
        }
        chase(player, mission, 30);
        BlockPos chest = new BlockPos(mission.x, mission.y, mission.z);
        if (distance < 64) {
            Compat.flames(level, mission.x + 0.5, Compat.ground(level, mission.x, mission.z) + 0.2, mission.z + 0.5);
        }
        return mission.opened || level.isLoaded(chest) && !Compat.id(level.getBlockState(chest).getBlock()).equals("minecraft:chest");
    }

    private static void clue(ServerPlayer player, Mission mission, int fromX, int fromZ) {
        String text = String.format(CLUES[Math.floorMod(mission.x + mission.step, CLUES.length)], direction(mission.x - fromX, mission.z - fromZ));
        Compat.tell(player, Compat.join(Compat.text("Clue " + (mission.step + 1) + " of " + mission.steps() + ": ", ChatFormatting.GOLD),
            Compat.text(text, ChatFormatting.WHITE)));
    }

    static String direction(double x, double z) {
        return DIRECTIONS[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(-x, z)) / 45), 8)];
    }

    /** True when the last wave is beaten. */
    private boolean defend(ServerLevel level, ServerPlayer player, Mission mission, boolean there) {
        if (mission.step == 0 && !there) {
            return false;
        }
        if (!mission.enemies.isEmpty()) {
            mission.waited = 0;
            chase(player, mission, 60);
            return false;
        }
        if (mission.step >= mission.steps()) {
            return true;
        }
        if (mission.waited++ == 0) {
            Compat.tell(player, Compat.text(mission.step == 0 ? "You are here in time. They are coming!" : "Wave " + mission.step + " is beaten. Get ready!",
                ChatFormatting.GOLD));
        }
        if (mission.waited < PAUSE) {
            return false;
        }
        mission.waited = 0;
        mission.step++;
        double angle = level.getRandom().nextDouble() * Math.PI * 2;
        int x = mission.x + (int) (Math.cos(angle) * 26);
        int z = mission.z + (int) (Math.sin(angle) * 26);
        for (int i = 0; i < mission.level + 1 + mission.step; i++) {
            bandit(level, mission, i, x, z, 5);
        }
        if (mission.step == mission.steps()) {
            Mob chief = enemy(level, mission, mission.level == 3 ? "ravager" : "vindicator", x, z, 3);
            chief.setCustomName(Compat.text("Bandit Chief", ChatFormatting.RED));
            chief.setCustomNameVisible(true);
            strengthen(chief, BOSS_HEALTH[mission.level - 1] / 2, BOSS_DAMAGE[mission.level - 1]);
            mission.boss = chief.getUUID();
        }
        Compat.playSound(player, SoundEvents.RAID_HORN.value(), 1);
        return false;
    }

    /** True when the goods are back. */
    private boolean steal(ServerLevel level, ServerPlayer player, Mission mission, boolean there) {
        if (mission.step == 0) {
            if (there) {
                mission.step = 1;
                camp(level, mission);
                for (int i = 0; i < mission.level * 2 + 1; i++) {
                    bandit(level, mission, i, mission.x, mission.z, 9);
                }
                Compat.tell(player, Compat.text("There is the camp. " + mission.name + " is in the barrel by the fire", ChatFormatting.GOLD));
            }
            return false;
        }
        boolean has = stolen(player, false);
        if (mission.step == 1) {
            if (has) {
                mission.step = 2;
                for (int i = 0; i < mission.level + 1; i++) {
                    bandit(level, mission, i, mission.x, mission.z, 14);
                }
                mission.x = mission.startX;
                mission.z = mission.startZ;
                Compat.playSound(player, SoundEvents.RAID_HORN.value(), 1);
                Compat.tell(player, Compat.text("You have it, and they know! Run back to where you took the mission", ChatFormatting.RED));
            }
            return false;
        }
        chase(player, mission, 48);
        return has && Math.hypot(mission.startX + 0.5 - player.getX(), mission.startZ + 0.5 - player.getZ()) < 8;
    }

    /** Moves a little to somewhere flat and dry, if there is such a place. */
    private static void settle(ServerLevel level, Mission mission) {
        for (int i = 0; i < 40; i++) {
            int x = mission.x + level.getRandom().nextInt(25) - 12;
            int z = mission.z + level.getRandom().nextInt(25) - 12;
            int y = Compat.ground(level, x, z);
            boolean flat = true;
            for (int[] side : new int[][] {{3, 0}, {-3, 0}, {0, 3}, {0, -3}}) {
                flat &= Math.abs(Compat.ground(level, x + side[0], z + side[1]) - y) <= 1;
            }
            if (flat && Compat.isWild(level.getBlockState(new BlockPos(x, y - 1, z)))) {
                mission.x = x;
                mission.z = z;
                break;
            }
        }
        mission.y = Compat.ground(level, mission.x, mission.z);
    }

    private void camp(ServerLevel level, Mission mission) {
        settle(level, mission);
        block(level, mission, 0, 0, 0, "campfire");
        BlockPos barrel = block(level, mission, 2, 0, 0, "barrel");
        block(level, mission, -2, 0, 1, "hay_block");
        block(level, mission, -2, 0, 2, "hay_block");
        for (int z = -4; z <= -3; z++) { // a tent
            for (int y = 0; y < 2; y++) {
                block(level, mission, -2, y, z, "red_wool");
                block(level, mission, 1, y, z, "red_wool");
            }
            block(level, mission, -1, 2, z, "red_wool");
            block(level, mission, 0, 2, z, "red_wool");
        }
        ItemStack goods = new ItemStack(Compat.item(mission.subject));
        Compat.setMark(goods, STOLEN);
        Compat.icon(goods, Compat.text(mission.name, ChatFormatting.LIGHT_PURPLE), java.util.Collections.singletonList(
            Compat.text("Bring it back to where you took the mission", ChatFormatting.GRAY)));
        if (level.getBlockEntity(barrel) instanceof Container) {
            ((Container) level.getBlockEntity(barrel)).setItem(13, goods);
        } else { // no room for the barrel
            Block.popResource(level, barrel, goods);
        }
    }

    /** Puts up a part of the camp, but never in place of something that is there. */
    private static BlockPos block(ServerLevel level, Mission mission, int x, int y, int z, String id) {
        BlockPos pos = new BlockPos(mission.x + x, mission.y + y, mission.z + z);
        while (y == 0 && !level.getBlockState(pos).canBeReplaced() && pos.getY() < mission.y + 3) {
            pos = pos.above();
        }
        BlockState before = level.getBlockState(pos);
        if (before.canBeReplaced() && !Compat.hasBlockEntity(before)) {
            level.setBlock(pos, Compat.block(id).defaultBlockState(), 3);
            mission.blocks.add(pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + id);
        }
        return pos;
    }

    /** Whether the player has the goods of a heist. */
    private static boolean stolen(ServerPlayer player, boolean take) {
        return stolen(Compat.inventory(player), take) || stolen(ExtraSlots.of(player), take);
    }

    private static boolean stolen(Container container, boolean take) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (Compat.mark(container.getItem(slot)).equals(STOLEN)) {
                if (take) {
                    container.setItem(slot, ItemStack.EMPTY);
                }
                return true;
            }
        }
        return false;
    }

    // --- bandits and beasts

    private static void put(ServerLevel level, Mob mob, int x, int z) {
        mob.snapTo(x + 0.5, Compat.ground(level, x, z), z + 0.5, level.getRandom().nextFloat() * 360, 0);
        mob.setPersistenceRequired();
        mob.addTag(TAG);
        level.addFreshEntity(mob);
    }

    private static Mob enemy(ServerLevel level, Mission mission, String id, int x, int z, int around) {
        Mob mob = Compat.mob(level, id);
        if (mob instanceof Zombie) {
            ((Zombie) mob).setBaby(false);
        }
        Compat.attribute(mob, Attributes.FOLLOW_RANGE, 48);
        put(level, mob, x + level.getRandom().nextInt(2 * around + 1) - around, z + level.getRandom().nextInt(2 * around + 1) - around);
        mission.enemies.add(mob.getUUID());
        return mob;
    }

    /** @param number every second one fights with an axe, the others shoot */
    private static void bandit(ServerLevel level, Mission mission, int number, int x, int z, int around) {
        boolean shoots = number % 2 == 0;
        Mob mob = enemy(level, mission, shoots ? "pillager" : "vindicator", x, z, around);
        Compat.equip(mob, EquipmentSlot.MAINHAND, shoots ? "crossbow" : mission.level == 3 ? "diamond_axe" : "iron_axe");
        mob.setCustomName(Compat.text("Bandit", ChatFormatting.GRAY));
        strengthen(mob, BANDIT_HEALTH[mission.level - 1], 0);
    }

    private static void boss(ServerLevel level, Mission mission) {
        int step = mission.level - 1;
        Mob boss = enemy(level, mission, mission.subject, mission.x, mission.z, 1);
        boss.setCustomName(Compat.text(mission.name, ChatFormatting.RED));
        boss.setCustomNameVisible(true);
        if (mission.kind == Mission.Kind.BEAST) {
            boolean big = mission.subject.equals("ravager") || mission.subject.equals("iron_golem");
            Compat.attribute(boss, Attributes.SCALE, big ? 1 + step * 0.25 : BEAST_SCALE[step]);
            Compat.attribute(boss, Attributes.STEP_HEIGHT, 2);
            Compat.attribute(boss, Attributes.KNOCKBACK_RESISTANCE, 0.8);
        } else {
            arm(boss, METAL[step], mission.subject.equals("vindicator") ? METAL[step] + "_axe" : mission.subject.equals("skeleton")
                || mission.subject.equals("stray") ? "bow" : METAL[step] + "_sword", true);
        }
        strengthen(boss, BOSS_HEALTH[step], BOSS_DAMAGE[step]);
        mission.boss = boss.getUUID();
    }

    /** A helmet also keeps the sun off. */
    private static void arm(Mob mob, String metal, String weapon, boolean full) {
        Compat.equip(mob, EquipmentSlot.MAINHAND, weapon);
        Compat.equip(mob, EquipmentSlot.HEAD, metal + "_helmet");
        if (full) {
            Compat.equip(mob, EquipmentSlot.CHEST, metal + "_chestplate");
            Compat.equip(mob, EquipmentSlot.LEGS, metal + "_leggings");
            Compat.equip(mob, EquipmentSlot.FEET, metal + "_boots");
        }
    }

    private static void strengthen(Mob mob, double health, double damage) {
        Compat.attribute(mob, Attributes.MAX_HEALTH, health);
        mob.setHealth((float) health);
        if (damage > 0) {
            Compat.attribute(mob, Attributes.ATTACK_DAMAGE, damage);
        }
    }

    /** Sends everybody close enough after the player. The last ones shine through walls. */
    private void chase(ServerPlayer player, Mission mission, double range) {
        boolean prey = !player.isCreative() && !player.isSpectator();
        for (UUID id : mission.enemies) {
            Entity entity = Compat.find(server, id);
            if (!(entity instanceof Mob) || entity.level() != Compat.level(player)) {
                continue;
            }
            Mob mob = (Mob) entity;
            LivingEntity target = mob.getTarget();
            if (prey && (target == null || !target.isAlive()) && mob.distanceTo(player) < range) {
                mob.setTarget(player);
            }
            if (mission.kind == Mission.Kind.DEFENSE) {
                if (mob.getTarget() == null && Math.hypot(mob.getX() - mission.x, mob.getZ() - mission.z) > 12) {
                    mob.getNavigation().moveTo(mission.x, Compat.ground(server.overworld(), mission.x, mission.z), mission.z, 1);
                }
                if (mission.enemies.size() <= 3) {
                    Compat.glow(mob);
                }
            }
        }
    }

    /** How many are close to the player. */
    private int near(ServerPlayer player, Mission mission, double range) {
        int count = 0;
        for (UUID id : mission.enemies) {
            Entity entity = Compat.find(server, id);
            if (entity != null && entity.distanceTo(player) < range) {
                count++;
            }
        }
        return count;
    }

    // --- what the game tells

    /** Somebody died, no matter how. */
    public static void died(LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel) || !victim.entityTags().contains(TAG)) {
            return;
        }
        MissionBoard board = BetterMinecraftMod.missions(((ServerLevel) victim.level()).getServer());
        if (board != null) {
            board.all().values().forEach(mission -> mission.enemies.remove(victim.getUUID()));
            board.leaving.remove(victim.getUUID());
            board.changed();
        }
    }

    public static void looted(ServerPlayer player) {
        Mission mission = current(player);
        if (mission != null && mission.kind == Mission.Kind.TREASURE && mission.step == mission.steps()
                && Math.hypot(mission.x - player.getX(), mission.z - player.getZ()) < 8) {
            mission.opened = true;
        }
    }

    private static Mission current(ServerPlayer player) {
        MissionBoard board = BetterMinecraftMod.missions(((ServerLevel) Compat.level(player)).getServer());
        return board == null ? null : board.current(player.getUUID());
    }

    /** Parcels do not survive a teleporter. Otherwise nobody would need couriers. */
    public static boolean carriesParcel(ServerPlayer player) {
        Mission mission = current(player);
        return mission != null && mission.kind == Mission.Kind.DELIVERY;
    }

    // --- the bar at the top of the screen

    private void show(ServerPlayer player, Mission mission) {
        if (mission == null) {
            Bar bar = bars.remove(player.getUUID());
            if (bar != null) {
                bar.event.removeAllPlayers();
            }
            return;
        }
        ServerBossEvent bar = bars.computeIfAbsent(player.getUUID(), i -> new Bar(player)).event;
        boolean fight = !mission.enemies.isEmpty() && near(player, mission, 48) > 0;
        bar.setName(Compat.text(status(player, mission), fight ? ChatFormatting.RED : ChatFormatting.WHITE));
        bar.setColor(fight ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.BLUE);
        bar.setProgress(progress(mission));
    }

    public boolean isShown(UUID player) {
        return bars.containsKey(player);
    }

    private float progress(Mission mission) {
        Entity boss = mission.boss == null ? null : Compat.find(server, mission.boss);
        if (boss instanceof LivingEntity) {
            return Math.max(0, Math.min(1, ((LivingEntity) boss).getHealth() / ((LivingEntity) boss).getMaxHealth()));
        }
        return Math.max(0, Math.min(1, mission.step / (float) mission.steps()));
    }

    /** What to do now, in a few words. */
    public String status(ServerPlayer player, Mission mission) {
        if (!isOverworld(player)) {
            return mission.title() + ": back to the Overworld";
        }
        String way = way(player, mission.x, mission.z);
        switch (mission.kind) {
            case BOUNTY:
            case BEAST:
                Entity boss = mission.boss == null ? null : Compat.find(server, mission.boss);
                return boss == null || boss.distanceTo(player) > 48 ? mission.title() + ", " + way
                    : mission.name + "  " + Math.round(((LivingEntity) boss).getHealth()) + " health  " + way;
            case DELIVERY:
                int bandits = near(player, mission, 32);
                return bandits > 0 ? "Ambush! " + bandits + (bandits == 1 ? " bandit" : " bandits") + " left"
                    : mission.customer != null ? "Give the parcel to the customer, " + way : mission.title() + ", " + way;
            case TREASURE:
                return mission.step == mission.steps() ? "Dig up the chest where the flames are, " + way
                    : "Clue " + (mission.step + 1) + " of " + mission.steps() + ": " + Math.round(Math.max(0, mission.lastDistance)) + " blocks away, "
                        + (mission.closer ? "getting warmer" : "getting colder");
            case DEFENSE:
                return mission.step == 0 && mission.waited == 0 ? mission.title() + ", " + way
                    : mission.enemies.isEmpty() ? "Wave " + (mission.step + 1) + " of " + mission.steps() + " is coming"
                    : "Wave " + mission.step + " of " + mission.steps() + ": " + mission.enemies.size() + " left";
            default:
                return mission.step == 0 ? "The bandits' camp, " + way
                    : mission.step == 1 ? "Take " + mission.name + " out of the barrel, " + way
                    : stolen(player, false) ? "Bring it back, " + way : "Pick up " + mission.name + " again";
        }
    }

    private static String way(ServerPlayer player, int toX, int toZ) {
        double x = toX + 0.5 - player.getX();
        double z = toZ + 0.5 - player.getZ();
        return Math.round(Math.hypot(x, z)) + " blocks " + arrow(Math.toDegrees(Math.atan2(-x, z)) - player.getYRot());
    }

    /** @param degrees where it is, clockwise from where the player looks */
    static String arrow(double degrees) {
        return "\u2191\u2197\u2192\u2198\u2193\u2199\u2190\u2196".charAt(Math.floorMod(Math.round(degrees / 45), 8)) + "";
    }
}
