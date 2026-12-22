package betterminecraft.power;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

/** Energy shields and radars. */
final class Guard {
    /** Monsters this far inside the shield did not walk in. They appeared there, and vanish. */
    private static final int EDGE = 4;
    /** Stronger ones, such as the Wither, are only pushed. */
    private static final float VANISH_HEALTH = 60;
    /** Creepers this far outside could still damage what is inside. */
    private static final int CREEPER_MARGIN = 7;
    private static final int WARNING_RANGE = 64;
    private static final int WARNING_PAUSE = 10;
    private static final String[] DIRECTIONS = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};

    private final Random random = new Random();
    private final Map<Device, Set<UUID>> known = new WeakHashMap<>();
    private List<Device> shields = new ArrayList<>();

    /** Takes note of the shields that have power for the next second. */
    void watch(List<Device> running) {
        shields = new ArrayList<>();
        for (Device device : running) {
            if (device.machine == Machine.SHIELD && device.active) {
                shields.add(device);
            }
        }
    }

    // --- shield

    /** Every tick, because monsters are fast. */
    void tick(int time) {
        for (Device shield : shields) {
            if (!shield.level.hasChunkAt(shield.pos)) {
                continue;
            }
            Vec3 center = Compat.center(shield.pos);
            for (Mob mob : shield.level.getEntitiesOfClass(Mob.class, Field.around(shield.pos, Machine.SHIELD_RADIUS + CREEPER_MARGIN))) {
                if (!Field.isMonster(mob)) {
                    continue;
                }
                Vec3 away = mob.getEyePosition(1).subtract(center);
                double distance = away.length();
                if (mob instanceof Creeper && distance < Machine.SHIELD_RADIUS + CREEPER_MARGIN) {
                    ((Creeper) mob).setSwellDir(-1);
                }
                if (distance < Machine.SHIELD_RADIUS - EDGE && mob.getMaxHealth() <= VANISH_HEALTH) {
                    Compat.sparks(shield.level, mob.getEyePosition(1).add(0, -1, 0), mob.getEyePosition(1));
                    Compat.vanish(mob);
                } else if (distance < Machine.SHIELD_RADIUS) {
                    Vec3 push = away.normalize().scale(0.7);
                    mob.setDeltaMovement(push.x, Math.max(0.1, push.y), push.z);
                }
            }
            if (time % 10 == 0) {
                dome(shield, center);
            }
        }
    }

    private void dome(Device shield, Vec3 center) {
        for (int i = 0; i < 40; i++) {
            Vec3 at = center.add(new Vec3(random.nextGaussian(), Math.abs(random.nextGaussian()), random.nextGaussian()).normalize().scale(Machine.SHIELD_RADIUS));
            shield.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    // --- radar

    /** Every second. */
    void scan(Device radar) {
        Vec3 center = Compat.center(radar.pos);
        List<Mob> found = new ArrayList<>();
        for (Mob mob : radar.level.getEntitiesOfClass(Mob.class, Field.around(radar.pos, Machine.RADAR_RANGE))) {
            // Not the ones in caves far below
            if (Field.isMonster(mob) && mob.distanceToSqr(center) <= Machine.RADAR_RANGE * Machine.RADAR_RANGE
                    && (Math.abs(mob.getEyePosition(1).y - center.y) < 5 || radar.level.canSeeSky(new BlockPos(floor(mob.getEyePosition(1).x),
                        floor(mob.getEyePosition(1).y), floor(mob.getEyePosition(1).z))))) {
                found.add(mob);
            }
        }
        found.sort(Comparator.comparingDouble(mob -> mob.distanceToSqr(center)));
        Set<UUID> before = known.getOrDefault(radar, new HashSet<>());
        Set<UUID> now = new HashSet<>();
        List<String> signals = new ArrayList<>();
        Mob closest = null;
        for (Mob mob : found) {
            Compat.glow(mob);
            signals.add(describe(mob, center));
            now.add(mob.getUUID());
            closest = closest == null && !before.contains(mob.getUUID()) ? mob : closest;
        }
        radar.signals = signals;
        if (closest != null && radar.progress < WARNING_PAUSE) {
            return; // they stay unknown, so the warning comes a little later
        }
        known.put(radar, now);
        if (closest == null) {
            return;
        }
        radar.progress = 0;
        String message = radar.label() + ": " + describe(closest, center) + (found.size() > 1 ? ", " + found.size() + " monsters in total" : "");
        for (ServerPlayer player : radar.level.getEntitiesOfClass(ServerPlayer.class, Field.around(radar.pos, WARNING_RANGE))) {
            Compat.tell(player, Compat.text(message, ChatFormatting.YELLOW));
            Compat.playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5F);
        }
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static String describe(Mob mob, Vec3 center) {
        Vec3 way = mob.getEyePosition(1).subtract(center);
        return mob.getName().getString() + ", " + Math.round(way.length()) + " blocks to the " + direction(way.x, way.z);
    }

    static String direction(double x, double z) {
        return DIRECTIONS[(int) Math.round(Math.toDegrees(Math.atan2(x, -z)) / 45 + 8) % 8];
    }
}
