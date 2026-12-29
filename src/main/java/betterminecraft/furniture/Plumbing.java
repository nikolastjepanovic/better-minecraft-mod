package betterminecraft.furniture;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Everything with a water pipe. Buckets and bottles can be filled there. */
class Plumbing extends Fixture {
    Plumbing(Properties properties, double... boxes) {
        super(properties, boxes);
    }

    static void sound(Level level, BlockPos pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean bucket = stack.is(Items.BUCKET);
        if (!bucket && !stack.is(Items.GLASS_BOTTLE)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (!level.isClientSide()) {
            ItemStack full = bucket ? new ItemStack(Items.WATER_BUCKET) : PotionContents.createItemStack(Items.POTION, Potions.WATER);
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, full));
            sound(level, pos, bucket ? SoundEvents.BUCKET_FILL : SoundEvents.BOTTLE_FILL, 1, 1);
        }
        return InteractionResult.SUCCESS;
    }

    /** In the kitchen and in the bathroom. */
    static final class Sink extends Plumbing {
        Sink(Properties properties) {
            super(properties, 0, 0, 1, 16, 16, 16);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                sound(level, pos, SoundEvents.WATER_AMBIENT, 0.7F, 1.6F);
                Direction facing = state.getValue(FACING);
                server.sendParticles(ParticleTypes.FALLING_WATER, pos.getX() + 0.5 + facing.getStepX() * 0.1, pos.getY() + 1.15, pos.getZ() + 0.5 + facing.getStepZ() * 0.1,
                    12, 0.02, 0.05, 0.02, 0);
                player.clearFire();
            }
            return InteractionResult.SUCCESS;
        }
    }

    static final class Toilet extends Plumbing {
        private static final double SEAT = 9.3;

        Toilet(Properties properties) {
            super(properties, 3.5, 0, 2, 12.5, 9.3, 13.4, 2.7, 7.5, 12.6, 13.3, 17.5, 16);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                if (player.isShiftKeyDown()) {
                    sound(level, pos, SoundEvents.PLAYER_SPLASH, 0.5F, 0.7F);
                    sound(level, pos, SoundEvents.BUCKET_EMPTY, 0.7F, 0.6F);
                    server.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.12, 0, 0.12, 0);
                } else {
                    Seat.sit(player, pos, SEAT, state.getValue(FACING));
                }
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** Several beside each other are one long tub. */
    static final class Bathtub extends Plumbing {
        private static final BooleanProperty LEFT = Table.Row.LEFT;
        private static final BooleanProperty RIGHT = Table.Row.RIGHT;
        private static final BooleanProperty FILLED = BooleanProperty.create("filled");
        private static final double SEAT = 4;
        /** By left + 2 * right. */
        private static final java.util.List<Map<Direction, VoxelShape>> INSIDE = java.util.List.of(tub(false, false), tub(true, false), tub(false, true), tub(true, true));

        Bathtub(Properties properties) {
            super(properties, 0, 0, 1, 16, 10.3, 15);
            registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false).setValue(FILLED, false));
        }

        private static Map<Direction, VoxelShape> tub(boolean left, boolean right) {
            return shapes(0, 0, 1, 16, 2, 15, 0, 2, 1, 16, 10.3, 3, 0, 2, 13, 16, 10.3, 15, 0, 2, 3, left ? 0.01 : 2.2, 10.3, 13, right ? 15.99 : 13.8, 2, 3, 16, 10.3, 13);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LEFT, RIGHT, FILLED);
        }

        private boolean joins(BlockState state, BlockState neighbor) {
            return neighbor.getBlock() == this && neighbor.getValue(FACING) == state.getValue(FACING);
        }

        private BlockState joined(BlockState state, LevelReader level, BlockPos pos) {
            return state.setValue(LEFT, joins(state, level.getBlockState(pos.relative(left(state)))))
                .setValue(RIGHT, joins(state, level.getBlockState(pos.relative(right(state)))));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState state = joined(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
            Direction side = state.getValue(LEFT) ? left(state) : right(state);
            BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            return joins(state, neighbor) ? state.setValue(FILLED, neighbor.getValue(FILLED)) : state;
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
            return INSIDE.get((state.getValue(LEFT) ? 1 : 0) + (state.getValue(RIGHT) ? 2 : 0)).get(state.getValue(FACING));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (!player.isShiftKeyDown()) {
                Seat.sit(player, pos, SEAT, state.getValue(LEFT) ? left(state) : state.getValue(RIGHT) ? right(state) : state.getValue(FACING));
                return InteractionResult.SUCCESS;
            }
            boolean filled = !state.getValue(FILLED);
            BlockPos at = pos;
            for (int i = 0; i < 16 && joins(state, level.getBlockState(at.relative(left(state)))); i++) {
                at = at.relative(left(state));
            }
            for (int i = 0; i < 32 && joins(state, level.getBlockState(at)); i++) {
                level.setBlock(at, level.getBlockState(at).setValue(FILLED, filled), 2 | 16);
                at = at.relative(right(state));
            }
            sound(level, pos, filled ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY, 1, 0.8F);
            return InteractionResult.SUCCESS;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (state.getValue(FILLED) && random.nextInt(6) == 0) { // it is warm
                level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 0.7, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.05, 0);
            }
        }
    }

    /** Two blocks high, open at the front. */
    static final class Shower extends Plumbing {
        private static final BooleanProperty RUNNING = BooleanProperty.create("running");
        private static final Map<Direction, VoxelShape> WALLS = shapes(0, 0, 0, 16, 1.2, 16, 0, 1.2, .3, .8, 31.6, 16, 15.2, 1.2, .3, 16, 31.6, 16);

        Shower(Properties properties) {
            super(properties, 0, 0, 0, 16, 31.6, 16);
            registerDefaultState(defaultBlockState().setValue(RUNNING, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(RUNNING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockPos above = context.getClickedPos().above();
            return above.getY() <= context.getLevel().getMaxY() && context.getLevel().getBlockState(above).canBeReplaced() ? super.getStateForPlacement(context) : null;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return WALLS.get(state.getValue(FACING));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide()) {
                boolean running = !state.getValue(RUNNING);
                level.setBlock(pos, state.setValue(RUNNING, running), 3);
                sound(level, pos, SoundEvents.LEVER_CLICK, 0.3F, running ? 1.3F : 1.1F);
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (state.getValue(RUNNING)) {
                for (int i = 0; i < 10; i++) {
                    level.addParticle(ParticleTypes.FALLING_WATER, pos.getX() + 0.35 + random.nextDouble() * 0.3, pos.getY() + 1.72, pos.getZ() + 0.36 + random.nextDouble() * 0.3, 0, 0, 0);
                }
                level.addParticle(ParticleTypes.SPLASH, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 0.1, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0, 0);
                if (random.nextInt(4) == 0) {
                    level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.WEATHER_RAIN, SoundSource.BLOCKS, 0.15F, 1.4F, false);
                }
            }
        }
    }
}
