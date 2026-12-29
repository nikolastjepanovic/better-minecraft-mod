package betterminecraft.furniture;

import betterminecraft.Compat;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** As wide as three blocks. It hangs if it is put on a wall, and stands if it is put on something. */
final class Television extends Fixture {
    /** 0 is off. */
    static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 5);
    private static final BooleanProperty WALL = BooleanProperty.create("wall");
    private static final java.util.Map<Direction, VoxelShape> HANGING = shapes(-14, -4.4, 14.2, 30, 20.4, 16);

    Television(Properties properties) {
        super(properties, -14, 2.2, 7, 30, 27, 9, 5, 0, 5.3, 11, 2.2, 11.2);
        registerDefaultState(defaultBlockState().setValue(CHANNEL, 0).setValue(WALL, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CHANNEL, WALL);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(WALL) ? HANGING.get(state.getValue(FACING)) : super.getShape(state, level, pos, context);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction side = context.getClickedFace();
        BlockState state = super.getStateForPlacement(context).setValue(WALL, side.getAxis().isHorizontal());
        if (side.getAxis().isHorizontal()) {
            state = state.setValue(FACING, side);
        }
        for (Direction beside : new Direction[] {left(state), right(state)}) {
            if (!context.getLevel().getBlockState(context.getClickedPos().relative(beside)).canBeReplaced()) {
                if (context.getPlayer() instanceof ServerPlayer player) {
                    Compat.hint(player, Compat.text("The television needs a free block on both sides", ChatFormatting.RED));
                }
                return null;
            }
        }
        return state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            int channel = state.getValue(CHANNEL);
            int next = player.isShiftKeyDown() ? channel > 0 ? 0 : 1 : channel % 5 + 1;
            level.setBlock(pos, state.setValue(CHANNEL, next), 3);
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.3F, next == 0 ? 1.2F : 1.7F);
        }
        return InteractionResult.SUCCESS;
    }
}
