package betterminecraft.furniture;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Hangs from a rod. All that touch each other and hang on the same side are one curtain, of any size and colors. */
final class Curtain extends Fixture {
    private static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final BooleanProperty LEFT = Table.Row.LEFT;
    private static final BooleanProperty RIGHT = Table.Row.RIGHT;
    private static final int MOST = 1024;

    Curtain(Properties properties) {
        super(properties, 0, 0, 12.4, 16, 16, 16);
        registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(TOP, true).setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN, TOP, LEFT, RIGHT);
    }

    private static boolean joins(BlockState state, BlockState neighbor) {
        return neighbor.getBlock() instanceof Curtain && neighbor.getValue(FACING) == state.getValue(FACING);
    }

    private static BlockState joined(BlockState state, LevelReader level, BlockPos pos) {
        return state.setValue(TOP, !joins(state, level.getBlockState(pos.above()))).setValue(LEFT, joins(state, level.getBlockState(pos.relative(left(state)))))
            .setValue(RIGHT, joins(state, level.getBlockState(pos.relative(right(state)))));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = joined(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
        for (Direction side : new Direction[] {Direction.UP, Direction.DOWN, left(state), right(state)}) {
            BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            if (joins(state, neighbor)) {
                return state.setValue(OPEN, neighbor.getValue(OPEN));
            }
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at,
            BlockState neighbor, RandomSource random) {
        return joined(state, level, pos);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = super.mirror(state, mirror);
        return mirror == Mirror.NONE ? turned : turned.setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            boolean open = !state.getValue(OPEN);
            Set<BlockPos> seen = new HashSet<>();
            Deque<BlockPos> next = new ArrayDeque<>();
            next.add(pos.immutable());
            seen.add(pos.immutable());
            while (!next.isEmpty()) {
                BlockPos at = next.remove();
                // Only the clients have to know: nothing around it changes
                level.setBlock(at, level.getBlockState(at).setValue(OPEN, open), 2 | 16);
                for (Direction side : new Direction[] {Direction.UP, Direction.DOWN, left(state), right(state)}) {
                    BlockPos beside = at.relative(side);
                    if (seen.size() < MOST && level.hasChunkAt(beside) && joins(state, level.getBlockState(beside)) && seen.add(beside)) {
                        next.add(beside);
                    }
                }
            }
            level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.BLOCKS, 0.8F, open ? 0.9F : 0.75F);
        }
        return InteractionResult.SUCCESS;
    }
}
