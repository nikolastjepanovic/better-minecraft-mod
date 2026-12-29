package betterminecraft.jobs;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Lets the play test put a mission anywhere and look into careers. */
public final class MobJobs {
    private MobJobs() {
    }

    private static MissionBoard board(ServerPlayer player) {
        return BetterMinecraftMod.missions(((ServerLevel) Compat.level(player)).getServer());
    }

    /** Begins a mission about this subject at this place, and not somewhere far away. */
    public static Mission begin(ServerPlayer player, Mission.Kind kind, int level, String subject, String name, int x, int z) {
        Mission mission = new Mission(kind, level, name, subject, 1000_00, "golden_apple", 2);
        mission.x = x;
        mission.z = z;
        mission.startX = player.getBlockX();
        mission.startZ = player.getBlockZ();
        board(player).begin(player.getUUID(), mission);
        return mission;
    }

    /** Begins one as a click does. Null if it worked, otherwise what is wrong. */
    public static String tryToBegin(ServerPlayer player, Mission.Kind kind, int level) {
        return Missions.begin(player, board(player), board(player).make(kind, level));
    }

    /** Looks since the player left the village alone. */
    public static int away(Mission mission) {
        return mission.away;
    }

    public static String[][] outlaws() {
        return MissionBoard.OUTLAWS;
    }

    public static String[][] beasts() {
        return MissionBoard.BEASTS;
    }

    /** As if this much of the time for somebody who is missing had passed. */
    public static void waited(Mission mission, int looks) {
        mission.missing = looks;
    }

    public static int missing(Mission mission) {
        return mission.missing;
    }

    public static UUID boss(Mission mission) {
        return mission.boss;
    }

    public static boolean isEnemy(Mission mission, Entity entity) {
        return mission.enemies.contains(entity.getUUID());
    }

    public static int enemies(Mission mission) {
        return mission.enemies.size();
    }

    public static void giveUp(ServerPlayer player) {
        BetterMinecraftMod.MISSIONS.giveUp(player, board(player));
    }

    public static Mission current(ServerPlayer player) {
        return board(player).current(player.getUUID());
    }

    /** What killing this one pays at level 1, in cents. */
    public static long hunting(Entity entity) {
        return Wages.hunting(Compat.id(entity).replace("minecraft:", ""), Compat.isMonster(entity));
    }

    public static boolean isBuilding(String id) {
        return Wages.isBuilding(id);
    }
}
