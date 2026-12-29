package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.shop.Goods;
import java.util.Map;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import net.minecraft.world.level.material.WaterFluid;

/** The power plants that only run when somebody needs the energy, and the lava below a geothermal plant. */
final class Plants {
    private static final int WARNING_RANGE = 64;
    private static final float EXPLOSION = 9;

    private static final int STACK = 64;

    private Plants() {
    }

    /** Can hold its energy back, unlike the sun and the wind. */
    static boolean isAdjustable(Device device) {
        return device.machine.burnsFuel() || device.machine == Machine.LIGHTNING || device.machine == Machine.CHARGER && device.choice.equals("empty");
    }

    /** What costs nothing goes first, the most expensive fuel last. */
    static int order(Machine machine) {
        return machine == Machine.LIGHTNING ? 0 : machine == Machine.BIOREACTOR ? 1 : machine == Machine.REACTOR ? 2 : machine == Machine.GENERATOR ? 3 : 4;
    }

    private static int power(Machine machine) {
        switch (machine) {
            case GENERATOR:
                return Machine.GENERATOR_POWER;
            case BIOREACTOR:
                return Machine.BIOREACTOR_POWER;
            case REACTOR:
                return Machine.REACTOR_POWER;
            case LIGHTNING:
                return Machine.COLLECTOR_POWER;
            default:
                return Machine.CHARGER_SPEED;
        }
    }

    /** Makes up to this much energy for one second. */
    static long burn(Device device, long wanted) {
        long most = Math.min(power(device.machine), wanted);
        if (device.machine == Machine.CHARGER) {
            return Field.drain(device.level, device, most);
        }
        if (device.machine.keepsFuel() && device.level != null) {
            fillFromHoppers(device);
        }
        if (device.machine.burnsFuel() && device.fuel < power(device.machine)) {
            refuel(device);
        }
        long burned = Math.min(most, device.fuel);
        device.fuel -= burned;
        return burned;
    }

    /** Undoes a part of {@link #burn}. */
    static void giveBack(Device device, long energy) {
        if (device.machine == Machine.CHARGER) {
            Field.fill(device.level, device, energy);
        } else {
            device.fuel += energy;
        }
        device.made -= energy;
        device.active = device.made > 0;
    }

    static int fuel(Machine machine, ItemStack stack) {
        return stack.isEmpty() || !Goods.isPlain(stack) && stack.getItem() != PowerItems.uraniumRod() ? 0 : machine.fuel(PowerGrid.name(stack));
    }

    /** How many more items of a fuel fit into a machine that keeps it in stacks. */
    static int room(Device device, String item) {
        int stacks = Machine.FUEL_STACKS;
        for (Map.Entry<String, Integer> e : device.in.entrySet()) {
            stacks -= e.getKey().equals(item) ? 0 : (e.getValue() + STACK - 1) / STACK;
        }
        return Math.max(0, stacks * STACK - device.in.getOrDefault(item, 0));
    }

    /** Hoppers that point at a machine put everything into it that fits. */
    private static void fillFromHoppers(Device device) {
        for (Direction side : Direction.values()) {
            BlockPos pos = device.pos.relative(side);
            BlockState state = device.level.getBlockState(pos);
            if (!(state.getBlock() instanceof HopperBlock) || state.getValue(HopperBlock.FACING) != side.getOpposite() || !state.getValue(HopperBlock.ENABLED)
                    || !(device.level.getBlockEntity(pos) instanceof Container hopper)) {
                continue;
            }
            for (int i = 0; i < hopper.getContainerSize(); i++) {
                ItemStack stack = hopper.getItem(i);
                int count = fuel(device.machine, stack) == 0 ? 0 : Math.min(stack.getCount(), room(device, PowerGrid.name(stack)));
                if (count > 0) {
                    Device.add(device.in, PowerGrid.name(stack), count);
                    stack.shrink(count);
                    hopper.setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                    hopper.setChanged();
                }
            }
        }
    }

    /** Takes fuel for the next seconds out of the machine itself, and then out of the chests beside it. */
    private static void refuel(Device device) {
        while (device.machine.keepsFuel() && !device.in.isEmpty() && device.fuel < power(device.machine)) {
            String item = device.in.keySet().iterator().next();
            device.fuel += device.machine.fuel(item);
            Device.add(device.in, item, -1);
        }
        if (device.fuel >= power(device.machine)) {
            return;
        }
        for (Container container : Field.containers(device.level, device.pos)) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                int each = fuel(device.machine, stack);
                while (each > 0 && !stack.isEmpty() && device.fuel < power(device.machine)) {
                    stack.shrink(1);
                    device.fuel += each;
                    container.setItem(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                    container.setChanged();
                }
                if (device.fuel >= power(device.machine)) {
                    return;
                }
            }
        }
    }

    // --- reactor

    static int water(ServerLevel level, BlockPos pos) {
        int sides = 0;
        for (Direction side : Direction.values()) {
            sides += level.getFluidState(pos.relative(side)).getType() instanceof WaterFluid ? 1 : 0;
        }
        return sides;
    }

    static void heat(Device device) {
        int before = device.heat;
        boolean cooled = !device.active || water(device.level, device.pos) >= Machine.REACTOR_WATER;
        device.heat = Math.max(0, before + (cooled ? -5 : 2));
        if (device.heat <= before) {
            return;
        }
        if ((device.heat + 10) / 20 > (before + 10) / 20) { // at 10%, 30% and so on, or right after that
            for (ServerPlayer player : device.level.getEntitiesOfClass(ServerPlayer.class, Field.around(device.pos, WARNING_RANGE))) {
                Compat.tell(player, Compat.text("Your reactor is overheating: " + device.heat + "%. Add water or switch it off!", ChatFormatting.RED));
                Compat.playSound(player, SoundEvents.ANVIL_LAND, 2);
            }
        }
    }

    static void explode(PowerGrid grid, Device device) {
        device.heat = 0;
        grid.remove(device.level, device.pos, 0, false);
        device.level.setBlock(device.pos, Blocks.AIR.defaultBlockState(), 3);
        Compat.explode(device.level, Compat.center(device.pos), EXPLOSION);
    }

    /** Why a plant makes no more than it does. */
    static String state(Device device) {
        ServerLevel level = device.level;
        boolean sky = level.canSeeSky(device.pos.above());
        String missing = level.canHaveWeather() ? "" : device.machine == Machine.SOLAR ? "sun" : device.machine == Machine.LIGHTNING ? "thunderstorms"
            : device.machine == Machine.WIND && !sky && level.dimensionType().hasCeiling() ? "wind" : "";
        if (!missing.isEmpty()) {
            return "rThere " + (missing.endsWith("s") ? "are" : "is") + " no " + missing + " in this dimension";
        }
        switch (device.machine) {
            case SOLAR:
                return !sky ? "rNo open sky: something is above it" : !Compat.isDay(level) ? "wIt is night" : level.isRaining() ? "wHalf as much in rain" : "gFull sun";
            case WIND:
                return !sky ? "rNo open sky: something is above it" : device.made == 0 ? "rNeeds air on at least 2 sides"
                    : device.made < Machine.WIND_MAX ? "wEvery 8 blocks higher: 1 E more" : "gFull wind";
            case WATER:
                return device.made == 0 ? "rNo flowing water touches it" : device.made < Machine.WATER_MAX
                    ? "wFlowing water on " + device.made / Machine.WATER_POWER + " of 4 sides" : "gFlowing water on 4 sides";
            case GEOTHERMAL:
                return device.made == 0 ? "rNo lava sources below it" : (device.made < 9 * Machine.LAVA_POWER ? "w" : "g") + device.made / Machine.LAVA_POWER + " of 9 lava sources below it";
            case LIGHTNING:
                return !sky ? "rNo open sky: something is above it" : device.made > 0 ? "" : device.fuel > 0 ? "wNobody needs its energy now" : "wWaits for a thunderstorm";
            default:
                return device.machine == Machine.REACTOR && water(level, device.pos) < Machine.REACTOR_WATER ? "rNeeds water on " + Machine.REACTOR_WATER + " sides!"
                    : device.made > 0 ? "" : device.fuel == 0 ? "rNo fuel" : "wNobody needs its energy now";
        }
    }

    // --- nature

    static int lava(ServerLevel level, BlockPos pos) {
        int sources = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                FluidState fluid = level.getFluidState(pos.offset(x, -1, z));
                sources += fluid.getType() instanceof LavaFluid && fluid.isSource() ? 1 : 0;
            }
        }
        return sources;
    }

    static void attract(Device device, Random random) {
        ServerLevel level = device.level;
        if (level.isThundering() && level.canSeeSky(device.pos.above()) && random.nextInt(Machine.STRIKE_SECONDS) == 0) {
            Compat.lightning(level, Compat.center(device.pos).add(0, 0.5, 0));
            device.fuel = Math.min(2L * Machine.STRIKE_ENERGY, device.fuel + Machine.STRIKE_ENERGY);
        }
    }
}
