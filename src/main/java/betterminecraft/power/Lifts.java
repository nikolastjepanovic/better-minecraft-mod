package betterminecraft.power;

import betterminecraft.Compat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Moves players between elevators above each other: jump to go up, sneak to go down. */
final class Lifts {
    private static final int PAUSE = 10;

    private final PowerGrid grid;
    private final Map<UUID, Device> standing = new HashMap<>();
    private final Map<UUID, Integer> ready = new HashMap<>();
    private final Set<UUID> sneaking = new HashSet<>();

    Lifts(PowerGrid grid) {
        this.grid = grid;
    }

    /** Every tick, because a jump is over quickly. */
    void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (Drone.isFlying(player)) {
                continue;
            }
            UUID id = player.getUUID();
            if (player.isPassenger()) { // getting on a horse is no jump
                standing.remove(id);
                continue;
            }
            Vec3 eyes = player.getEyePosition(1);
            double feet = Compat.feet(player);
            BlockPos below = new BlockPos((int) Math.floor(eyes.x), (int) Math.floor(feet - 0.01), (int) Math.floor(eyes.z));
            Device floor = grid.at(Compat.level(player), below);
            boolean onLift = floor != null && floor.machine == Machine.ELEVATOR && feet - below.getY() - 1 < 0.05;
            Device last = onLift ? floor : standing.get(id);
            boolean sneaks = Compat.isSneaking(player);
            boolean startsSneaking = sneaks ? sneaking.add(id) : sneaking.remove(id) && false;
            if (last == null) {
                continue;
            }
            double height = feet - last.pos.getY() - 1;
            boolean above = below.getX() == last.pos.getX() && below.getZ() == last.pos.getZ() && height < 1.5 && height > -0.05;
            if (!above || grid.at(Compat.level(player), last.pos) != last) {
                standing.remove(id);
                continue;
            }
            standing.put(id, last);
            if (server.getTickCount() >= ready.getOrDefault(id, 0) && (height > 0.2 || onLift && startsSneaking)) {
                ready.put(id, server.getTickCount() + PAUSE);
                standing.remove(id);
                ride(player, last, height > 0.2);
            }
        }
    }

    private void ride(ServerPlayer player, Device from, boolean up) {
        ServerLevel level = (ServerLevel) Compat.level(player);
        Device to = null;
        for (Device device : grid.devices(level)) {
            int distance = (device.pos.getY() - from.pos.getY()) * (up ? 1 : -1);
            if (device.machine == Machine.ELEVATOR && device.pos.getX() == from.pos.getX() && device.pos.getZ() == from.pos.getZ()
                    && distance > 0 && (to == null || distance < Math.abs(to.pos.getY() - from.pos.getY()))) {
                to = device;
            }
        }
        if (to == null) {
            return;
        }
        if (!from.enabled || from.energy < Machine.ELEVATOR_USE) {
            Compat.tell(player, Compat.text("The elevator has no power", ChatFormatting.RED));
        } else if (!isFree(level, to.pos.above()) || !isFree(level, to.pos.above().above())) {
            Compat.tell(player, Compat.text("The next floor is blocked", ChatFormatting.RED));
        } else {
            from.energy -= Machine.ELEVATOR_USE;
            grid.changed();
            Vec3 eyes = player.getEyePosition(1);
            player.fallDistance = 0;
            Compat.teleport(player, level, eyes.x, to.pos.getY() + 1, eyes.z);
            Compat.playSound(player, SoundEvents.ENDERMAN_TELEPORT, up ? 1.5F : 0.8F);
        }
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
