package betterminecraft.blueprint;

import betterminecraft.Compat;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/** What a block of a blueprint is made of. Nothing may come out of a building that was not put in. */
public final class Materials {
    /** Changes by itself or by its neighbors, so it does not make a block wrong. */
    private static final Set<String> LOOSE = Set.of("powered", "lit", "waterlogged", "snowy", "distance", "persistent", "open", "age", "moisture",
        "north", "east", "south", "west", "up", "down", "in_wall", "triggered", "extended", "enabled", "stage", "level", "power", "attached", "disarmed",
        "occupied", "has_book", "has_record", "honey_level", "charges", "hinge", "unstable", "signal_fire", "berries", "bloom", "note", "instrument", "locked", "tip");
    /** What was put into a block, taken out of it, or happened to it. It stays when the block is turned. */
    private static final Set<String> INSIDE = Set.of("has_book", "has_record", "eye", "has_bottle_0", "has_bottle_1", "has_bottle_2", "slot_0_occupied", "slot_1_occupied",
        "slot_2_occupied", "slot_3_occupied", "slot_4_occupied", "slot_5_occupied", "bites", "charges", "honey_level", "level", "age", "hydration", "hatch", "dusted",
        "cracked", "crafting", "creaking_heart_state", "natural", "can_summon", "ominous", "vault_state", "trial_spawner_state");
    private static final Set<String> FULL = Set.of("has_book", "has_record", "eye", "has_bottle_0", "has_bottle_1", "has_bottle_2", "slot_0_occupied", "slot_1_occupied",
        "slot_2_occupied", "slot_3_occupied", "slot_4_occupied", "slot_5_occupied", "waterlogged", "extended", "berries", "occupied");
    private static final Set<String> COUNTS = Set.of("candles", "pickles", "eggs", "flower_amount", "segment_amount", "layers");

    private Materials() {
    }

    /** How a block is placed: without what somebody has put into it. Null if nobody can build it. */
    public static BlockState clean(BlockState state) {
        if (state == null || state.isAir()) {
            return state;
        }
        if (!state.getFluidState().isEmpty() && state.canBeReplaced()) {
            return state.getFluidState().isSource() && (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) ? state : null;
        }
        String id = Compat.id(state.getBlock());
        if (id.endsWith("_cauldron")) {
            return Blocks.CAULDRON.defaultBlockState();
        }
        if (state.is(Blocks.PISTON_HEAD) || state.is(Blocks.MOVING_PISTON) || state.getBlock() instanceof betterminecraft.power.PowerBlock || item(state) == Items.AIR) {
            return null;
        }
        for (Property<?> property : state.getProperties()) {
            if (property instanceof BooleanProperty flag && FULL.contains(property.getName())) {
                state = state.setValue(flag, false);
            } else if (property instanceof IntegerProperty number && (property.getName().equals("honey_level") || property.getName().equals("charges")
                    || property.getName().equals("level") || property.getName().equals("age") && isPlant(state))) {
                state = state.setValue(number, number.getPossibleValues().getFirst());
            } else if (property == BlockStateProperties.PERSISTENT) {
                state = state.setValue(BlockStateProperties.PERSISTENT, true);
            }
        }
        return state;
    }

    private static boolean isPlant(BlockState state) {
        return state.getBlock() instanceof CropBlock || state.is(Blocks.NETHER_WART) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.COCOA)
            || state.is(Blocks.MELON_STEM) || state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.SHELF_MUSHROOM);
    }

    /** The other half of this block, which has to be there first. Null if it stands for itself. */
    public static BlockPos base(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }
        if (state.getBlock() instanceof AbstractBedBlock && state.getValue(AbstractBedBlock.PART) == BedPart.HEAD) {
            return pos.relative(state.getValue(AbstractBedBlock.FACING).getOpposite());
        }
        return null;
    }

    /** The part that is placed together with this block, or null. */
    public static BlockPos follower(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            return pos.above();
        }
        if (state.getBlock() instanceof AbstractBedBlock && state.getValue(AbstractBedBlock.PART) == BedPart.FOOT) {
            return pos.relative(state.getValue(AbstractBedBlock.FACING));
        }
        return null;
    }

    private static Item item(BlockState state) {
        return state.is(Blocks.WATER) ? Items.WATER_BUCKET : state.is(Blocks.LAVA) ? Items.LAVA_BUCKET
            : state.getBlock() instanceof FlowerPotBlock ? Items.FLOWER_POT
            : state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) ? Items.DIRT : state.getBlock().asItem();
    }

    /** What has to be in the chests for this block. Empty if no item makes it. Water needs a bucket that stays there. */
    public static ItemStack cost(BlockState state) {
        Item item = item(state);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        Block block = state.getBlock();
        int count = 1;
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
            count = 2;
        } else if (block instanceof MultifaceBlock || block instanceof VineBlock) {
            count = 0;
            for (Direction side : Direction.values()) {
                Property<?> face = block.getStateDefinition().getProperty(side.getSerializedName());
                count += face instanceof BooleanProperty flag && state.getValue(flag) ? 1 : 0;
            }
            count = Math.max(1, count);
        } else {
            for (Property<?> property : state.getProperties()) {
                if (property instanceof IntegerProperty number && COUNTS.contains(property.getName())) {
                    count = state.getValue(number);
                }
            }
        }
        return new ItemStack(item, count);
    }

    /** The plant in a flower pot, which is needed besides the pot. */
    public static ItemStack second(BlockState state) {
        return state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR ? new ItemStack(pot.getPotted()) : ItemStack.EMPTY;
    }

    /** The wanted block with everything that is inside the same block in the world: an eaten cake is not new again, and books stay in their shelf. */
    public static BlockState keep(BlockState there, BlockState wanted) {
        for (Property<?> property : wanted.getProperties()) {
            wanted = INSIDE.contains(property.getName()) ? copy(there, wanted, property) : wanted;
        }
        return wanted;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    /** Whether a block in the world is good enough for what the blueprint wants. */
    public static boolean matches(BlockState there, BlockState wanted) {
        if (there == wanted) {
            return true;
        }
        if (there.getBlock() != wanted.getBlock()) {
            return there.isAir() && wanted.isAir();
        }
        for (Property<?> property : wanted.getProperties()) {
            if (!LOOSE.contains(property.getName()) && !INSIDE.contains(property.getName()) && !there.getValue(property).equals(wanted.getValue(property))
                    && !(property.getName().equals("shape") && wanted.hasProperty(BlockStateProperties.STAIRS_SHAPE))) {
                return false;
            }
        }
        return true;
    }
}
