package betterminecraft.furniture;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

/** Lets players sit down. What they really ride is something invisible that is gone as soon as they stand up. */
public final class Seat {
    private static final String TAG = "bmm_seat";
    private static final int CHECK_TICKS = 5;

    /** @param block what the seat belongs to, or null if it is only known that somebody sits on it */
    private record Taken(ServerLevel level, BlockPos pos, Block block) {
    }

    /** Never saved with the world. Whoever goes far away while sitting leaves it behind in a place that is no longer loaded. */
    private static final class Invisible extends Display.ItemDisplay {
        Invisible(ServerLevel level) {
            super(EntityTypes.ITEM_DISPLAY, level);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    private static final Map<Entity, Taken> SEATS = new HashMap<>();

    private Seat() {
    }

    /** @param height of the seat above the floor of the block, in pixels */
    static void sit(Player player, BlockPos pos, double height, Direction facing) {
        ServerLevel level = (ServerLevel) player.level();
        if (player.isPassenger() || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 16
                || SEATS.values().stream().anyMatch(taken -> taken.level == level && taken.pos.equals(pos))) {
            return;
        }
        for (Entity old : level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(pos))) { // left behind by an older version
            if (old.entityTags().contains(TAG) && !old.isVehicle()) {
                old.discard();
            }
        }
        Entity seat = new Invisible(level);
        seat.addTag(TAG);
        seat.setPos(pos.getX() + 0.5 + facing.getStepX() * 0.05, pos.getY() + height / 16, pos.getZ() + 0.5 + facing.getStepZ() * 0.05);
        level.addFreshEntity(seat);
        ((ServerPlayer) player).forceSetRotation(facing.toYRot(), false, 10, false);
        if (player.startRiding(seat)) {
            SEATS.put(seat, new Taken(level, pos.immutable(), level.getBlockState(pos).getBlock()));
        } else {
            seat.discard();
        }
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % CHECK_TICKS != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Entity seat = player.getVehicle();
            if (seat != null && seat.entityTags().contains(TAG) && !SEATS.containsKey(seat)) { // came back to a server while sitting
                SEATS.put(seat, new Taken((ServerLevel) seat.level(), seat.blockPosition(), null));
            }
        }
        for (Iterator<Map.Entry<Entity, Taken>> all = SEATS.entrySet().iterator(); all.hasNext();) {
            Map.Entry<Entity, Taken> entry = all.next();
            Taken taken = entry.getValue();
            if (!entry.getKey().isVehicle() || taken.block != null && taken.level.getBlockState(taken.pos).getBlock() != taken.block) {
                entry.getKey().ejectPassengers();
                entry.getKey().discard();
                all.remove();
            }
        }
    }

    public static void clear() {
        SEATS.keySet().forEach(seat -> {
            seat.ejectPassengers();
            seat.discard();
        });
        SEATS.clear();
    }
}
