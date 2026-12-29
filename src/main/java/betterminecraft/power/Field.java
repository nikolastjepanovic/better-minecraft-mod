package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.shop.Goods;
import betterminecraft.tools.SuperTool;
import betterminecraft.vehicle.ElectricVehicle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The machines that work on what is around them: farm, magnet, repair station, turret and fence. */
final class Field {
    /** Blocks around a battery station in which it charges vehicles. */
    private static final int PARKING = 6;
    private static final List<String> SEEDS = Arrays.asList("wheat_seeds", "carrot", "potato", "beetroot_seeds");
    private static final List<String> CROPS = Arrays.asList("wheat", "carrots", "potatoes", "beetroots");
    /** Dangerous only if you anger them. */
    private static final List<String> PEACEFUL = Arrays.asList("enderman", "zombie_pigman", "zombified_piglin", "piglin");

    private Field() {
    }

    static boolean isSeed(String item) {
        return SEEDS.contains(item);
    }

    static AABB around(BlockPos pos, double radius) {
        Vec3 c = Compat.center(pos);
        return new AABB(c.x - radius, c.y - radius, c.z - radius, c.x + radius, c.y + radius, c.z + radius);
    }

    // --- farm

    private static List<BlockPos> soil(BlockPos center) {
        List<BlockPos> field = new ArrayList<>();
        int r = Machine.FARM_RADIUS;
        for (int y = -1; y <= 1; y++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    field.add(center.offset(x, y, z));
                }
            }
        }
        return field;
    }

    private static boolean isCrop(BlockState state) {
        return state.getBlock() instanceof CropBlock && CROPS.contains(Compat.id(state.getBlock()).replace("minecraft:", ""));
    }

    static boolean hasField(ServerLevel level, Device device) {
        for (BlockPos pos : soil(device.pos)) {
            if (isCrop(level.getBlockState(pos)) || !device.in.isEmpty() && isEmptyFarmland(level, pos)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEmptyFarmland(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && Compat.id(level.getBlockState(pos.below()).getBlock()).equals("minecraft:farmland");
    }

    /** Harvests and replants what is ripe, sows empty farmland, and lets one plant grow a little. */
    static void farm(ServerLevel level, Device device, Random random) {
        List<BlockPos> growing = new ArrayList<>();
        int work = Machine.FARM_SPEED;
        for (BlockPos pos : soil(device.pos)) {
            BlockState state = level.getBlockState(pos);
            if (isCrop(state)) {
                CropBlock crop = (CropBlock) state.getBlock();
                if (!crop.isMaxAge(state)) {
                    growing.add(pos);
                } else if (work-- > 0) {
                    harvest(level, device, pos, state);
                    level.setBlock(pos, crop.getStateForAge(0), 2);
                }
            } else if (!device.in.isEmpty() && isEmptyFarmland(level, pos) && work-- > 0) {
                String seed = device.in.keySet().iterator().next();
                level.setBlock(pos, ((BlockItem) Goods.item(seed)).getBlock().defaultBlockState(), 3);
                Device.add(device.in, seed, -1);
            }
        }
        if (!growing.isEmpty()) {
            BlockPos pos = growing.get(random.nextInt(growing.size()));
            BlockState state = level.getBlockState(pos);
            // Harvesting beside a crop that has too little light breaks it
            if (!(state.getBlock() instanceof CropBlock crop)) {
                return;
            }
            for (int age = 0; !crop.isMaxAge(crop.getStateForAge(age)); age++) {
                if (crop.getStateForAge(age) == state) {
                    level.setBlock(pos, crop.getStateForAge(age + 1), 2);
                    break;
                }
            }
        }
    }

    private static void harvest(ServerLevel level, Device device, BlockPos pos, BlockState state) {
        String seed = SEEDS.get(CROPS.indexOf(Compat.id(state.getBlock()).replace("minecraft:", "")));
        boolean replanted = false;
        for (ItemStack stack : Compat.drops(state, level, pos)) {
            String name = Compat.id(stack.getItem()).replace("minecraft:", "");
            int count = stack.getCount();
            if (!replanted && name.equals(seed)) {
                replanted = true;
                count--;
            }
            if (count > 0 && Goods.item(name) != null) {
                Device.add(device.out, name, count);
            }
        }
    }

    // --- chests

    static List<Container> containers(ServerLevel level, BlockPos pos) {
        List<Container> found = new ArrayList<>();
        for (Direction side : Direction.values()) {
            Container container = HopperBlockEntity.getContainerAt(level, pos.relative(side));
            if (container != null && container.getContainerSize() >= 5) {
                found.add(container);
            }
        }
        return found;
    }

    static void collect(ServerLevel level, Device device) {
        List<Container> containers = containers(level, device.pos);
        if (containers.isEmpty()) {
            return;
        }
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, around(device.pos, Machine.MAGNET_RADIUS))) {
            if (!entity.isAlive() || entity.hasPickUpDelay() || entity.getItem().isEmpty()) {
                continue;
            }
            ItemStack left = entity.getItem().copy();
            for (Container container : containers) {
                left = left.isEmpty() ? left : HopperBlockEntity.addItem(null, container, left, null);
            }
            entity.setItem(left.isEmpty() ? ItemStack.EMPTY : left);
        }
    }

    // --- battery station

    /** The first item in the chests that is not full, or an empty stack. */
    static ItemStack uncharged(ServerLevel level, Device device) {
        for (Container container : containers(level, device.pos)) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                if (PowerItems.missing(container.getItem(i)) > 0) {
                    return container.getItem(i);
                }
            }
        }
        return ItemStack.EMPTY;
    }

    static void charge(ServerLevel level, Device device) {
        ItemStack stack = uncharged(level, device);
        if (!stack.isEmpty()) {
            PowerItems.add(stack, device.need);
            containers(level, device.pos).forEach(Container::setChanged);
            return;
        }
        ElectricVehicle vehicle = parked(level, device);
        if (vehicle != null) {
            vehicle.setEnergy(vehicle.energy() + device.need);
        }
    }

    /** A vehicle near a battery station that is not full. */
    private static ElectricVehicle parked(ServerLevel level, Device device) {
        for (VehicleEntity vehicle : level.getEntitiesOfClass(VehicleEntity.class, new AABB(device.pos).inflate(PARKING))) {
            if (vehicle instanceof ElectricVehicle electric && electric.energy() < electric.kind().capacity) {
                return electric;
            }
        }
        return null;
    }

    /** What a battery station could charge right now: first the things in the chests, then vehicles. */
    static long missing(ServerLevel level, Device device) {
        ItemStack stack = uncharged(level, device);
        ElectricVehicle vehicle = stack.isEmpty() ? parked(level, device) : null;
        return vehicle == null ? PowerItems.missing(stack) : vehicle.kind().capacity - vehicle.energy();
    }

    /** Takes energy out of the portable batteries in the chests. Returns how much. */
    static long drain(ServerLevel level, Device device, long wanted) {
        long left = wanted;
        for (Container container : containers(level, device.pos)) {
            for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
                ItemStack stack = container.getItem(i);
                long taken = PowerItems.isPortable(stack) ? Math.min(left, PowerItems.energy(stack)) : 0;
                if (taken > 0) {
                    PowerItems.charge(stack, PowerItems.energy(stack) - taken);
                    container.setChanged();
                    left -= taken;
                }
            }
        }
        return wanted - left;
    }

    /** Puts energy that was not needed back into the portable batteries in the chests. */
    static void fill(ServerLevel level, Device device, long energy) {
        long left = energy;
        for (Container container : containers(level, device.pos)) {
            for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
                ItemStack stack = container.getItem(i);
                long added = PowerItems.isPortable(stack) ? Math.min(left, PowerItems.missing(stack)) : 0;
                if (added > 0) {
                    PowerItems.add(stack, added);
                    container.setChanged();
                    left -= added;
                }
            }
        }
    }

    /** Puts something that can be charged into a chest beside the station. */
    static boolean store(Device device, ItemStack stack) {
        if (PowerItems.capacity(stack) == 0 || device.level == null) {
            return false;
        }
        for (Container container : containers(device.level, device.pos)) {
            if (HopperBlockEntity.addItem(null, container, stack.copy(), null).isEmpty()) {
                stack.shrink(stack.getCount());
                return true;
            }
        }
        return false;
    }

    // --- repair station

    /** The first worn item in a chest beside it or on a player nearby. Super tools have their own /repair. */
    static ItemStack worn(ServerLevel level, Device device) {
        List<Container> containers = new ArrayList<>(containers(level, device.pos));
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, around(device.pos, Machine.REPAIR_RADIUS))) {
            containers.add(Compat.inventory(player));
        }
        for (Container container : containers) {
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (!stack.isEmpty() && stack.isDamaged() && SuperTool.of(stack) == null) {
                    return stack;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    static void repair(ServerLevel level, Device device) {
        ItemStack stack = worn(level, device);
        if (!stack.isEmpty()) {
            stack.setDamageValue(Math.max(0, stack.getDamageValue() - Machine.REPAIR_POINTS));
            for (Container container : containers(level, device.pos)) {
                container.setChanged();
            }
        }
    }

    // --- turret and fence

    private static Vec3 muzzle(Device device) {
        return Compat.center(device.pos).add(0, 0.7, 0);
    }

    static boolean isMonster(Mob mob) {
        return mob instanceof Enemy && mob.isAlive() && !mob.hasCustomName() && !PEACEFUL.contains(Compat.id(mob).replace("minecraft:", ""));
    }

    static LivingEntity target(ServerLevel level, Device device) {
        LivingEntity best = null;
        double closest = Machine.TURRET_RANGE;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, around(device.pos, Machine.TURRET_RANGE))) {
            double distance = mob.getEyePosition(1).distanceTo(muzzle(device));
            // Where nothing moves, a monster is harmless and cannot be hurt a second time
            if (isMonster(mob) && distance < closest && level.isPositionEntityTicking(mob.blockPosition())
                    && level.clip(new ClipContext(muzzle(device), mob.getEyePosition(1), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob))
                        .getType() == HitResult.Type.MISS) {
                best = mob;
                closest = distance;
            }
        }
        return best;
    }

    static void shoot(ServerLevel level, Device device) {
        LivingEntity target = target(level, device);
        if (target != null) {
            Compat.sparks(level, muzzle(device), target.getEyePosition(1));
            Compat.shock(level, target, null, Machine.TURRET_DAMAGE);
        }
    }

    static void sting(ServerLevel level, Device device) {
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, around(device.pos, 0.6))) {
            if (entity.isAlive()) {
                Compat.shock(level, entity, null, Machine.FENCE_DAMAGE);
            }
        }
    }
}
