package betterminecraft.power;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Lets the play test look into the machines and run them faster. */
public final class PowerCheats {
    private PowerCheats() {
    }

    /** What happens every second. Only in a tick in which it happens anyway. */
    public static void second(MinecraftServer server) throws Exception {
        BetterMinecraftMod.power(server).tick(server, BetterMinecraftMod.economy(server));
    }

    public static Block block(Machine machine) {
        return PowerItems.block(machine);
    }

    public static Block pole(Machine machine) {
        return PowerItems.pole(machine);
    }

    public static int fuel(Machine machine, ItemStack stack) {
        return Plants.fuel(machine, stack);
    }

    public static void remove(PowerGrid grid, Level level, BlockPos pos) {
        grid.remove(level, pos, 0, false);
    }

    public static java.util.Collection<Device> all(PowerGrid grid, Level level) {
        return grid.devices(level);
    }

    @SuppressWarnings("unchecked")
    public static int forced(PowerGrid grid) throws Exception {
        Field field = PowerGrid.class.getDeclaredField("forced");
        field.setAccessible(true);
        return ((Map<String, Set<Long>>) field.get(grid)).values().stream().mapToInt(Set::size).sum();
    }

    public static boolean isBright(Level level) {
        return Compat.isDay(level);
    }

    public static void store(Container container, int slot, ItemStack stack) {
        container.setItem(slot, stack);
        container.setChanged();
    }

    public static void ride(PowerGrid grid, ServerPlayer player, Device from, boolean up) throws Exception {
        Field field = PowerGrid.class.getDeclaredField("lifts");
        field.setAccessible(true);
        java.lang.reflect.Method ride = Lifts.class.getDeclaredMethod("ride", ServerPlayer.class, Device.class, boolean.class);
        ride.setAccessible(true);
        ride.invoke(field.get(grid), player, from, up);
    }

    public static Set<Long> chunks(PowerGrid grid, ServerLevel level) throws Exception {
        Field field = PowerGrid.class.getDeclaredField("devices");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Map<BlockPos, Device>> devices = (Map<String, Map<BlockPos, Device>>) field.get(grid);
        return PowerGrid.powered(devices).getOrDefault(Compat.dimension(level), Set.of());
    }
}
