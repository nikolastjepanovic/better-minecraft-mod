package betterminecraft.power;

import betterminecraft.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
//? if <1.20 {
/*import net.minecraft.world.level.material.PushReaction;
*///?}
//? if <1.20.5 {
/*import net.minecraft.world.InteractionHand;
*///?}

/** The block of a machine. It only passes on what happens to it; the work is done by {@link PowerGrid}. */
public class PowerBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public final Machine machine;

    PowerBlock(Machine machine, Properties properties) {
        super(properties);
        this.machine = machine;
        registerDefaultState(off(defaultBlockState()));
    }

    /** Called by the constructor of Block, so fields are not set yet. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    BlockState off(BlockState state) {
        return state.setValue(LIT, false);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer instanceof ServerPlayer) {
            PowerGrid grid = PowerGrid.of(level);
            if (grid != null) {
                grid.place(level, pos.immutable(), machine, placer.getUUID(), PowerItems.energy(stack));
            }
        }
    }

    /** Called after a player has broken a block. In time, before {@link PowerGrid} takes it for an explosion. */
    public static void brokenBy(ServerPlayer player, BlockPos pos) {
        PowerGrid grid = PowerGrid.of(Compat.level(player));
        if (grid != null) {
            grid.remove(Compat.level(player), pos.immutable(), player.isCreative() ? 0 : 1, !player.isCreative());
        }
    }

    //? if >=1.20.5 {
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return use(level, pos, player);
    }
    //?} elif >=1.15 {
    /*@Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return use(level, pos, player);
    }
    *///?} else {
    /*@Override
    public boolean use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return use(level, pos, player) == InteractionResult.SUCCESS;
    }
    *///?}

    private InteractionResult use(Level level, BlockPos pos, Player player) {
        if (!machine.hasMenu()) {
            return InteractionResult.PASS;
        }
        PowerGrid grid = player instanceof ServerPlayer ? PowerGrid.of(level) : null;
        if (grid != null) {
            grid.open((ServerPlayer) player, level, pos.immutable(), machine);
        }
        return InteractionResult.SUCCESS;
    }

    //? if <1.20 {
    /*@Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.BLOCK;
    }
    *///?}

    //? if <1.16 {
    /*@Override
    public int getLightEmission(BlockState state) {
        return machine == Machine.LAMP && state.getValue(LIT) ? 15 : 0;
    }
    *///?}

    /** A thin cable with an arm towards each neighbor it is connected to. */
    static class Conduit extends PowerBlock {
        private static final Direction[] SIDES = Direction.values();
        private final VoxelShape[] shapes = new VoxelShape[64];

        Conduit(Machine machine, Properties properties) {
            super(machine, properties);
        }

        static BooleanProperty property(Direction side) {
            switch (side) {
                case DOWN:
                    return BlockStateProperties.DOWN;
                case UP:
                    return BlockStateProperties.UP;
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
            for (Direction side : Direction.values()) {
                builder.add(property(side));
            }
        }

        @Override
        BlockState off(BlockState state) {
            for (Direction side : Direction.values()) {
                state = state.setValue(property(side), false);
            }
            return state;
        }

        BlockState connected(java.util.function.Predicate<Direction> to) {
            BlockState state = defaultBlockState();
            for (Direction side : SIDES) {
                state = state.setValue(property(side), to.test(side));
            }
            return state;
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int index = 0;
            for (int i = 0; i < SIDES.length; i++) {
                index |= state.getValue(property(SIDES[i])) ? 1 << i : 0;
            }
            VoxelShape shape = shapes[index];
            if (shape == null) {
                shape = core();
                for (int i = 0; i < SIDES.length; i++) {
                    if ((index & 1 << i) != 0) {
                        Direction d = SIDES[i];
                        shape = Shapes.or(shape, Block.box(low(d.getStepX()), low(d.getStepY()), low(d.getStepZ()),
                            high(d.getStepX()), high(d.getStepY()), high(d.getStepZ())));
                    }
                }
                shapes[index] = shape;
            }
            return shape;
        }

        VoxelShape core() {
            return Block.box(5, 5, 5, 11, 11, 11);
        }

        private static int low(int step) {
            return step < 0 ? 0 : step > 0 ? 11 : 6;
        }

        private static int high(int step) {
            return step < 0 ? 5 : step > 0 ? 16 : 10;
        }
    }
    /** Hurts what touches it, and is too high to jump over. */
    static final class Fence extends Conduit {
        private static final double HEIGHT = 24;

        Fence(Properties properties) {
            super(Machine.FENCE, properties);
        }

        @Override
        VoxelShape core() {
            return Block.box(6, 0, 6, 10, 16, 10);
        }

        @Override
        public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            VoxelShape shape = Block.box(6, 0, 6, 10, HEIGHT, 10);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (state.getValue(property(side))) {
                    int x = side.getStepX();
                    int z = side.getStepZ();
                    shape = Shapes.or(shape, Block.box(x < 0 ? 0 : x > 0 ? 10 : 7, 0, z < 0 ? 0 : z > 0 ? 10 : 7,
                        x < 0 ? 6 : x > 0 ? 16 : 9, HEIGHT, z < 0 ? 6 : z > 0 ? 16 : 9));
                }
            }
            return shape;
        }
    }
}
