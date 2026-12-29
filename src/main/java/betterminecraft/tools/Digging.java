package betterminecraft.tools;

import betterminecraft.Compat;
import betterminecraft.power.PowerBlock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Decides which blocks go together with the one a super tool breaks. */
public final class Digging {
    private static final int MAX_LOGS = 512;
    private static final int MAX_LEAVES = 1500;
    /** Leaves decay beyond this distance from a log, so a tree never has any further away. */
    private static final int LEAF_REACH = 6;
    /** Fewer natural leaves than this is a building, not a tree. */
    private static final int MIN_LEAVES = 4;
    /** Extra blocks may be this hard at least, so ores come along with stone but obsidian does not. */
    private static final float ORE_HARDNESS = 4.5F;
    private static final Random RANDOM = new Random();

    private final ItemStack tool;
    private final List<BlockPos> blocks;
    /** Durability used on top of the block that was hit. */
    private final int wear;

    private Digging(ItemStack tool, List<BlockPos> blocks, int wear) {
        this.tool = tool;
        this.blocks = blocks;
        this.wear = wear;
    }

    /** Called before the block is broken. Null if nothing else should break. */
    public static Digging plan(ServerPlayer player, BlockPos pos) {
        ItemStack stack = player.getMainHandItem();
        SuperTool tool = SuperTool.of(stack);
        if (tool == null) {
            return null;
        }
        tool.refresh(stack);
        if (Compat.isSneaking(player)) {
            return null;
        }
        Level level = Compat.level(player);
        if (tool.kind == SuperTool.Kind.AXE) {
            return tree(stack, level, pos);
        }
        BlockState hit = level.getBlockState(pos);
        if (stack.getDestroySpeed(hit) <= 1) {
            return null;
        }
        float hardest = Math.max(ORE_HARDNESS, hit.getDestroySpeed(level, pos));
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos p : square(pos, face(player, pos), tool.size)) {
            BlockState state = level.getBlockState(p);
            float hardness = state.getDestroySpeed(level, p);
            if (!p.equals(pos) && !(state.getBlock() instanceof PowerBlock) && stack.getDestroySpeed(state) > 1 && hardness >= 0 && hardness <= hardest && !Compat.hasBlockEntity(state)) {
                blocks.add(p);
            }
        }
        return new Digging(stack, blocks, blocks.isEmpty() ? 0 : tool.size - 1);
    }

    // --- squares

    private static Direction.Axis face(ServerPlayer player, BlockPos pos) {
        HitResult hit = player.pick(8, 1, false);
        if (hit instanceof BlockHitResult && ((BlockHitResult) hit).getBlockPos().equals(pos)) {
            return ((BlockHitResult) hit).getDirection().getAxis();
        }
        Vec3 eye = player.getEyePosition(1);
        double x = Math.abs(pos.getX() + 0.5 - eye.x);
        double y = Math.abs(pos.getY() + 0.5 - eye.y);
        double z = Math.abs(pos.getZ() + 0.5 - eye.z);
        return y > x && y > z ? Direction.Axis.Y : x > z ? Direction.Axis.X : Direction.Axis.Z;
    }

    /** The square lies on the face that was hit. In walls it starts one block lower, so tunnels keep a level floor. */
    static List<BlockPos> square(BlockPos center, Direction.Axis axis, int size) {
        int low = -((size - 1) / 2);
        List<BlockPos> result = new ArrayList<>();
        for (int a = low; a < low + size; a++) {
            for (int b = 0; b < size; b++) {
                if (axis == Direction.Axis.Y) {
                    result.add(center.offset(a, 0, low + b));
                } else if (axis == Direction.Axis.X) {
                    result.add(center.offset(0, b - 1, a));
                } else {
                    result.add(center.offset(a, b - 1, 0));
                }
            }
        }
        return result;
    }

    // --- trees

    private static Digging tree(ItemStack stack, Level level, BlockPos start) {
        if (!isLog(level.getBlockState(start))) {
            return null;
        }
        Set<BlockPos> logs = new LinkedHashSet<>(Collections.singleton(start));
        Deque<BlockPos> queue = new ArrayDeque<>(logs);
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
            for (BlockPos p : around(queue.remove())) {
                if (!logs.contains(p) && isLog(level.getBlockState(p))) {
                    logs.add(p);
                    queue.add(p);
                }
            }
        }

        // The hat of a huge fungus has gaps, and the floor around it may be made of the same blocks
        boolean isFungus = Compat.id(level.getBlockState(start).getBlock()).endsWith("_stem");
        int ground = isFungus ? logs.stream().mapToInt(BlockPos::getY).min().getAsInt() : level.getMinY();
        Map<BlockPos, Integer> leaves = new HashMap<>();
        queue.addAll(logs);
        while (!queue.isEmpty() && leaves.size() < MAX_LEAVES) {
            BlockPos from = queue.remove();
            int distance = leaves.getOrDefault(from, 0) + 1;
            for (BlockPos p : isFungus ? around(from) : sides(from)) {
                if (p.getY() >= ground && distance <= LEAF_REACH && !leaves.containsKey(p) && isNaturalLeaf(level.getBlockState(p))
                        && !touches(p, q -> !logs.contains(q) && isLog(level.getBlockState(q)))) {
                    leaves.put(p, distance);
                    queue.add(p);
                }
            }
        }
        if (leaves.size() < MIN_LEAVES) {
            return null;
        }
        logs.remove(start);
        List<BlockPos> blocks = new ArrayList<>(logs);
        blocks.addAll(leaves.keySet());
        return new Digging(stack, blocks, logs.size() / 4);
    }

    private static List<BlockPos> sides(BlockPos p) {
        List<BlockPos> result = new ArrayList<>(6);
        for (Direction side : Direction.values()) {
            result.add(p.relative(side));
        }
        return result;
    }

    private static List<BlockPos> around(BlockPos p) {
        List<BlockPos> result = new ArrayList<>(26);
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || y != 0 || z != 0) {
                        result.add(p.offset(x, y, z));
                    }
                }
            }
        }
        return result;
    }

    private static boolean touches(BlockPos p, Predicate<BlockPos> what) {
        for (Direction side : Direction.values()) {
            if (what.test(p.relative(side))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLog(BlockState state) {
        String id = Compat.id(state.getBlock());
        return (id.endsWith("_log") || id.endsWith("_stem") && (id.contains("crimson") || id.contains("warped")))
            && !id.contains("stripped");
    }

    /** Leaves placed by a player are "persistent" and stay. */
    private static boolean isNaturalLeaf(BlockState state) {
        if (state.getBlock() instanceof LeavesBlock) {
            return !state.getValue(LeavesBlock.PERSISTENT);
        }
        String id = Compat.id(state.getBlock());
        return id.endsWith("_wart_block") || id.endsWith(":shroomlight");
    }

    // --- digging

    /** @param destroy breaks one block the way the player would, with drops and statistics */
    public void run(ServerPlayer player, Predicate<BlockPos> destroy) {
        if (tool.isEmpty() || player.getMainHandItem() != tool) {
            return; // it broke on the first block
        }
        int damage = tool.getDamageValue();
        for (BlockPos p : blocks) {
            if (Compat.level(player).mayInteract(player, p)) { // not beyond the world border or in the protected spawn
                tool.setDamageValue(0); // so that it cannot break in here
                destroy.test(p);
            }
        }
        tool.setDamageValue(player.isCreative() ? damage : damage + wear(damage));
    }

    /** Never breaks the tool; that only happens on a normal hit. */
    private int wear(int damage) {
        int unbreaking = Enchants.get(tool).getOrDefault("unbreaking", 0);
        int used = 0;
        for (int i = 0; i < wear; i++) {
            if (RANDOM.nextInt(unbreaking + 1) == 0 && losesDurability(tool)) {
                used++;
            }
        }
        return Math.max(0, Math.min(used, tool.getMaxDamage() - 1 - damage));
    }

    /** Always true, except for a tool from an old world with the durability of a netherite tool. It ignores a share of the damage instead. */
    public static boolean losesDurability(ItemStack stack) {
        return RANDOM.nextInt(SuperTool.DURABILITY) < stack.getMaxDamage();
    }
}
