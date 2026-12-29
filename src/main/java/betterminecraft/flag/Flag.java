package betterminecraft.flag;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The foot of a flagpole. The pole and the cloth in the wind are drawn by the client. */
public final class Flag extends BaseEntityBlock {
    public static final long CENTS = 250_00;
    /** The height of the pole, in blocks, for each value of {@link #SIZE}. */
    private static final int[] HEIGHTS = {3, 5, 8, 12, 18};
    /** The length of the cloth. */
    private static final float[] LENGTHS = {1.6F, 2.6F, 4.2F, 6.2F, 9.5F};
    private static final IntegerProperty SIZE = IntegerProperty.create("size", 0, HEIGHTS.length - 1);
    private static final VoxelShape SHAPE = box(5, 0, 5, 11, 16, 11);

    private static final Map<String, Flag> FLAGS = new LinkedHashMap<>();
    private static BlockEntityType<Entity> type;

    public final Countries.Country country;

    private Flag(Countries.Country country, Properties properties) {
        super(properties);
        this.country = country;
        registerDefaultState(defaultBlockState().setValue(SIZE, 1));
    }

    public static void registerBlocks(BiConsumer<String, Block> register) {
        for (Countries.Country country : Countries.all()) {
            Flag flag = new Flag(country, Compat.furnitureProperties(country.id()).strength(0.8F, 3));
            register.accept(country.id(), flag);
            FLAGS.put(country.code(), flag);
        }
        type = Compat.registerBlockEntity("flag", Entity::new, FLAGS.values().toArray(Block[]::new));
    }

    public static BlockEntityType<Entity> type() {
        return type;
    }

    public static Flag of(Countries.Country country) {
        return FLAGS.get(country.code());
    }

    public static List<Flag> all() {
        return Collections.unmodifiableList(new ArrayList<>(FLAGS.values()));
    }

    public static int height(BlockState state) {
        return HEIGHTS[state.getValue(SIZE)];
    }

    public static float length(BlockState state) {
        return LENGTHS[state.getValue(SIZE)];
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIZE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos at,
            BlockState neighbor, RandomSource random) {
        return side == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    /** A taller pole with a larger flag, and after the tallest the smallest again. Sneaking goes back. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            int size = Math.floorMod(state.getValue(SIZE) + (player.isShiftKeyDown() ? -1 : 1), HEIGHTS.length);
            level.setBlock(pos, state.setValue(SIZE, size), 3);
            level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.BLOCKS, 0.8F, 1.3F - 0.1F * size);
            Compat.hint((ServerPlayer) player, Compat.text(HEIGHTS[size] + " blocks high", ChatFormatting.YELLOW));
        }
        return InteractionResult.SUCCESS;
    }

    /** One hears it flap in the rain. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (level.isRaining() && random.nextInt(level.isThundering() ? 3 : 7) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + height(state), pos.getZ() + 0.5, SoundEvents.PHANTOM_FLAP, SoundSource.BLOCKS,
                0.5F + 0.2F * state.getValue(SIZE), 0.6F + random.nextFloat() * 0.2F, false);
        }
    }

    /** Only there to be drawn. */
    public static final class Entity extends BlockEntity {
        Entity(BlockPos pos, BlockState state) {
            super(type, pos, state);
        }
    }
}
