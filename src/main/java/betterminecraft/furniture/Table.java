package betterminecraft.furniture;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A table that looks the same from all sides. The others are below. */
class Table extends Block {
    /** To touch and to walk against, for a table that faces north. */
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    Table(Furniture.Kind kind, Properties properties) {
        super(properties);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            shapes.put(facing, shape(kind, facing));
        }
    }

    private static VoxelShape shape(Furniture.Kind kind, Direction facing) {
        switch (kind) {
            case COFFEE_TABLE:
                return Shapes.or(box(0, 6, 0, 16, 8, 16), box(1, 0, 1, 15, 6, 15));
            case ROUND_TABLE:
                return Shapes.or(box(0, 13, 0, 16, 16, 16), box(5, 0, 5, 11, 13, 11));
            case NIGHTSTAND:
                return box(1, 0, 1, 15, 16, 15);
            case CONSOLE_TABLE:
                return turned(facing, 0, 0, 7, 16, 16, 16);
            case KITCHEN_COUNTER:
                return Shapes.or(box(0, 14, 0, 16, 16, 16), turned(facing, 0, 0, 1, 16, 14, 16));
            case DESK:
                return Shapes.or(box(0, 14, 0, 16, 16, 16), turned(facing, .8, 0, 1, 7, 14, 15), turned(facing, 13, 0, 1, 15, 14, 15));
            default:
                return Shapes.or(box(0, 13, 0, 16, 16, 16), box(1, 0, 1, 15, 13, 15));
        }
    }

    /** A box given for north, turned to where the furniture faces. */
    static VoxelShape turned(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        switch (facing) {
            case SOUTH:
                return box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case EAST:
                return box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST:
                return box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default:
                return box(x0, y0, z0, x1, y1, z1);
        }
    }

    Direction facing(BlockState state) {
        return Direction.NORTH;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(facing(state));
    }

    /** Grows together with tables of the same kind on all four sides. */
    static final class Joined extends Table {
        Joined(Furniture.Kind kind, Properties properties) {
            super(kind, properties);
            BlockState state = defaultBlockState();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                state = state.setValue(property(side), false);
            }
            registerDefaultState(state);
        }

        private static BooleanProperty property(Direction side) {
            switch (side) {
                case NORTH:
                    return BlockStateProperties.NORTH;
                case SOUTH:
                    return BlockStateProperties.SOUTH;
                case WEST:
                    return BlockStateProperties.WEST;
                default:
                    return BlockStateProperties.EAST;
            }
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState state = defaultBlockState();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                state = state.setValue(property(side), context.getLevel().getBlockState(context.getClickedPos().relative(side)).getBlock() == this);
            }
            return state;
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at,
                BlockState neighbor, RandomSource random) {
            return side.getAxis().isHorizontal() ? state.setValue(property(side), neighbor.getBlock() == this) : state;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            BlockState turned = state;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                turned = turned.setValue(property(rotation.rotate(side)), state.getValue(property(side)));
            }
            return turned;
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            BlockState mirrored = state;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                mirrored = mirrored.setValue(property(mirror.mirror(side)), state.getValue(property(side)));
            }
            return mirrored;
        }
    }

    /** Turns its front to whoever places it. */
    static class Facing extends Table {
        static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

        Facing(Furniture.Kind kind, Properties properties) {
            super(kind, properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        Direction facing(BlockState state) {
            return state.getValue(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(FACING)));
        }
    }

    /** Gets longer with the tables beside it that face the same way. */
    static final class Row extends Facing {
        static final BooleanProperty LEFT = BooleanProperty.create("left");
        static final BooleanProperty RIGHT = BooleanProperty.create("right");

        Row(Furniture.Kind kind, Properties properties) {
            super(kind, properties);
            registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LEFT, RIGHT);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState state = super.getStateForPlacement(context);
            Direction facing = state.getValue(FACING);
            BlockPos pos = context.getClickedPos();
            return state.setValue(LEFT, joins(state, context.getLevel().getBlockState(pos.relative(facing.getCounterClockWise()))))
                .setValue(RIGHT, joins(state, context.getLevel().getBlockState(pos.relative(facing.getClockWise()))));
        }

        private boolean joins(BlockState state, BlockState neighbor) {
            return neighbor.getBlock() == this && neighbor.getValue(FACING) == state.getValue(FACING);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at,
                BlockState neighbor, RandomSource random) {
            Direction facing = state.getValue(FACING);
            return side == facing.getCounterClockWise() ? state.setValue(LEFT, joins(state, neighbor))
                : side == facing.getClockWise() ? state.setValue(RIGHT, joins(state, neighbor)) : state;
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            BlockState turned = super.mirror(state, mirror);
            return mirror == Mirror.NONE ? turned : turned.setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT));
        }
    }
}
