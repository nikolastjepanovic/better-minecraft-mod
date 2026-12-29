package betterminecraft.furniture;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmokerMenu;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Works like a smoker, with four gas burners and an oven. */
final class Stove extends AbstractFurnaceBlock {
    private static final Map<Direction, VoxelShape> SHAPES = Fixture.shapes(0, 0, .6, 16, 16, 16);

    Stove(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Cooker(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createFurnaceTicker(level, type, Furniture.cooker());
    }

    @Override
    protected void openContainer(Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof Cooker cooker) {
            player.openMenu(cooker);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) {
            double x = pos.getX() + (random.nextBoolean() ? 0.26 : 0.74);
            double z = pos.getZ() + (random.nextBoolean() ? 0.28 : 0.72);
            if (random.nextInt(3) == 0) {
                level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 1.1, z, 0, 0.02, 0);
            }
            if (random.nextInt(12) == 0) {
                level.playLocalSound(x, pos.getY() + 1, z, SoundEvents.SMOKER_SMOKE, SoundSource.BLOCKS, 0.6F, 1, false);
            }
        }
    }

    static final class Cooker extends AbstractFurnaceBlockEntity {
        Cooker(BlockPos pos, BlockState state) {
            super(Furniture.cooker(), pos, state, RecipeType.SMOKING);
        }

        @Override
        protected Component getDefaultName() {
            return getBlockState().getBlock().getName();
        }

        @Override
        protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
            return new SmokerMenu(id, inventory, this, dataAccess);
        }
    }
}
