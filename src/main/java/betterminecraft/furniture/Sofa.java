package betterminecraft.furniture;

import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Grows with the sofas beside it, and around a corner with one that stands in front of it. */
final class Sofa extends Fixture {
    enum Corner implements StringRepresentable {
        NONE, LEFT, RIGHT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final BooleanProperty LEFT = Table.Row.LEFT;
    private static final BooleanProperty RIGHT = Table.Row.RIGHT;
    private static final EnumProperty<Corner> CORNER = EnumProperty.create("corner", Corner.class);
    private static final double SEAT = 9.25;
    private static final Map<Direction, VoxelShape> LEFT_CORNER = shapes(0, 2, 0, 16, 9, 15.4, 0, 9, 11.5, 16, 15.3, 15.4, .6, 9, 0, 4.9, 15.3, 15.4);
    private static final Map<Direction, VoxelShape> RIGHT_CORNER = shapes(0, 2, 0, 16, 9, 15.4, 0, 9, 11.5, 16, 15.3, 15.4, 11.1, 9, 0, 15.4, 15.3, 15.4);

    Sofa(Properties properties) {
        super(properties, 0, 0, .5, 16, 9, 15.4, 0, 9, 11.5, 16, 15.3, 15.4);
        registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false).setValue(CORNER, Corner.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEFT, RIGHT, CORNER);
    }

    /** Looks at all neighbors that matter. */
    private BlockState joined(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockState front = level.getBlockState(pos.relative(facing));
        Direction there = front.getBlock() == this ? front.getValue(FACING) : null;
        Corner corner = there == right(state) ? Corner.LEFT : there == left(state) ? Corner.RIGHT : Corner.NONE;
        return state.setValue(LEFT, joins(state, level, pos, left(state))).setValue(RIGHT, joins(state, level, pos, right(state))).setValue(CORNER, corner);
    }

    private boolean joins(BlockState state, LevelReader level, BlockPos pos, Direction side) {
        BlockState neighbor = level.getBlockState(pos.relative(side));
        return neighbor.getBlock() == this && (neighbor.getValue(FACING) == state.getValue(FACING) || neighbor.getValue(FACING) == side.getOpposite());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return joined(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at,
            BlockState neighbor, RandomSource random) {
        return side.getAxis().isHorizontal() ? joined(state, level, pos) : state;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = super.mirror(state, mirror);
        Corner corner = state.getValue(CORNER);
        return mirror == Mirror.NONE ? turned : turned.setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT))
            .setValue(CORNER, corner == Corner.LEFT ? Corner.RIGHT : corner == Corner.RIGHT ? Corner.LEFT : corner);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(CORNER)) {
            case LEFT -> LEFT_CORNER.get(state.getValue(FACING));
            case RIGHT -> RIGHT_CORNER.get(state.getValue(FACING));
            default -> super.getShape(state, level, pos, context);
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            Seat.sit(player, pos, SEAT, state.getValue(FACING));
        }
        return InteractionResult.SUCCESS;
    }

    /** As soft as a bed. */
    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double distance) {
        super.fallOn(level, state, pos, entity, distance / 2);
    }
}
