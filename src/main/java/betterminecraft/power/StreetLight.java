package betterminecraft.power;

import betterminecraft.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A street light: the machine at the bottom, with a pole of several blocks on top. The parts only exist together.
 * Invisible light blocks below the lamp bring its light down to the street.
 */
public final class StreetLight extends PowerBlock {
    private static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Light blocks that brighten the street: how high above the bottom, and how far in front of the pole. */
    private static final int[][] BEAM = {{1, 2}, {4, 1}};

    StreetLight(Machine machine, Properties properties) {
        super(machine, properties);
    }

    /** Blocks above the bottom one. */
    static int height(Machine machine) {
        return machine == Machine.PARK_LIGHT ? 4 : 7;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
    }

    /** The arm points away from the player. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        for (int i = 1; i <= height(machine); i++) {
            BlockPos above = context.getClickedPos().above(i);
            if (above.getY() > level.getMaxY() || !level.getBlockState(above).canBeReplaced()) {
                if (context.getPlayer() instanceof ServerPlayer player) {
                    Compat.hint(player, Compat.text("This needs " + (height(machine) + 1) + " blocks of free height", ChatFormatting.RED));
                }
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()) {
            for (int i = 1; i <= height(machine); i++) {
                level.setBlock(pos.above(i), pole(state, i), 3);
            }
        }
    }

    private BlockState pole(BlockState state, int part) {
        return PowerItems.pole(machine).defaultBlockState().setValue(FACING, state.getValue(FACING)).setValue(Pole.PART, part)
            .setValue(LIT, state.getValue(LIT));
    }

    /** After the lamp was switched on or off. */
    void shine(Level level, BlockPos pos, BlockState state) {
        BlockPos top = pos.above(height(machine));
        if (level.getBlockState(top).getBlock() == PowerItems.pole(machine)) {
            level.setBlock(top, pole(state, height(machine)), 3);
        }
        beam(level, pos, state.getValue(FACING), state.getValue(LIT));
    }

    private void beam(Level level, BlockPos pos, Direction facing, boolean on) {
        if (machine == Machine.PARK_LIGHT) {
            return; // the lamp itself is low enough
        }
        for (int[] light : BEAM) {
            for (int side = 1; side >= (machine == Machine.DOUBLE_STREET_LIGHT ? -1 : 1); side -= 2) {
                BlockPos at = pos.above(light[0]).relative(facing, side * light[1]);
                if (!level.isLoaded(at)) {
                    continue;
                }
                BlockState now = level.getBlockState(at);
                if (on && now.is(Blocks.AIR)) {
                    level.setBlock(at, Blocks.LIGHT.defaultBlockState(), 2);
                } else if (!on && now.is(Blocks.LIGHT)) {
                    level.setBlock(at, now.getFluidState().createLegacyBlock(), 3); // somebody may have put water there, or it waits beside it
                }
            }
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        if (level.getBlockState(pos).getBlock() == this) {
            return;
        }
        beam(level, pos, state.getValue(FACING), false);
        for (int i = height(machine); i > 0; i--) {
            if (level.getBlockState(pos.above(i)).getBlock() == PowerItems.pole(machine)) {
                level.setBlock(pos.above(i), Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Pole.THICK;
    }

    /** Everything above the bottom. */
    static final class Pole extends Block {
        static final IntegerProperty PART = IntegerProperty.create("part", 1, 7);
        private static final VoxelShape THICK = Block.box(3.5, 0, 3.5, 12.5, 16, 12.5);
        private static final VoxelShape THIN = Block.box(5, 0, 5, 11, 16, 11);
        private static final VoxelShape HAT = Block.box(1, 0, 1, 15, 12, 15);

        private final Machine machine;

        Pole(Machine machine, Properties properties) {
            super(properties);
            this.machine = machine;
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, LIT, PART);
        }

        static boolean isLight(BlockState state) {
            return state.getValue(LIT) && state.getValue(PART) == height(((Pole) state.getBlock()).machine);
        }

        private BlockPos bottom(BlockGetter level, BlockPos pos, BlockState state) {
            BlockPos bottom = pos.below(state.getValue(PART));
            return level.getBlockState(bottom).getBlock() == PowerItems.block(machine) ? bottom : null;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int part = state.getValue(PART);
            return machine == Machine.PARK_LIGHT ? part == height(machine) ? HAT : THIN : part == 1 ? THICK : THIN;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            BlockPos bottom = bottom(level, pos, state);
            return bottom == null ? InteractionResult.PASS : ((PowerBlock) PowerItems.block(machine)).use(level, bottom, player);
        }

        @Override
        public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            BlockPos bottom = bottom(level, pos, state);
            if (bottom != null && player instanceof ServerPlayer) {
                brokenBy((ServerPlayer) player, bottom);
                level.removeBlock(bottom, false);
            }
            return super.playerWillDestroy(level, pos, state, player);
        }

        /** Blown up: the power grid notices that the bottom is gone, and drops the item. */
        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
            super.affectNeighborsAfterRemoval(state, level, pos, moved);
            BlockPos bottom = level.getBlockState(pos).getBlock() == this ? null : bottom(level, pos, state);
            if (bottom != null) {
                level.removeBlock(bottom, false);
            }
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data) {
            return new ItemStack(PowerItems.item(machine));
        }
    }
}
