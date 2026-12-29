package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.jobs.Missions;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Sends players over any distance, for energy. */
public final class Teleporter {
    /** The command works this close to a teleporter. */
    private static final int REACH = 6;

    private Teleporter() {
    }

    public static long cost(Device device, int x, int z) {
        return Math.max(1, Math.round(Math.hypot((double) x - device.pos.getX(), (double) z - device.pos.getZ())));
    }

    /** The one with the most energy, or null if there is none near the player. */
    public static Device near(PowerGrid grid, ServerPlayer player) {
        Device fullest = null;
        for (Device device : grid.devices(Compat.level(player))) {
            if (device.machine == Machine.TELEPORTER && (fullest == null || device.energy > fullest.energy)
                    && player.getEyePosition(1).distanceTo(Compat.center(device.pos)) <= REACH) {
                fullest = device;
            }
        }
        return fullest;
    }

    /** Null if it worked, otherwise what is wrong. */
    public static String send(PowerGrid grid, Device device, ServerPlayer player, int x, int z) {
        String problem = problem(player);
        if (problem != null) {
            return problem;
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        long cost = cost(device, x, z);
        if (device.energy < cost) {
            return "Needs " + PowerItems.format(cost) + ", but only " + PowerItems.format(device.energy) + " is stored";
        }
        if (Compat.inventory(player).getFreeSlot() < 0) {
            return "You need a free inventory slot for the return remote";
        }
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z))) {
            return "That is outside the world border";
        }
        BlockPos target = landing(level, x, z);
        if (target == null) {
            return "There is no safe place to land";
        }
        ItemStack remote = ReturnRemote.create(player); // remembers where the player stands now
        if (!move(player, Compat.dimension(level), target.getX() + 0.5, target.getY(), target.getZ() + 0.5)) {
            return "The teleporter could not reach that place";
        }
        device.energy -= cost;
        grid.changed();
        Compat.give(player, remote);
        return null;
    }

    /** Why the player cannot go anywhere now, or null. */
    public static String problem(ServerPlayer player) {
        return Missions.carriesParcel(player) ? "Your parcel must not be teleported" : Drone.isFlying(player) ? "Land the drone first" : null;
    }

    public static boolean move(ServerPlayer player, String dimension, double x, double y, double z) {
        MinecraftServer server = ((ServerLevel) Compat.level(player)).getServer();
        for (ServerLevel level : server.getAllLevels()) {
            if (Compat.dimension(level).equals(dimension)) {
                player.stopRiding();
                player.fallDistance = 0;
                Compat.teleport(player, level, x, y, z);
                Compat.playSound(player, SoundEvents.ENDERMAN_TELEPORT, 1);
                return true;
            }
        }
        Compat.tell(player, Compat.text("That dimension does not exist anymore", ChatFormatting.RED));
        return false;
    }

    /** The safe spot closest to the target within its chunk, or null. Generates the chunk if necessary. */
    private static BlockPos landing(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        BlockPos best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int i = x >> 4 << 4; i < (x >> 4 << 4) + 16; i++) {
            for (int j = z >> 4 << 4; j < (z >> 4 << 4) + 16; j++) {
                int distance = (i - x) * (i - x) + (j - z) * (j - z);
                // The border can run through the middle of a block, so all of it has to be inside
                if (distance < bestDistance && level.getWorldBorder().isWithinBounds(new AABB(new BlockPos(i, 64, j)))) {
                    BlockPos spot = column(level, i, j);
                    if (spot != null) {
                        best = spot;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    private static BlockPos column(ServerLevel level, int x, int z) {
        if (!Compat.dimension(level).equals("minecraft:the_nether")) {
            BlockPos feet = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
            return isSafe(level, feet) ? feet : null;
        }
        for (int y = 110; y > 31; y--) { // the Nether has a roof, so look for a cave below it
            BlockPos feet = new BlockPos(x, y, z);
            if (isSafe(level, feet) && level.getBlockState(feet.below()).getFluidState().isEmpty()) {
                return feet;
            }
        }
        return null;
    }

    public static boolean isSafe(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        return isFree(level, feet) && isFree(level, feet.above())
            && (isGround(level, below) || !level.getBlockState(below).isAir() && isFree(level, below) && isGround(level, below.below()));
    }

    /** Something to stand on, or water. Nobody can stand on a torch or on vines. */
    private static boolean isGround(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        String id = Compat.id(state.getBlock());
        return (!state.getCollisionShape(level, pos).isEmpty() || !state.getFluidState().isEmpty())
            && !id.endsWith(":lava") && !id.endsWith("fire") && !id.endsWith("magma_block") && !id.endsWith("cactus")
            && !id.endsWith("powder_snow");
    }

    /** Grass, flowers and thin snow are no obstacle. */
    private static boolean isFree(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        String id = Compat.id(state.getBlock());
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty()
            && !id.endsWith("fire") && !id.endsWith("powder_snow") && !id.endsWith("sweet_berry_bush") && !id.endsWith("wither_rose")
            && !id.endsWith("portal") && !id.endsWith("cobweb");
    }
}
