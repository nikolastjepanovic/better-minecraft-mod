package betterminecraft.jobs;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Lets the play test begin any mission and look into it. */
public final class JobCheats {
    private JobCheats() {
    }

    private static MissionBoard board(ServerPlayer player) {
        return BetterMinecraftMod.missions(((ServerLevel) Compat.level(player)).getServer());
    }

    public static Mission begin(ServerPlayer player, Mission.Kind kind, int level) {
        Mission mission = board(player).make(kind, level);
        String problem = Missions.begin(player, board(player), mission);
        if (problem != null) {
            throw new AssertionError(kind + ": " + problem);
        }
        return mission;
    }

    public static int step(Mission mission) {
        return mission.step;
    }

    public static int steps(Mission mission) {
        return mission.steps();
    }

    public static int x(Mission mission) {
        return mission.x;
    }

    public static int z(Mission mission) {
        return mission.z;
    }

    public static BlockPos chest(Mission mission) {
        return new BlockPos(mission.x, mission.y, mission.z);
    }

    public static BlockPos start(Mission mission) {
        return new BlockPos(mission.startX, 0, mission.startZ);
    }

    public static List<String> blocks(Mission mission) {
        return new ArrayList<>(mission.blocks);
    }

    /** Those who are in the world now. */
    public static List<LivingEntity> enemies(ServerPlayer player, Mission mission) {
        List<LivingEntity> found = new ArrayList<>();
        mission.enemies.forEach(id -> {
            Entity entity = Compat.find(((ServerLevel) Compat.level(player)).getServer(), id);
            if (entity instanceof LivingEntity) {
                found.add((LivingEntity) entity);
            }
        });
        return found;
    }

    public static Entity boss(ServerPlayer player, Mission mission) {
        return mission.boss == null ? null : Compat.find(((ServerLevel) Compat.level(player)).getServer(), mission.boss);
    }

    public static Entity customer(ServerPlayer player, Mission mission) {
        return mission.customer == null ? null : Compat.find(((ServerLevel) Compat.level(player)).getServer(), mission.customer);
    }

    public static int left(ServerPlayer player) {
        return board(player).leaving.size();
    }

    /** Structures in the list of wages that this world does not have. */
    public static List<String> unknownStructures(ServerPlayer player) {
        TreeSet<String> names = new TreeSet<>(Wages.STRUCTURES.keySet());
        Compat.level(player).registryAccess().lookupOrThrow(Registries.STRUCTURE).listElementIds().forEach(key -> names.remove(key.identifier().getPath()));
        return new ArrayList<>(names);
    }
}
