package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.flag.Flag;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Draws flagpoles, and flags as cloth in the wind. The same wind blows over the whole land: it slowly turns, comes in
 * gusts, and gets stronger in rain and storm. The less wind there is, the more the cloth hangs down.
 */
public final class FlagRenderer implements BlockEntityRenderer<Flag.Entity, FlagRenderer.State> {
    private static final Identifier METAL = Compat.modId("textures/block/stainless_steel.png");
    private static final Identifier GOLD = Identifier.withDefaultNamespace("textures/block/gold_block.png");
    /** All pictures of flags are as wide as this in relation to their height. */
    private static final float SHAPE = 1.5F;
    private static final int VIEW = 256;
    private static final int COLUMNS = 24;
    private static final int ROWS = 8;
    private static final int SIDES = 8;
    private static final float TURN = Mth.TWO_PI;

    /** What to draw. */
    public static final class State extends BlockEntityRenderState {
        Identifier cloth;
        float height;
        float length;
        /** In seconds. */
        float time;
        /** From 0, still air, to about 1.5, a storm. */
        float wind;
        /** Where the wind blows to. */
        float direction;
        int columns;
        int light;
    }

    public FlagRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW;
    }

    @Override
    public void extractRenderState(Flag.Entity flag, State state, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(flag, state, partial, camera, overlay);
        Level level = flag.getLevel();
        BlockPos pos = flag.getBlockPos();
        state.cloth = Compat.modId("textures/flag/" + ((Flag) flag.getBlockState().getBlock()).country.code() + ".png");
        state.height = Flag.height(flag.getBlockState());
        state.length = Flag.length(flag.getBlockState());
        // Starts again after an hour, or the numbers would get too large to be exact
        double seconds = (level.getGameTime() % 72_000 + partial) / 20;
        // Gusts travel over the land
        double at = seconds - (pos.getX() + pos.getZ()) / 14.0;
        double gust = 0.5 + 0.28 * Math.sin(at * 0.43) + 0.14 * Math.sin(at * 1.07 + 1) + 0.08 * Math.sin(at * 2.3 + 2);
        float rain = level.getRainLevel(partial);
        float storm = level.getThunderLevel(partial);
        state.wind = (float) (0.22 + 0.5 * gust + rain * (0.25 + 0.2 * gust) + storm * (0.2 + 0.3 * gust));
        state.direction = (float) (0.9 + 0.7 * Math.sin(seconds * TURN / 600) + 0.12 * Math.sin(at * 0.31) + 0.05 * Math.sin(at * 0.9));
        state.time = (float) at;
        state.light = net.minecraft.util.LightCoordsUtil.getLightCoords(level, pos.above((int) state.height - 1));
        double far = camera.distanceToSqr(Vec3.atCenterOf(pos));
        state.columns = far < 32 * 32 ? COLUMNS : far < 80 * 80 ? COLUMNS / 2 : COLUMNS / 4;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        float thick = 0.045F + state.height * 0.004F;
        nodes.submitCustomGeometry(pose, RenderTypes.entitySolid(METAL), (last, out) -> tube(state, last, out, 0.1F, state.height, thick, thick * 0.7F));
        nodes.submitCustomGeometry(pose, RenderTypes.entitySolid(GOLD), (last, out) -> ball(state, last, out, state.height + thick * 1.2F, thick * 2.1F));
        nodes.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(state.cloth), (last, out) -> cloth(state, last, out, thick));
        pose.popPose();
    }

    private static void vertex(State state, PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        out.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(state.light).setNormal(pose, nx, ny, nz);
    }

    private static void tube(State state, PoseStack.Pose pose, VertexConsumer out, float from, float to, float below, float above) {
        for (int i = 0; i < SIDES; i++) {
            float a = TURN * i / SIDES;
            float b = TURN * (i + 1) / SIDES;
            float ax = Mth.cos(a);
            float az = Mth.sin(a);
            float bx = Mth.cos(b);
            float bz = Mth.sin(b);
            float u = i / (float) SIDES;
            float next = (i + 1) / (float) SIDES;
            vertex(state, pose, out, ax * above, to, az * above, u, 0, ax, 0, az);
            vertex(state, pose, out, bx * above, to, bz * above, next, 0, bx, 0, bz);
            vertex(state, pose, out, bx * below, from, bz * below, next, 1, bx, 0, bz);
            vertex(state, pose, out, ax * below, from, az * below, u, 1, ax, 0, az);
        }
    }

    private static void ball(State state, PoseStack.Pose pose, VertexConsumer out, float y, float radius) {
        int rings = SIDES / 2;
        for (int ring = 0; ring < rings; ring++) {
            float top = Mth.PI * ring / rings;
            float bottom = Mth.PI * (ring + 1) / rings;
            for (int i = 0; i < SIDES; i++) {
                float a = TURN * i / SIDES;
                float b = TURN * (i + 1) / SIDES;
                point(state, pose, out, y, radius, a, top);
                point(state, pose, out, y, radius, b, top);
                point(state, pose, out, y, radius, b, bottom);
                point(state, pose, out, y, radius, a, bottom);
            }
        }
    }

    private static void point(State state, PoseStack.Pose pose, VertexConsumer out, float y, float radius, float around, float down) {
        float x = Mth.cos(around) * Mth.sin(down);
        float up = Mth.cos(down);
        float z = Mth.sin(around) * Mth.sin(down);
        vertex(state, pose, out, x * radius, y + up * radius, z * radius, 0.3F + x * 0.2F, 0.3F + up * 0.2F, x, up, z);
    }

    private static void cloth(State state, PoseStack.Pose pose, VertexConsumer out, float thick) {
        int columns = state.columns;
        int rows = Math.max(2, ROWS * columns / COLUMNS);
        float high = state.length / SHAPE;
        float[] x = new float[(columns + 1) * (rows + 1)];
        float[] y = new float[x.length];
        float[] z = new float[x.length];
        float forwardX = Mth.cos(state.direction);
        float forwardZ = Mth.sin(state.direction);
        float wind = Math.min(state.wind, 1.6F);
        float top = state.height - thick * 1.5F;
        // Waves run along the cloth, away from the pole. Larger flags move more slowly
        float slow = 1 / Mth.sqrt(state.length / 2.6F);
        float step = 1F / columns;
        for (int r = 0; r <= rows; r++) {
            float v = r / (float) rows;
            float along = thick * 0.8F;
            float drop = 0;
            for (int c = 0; c <= columns; c++) {
                float u = c * step;
                // How steeply this part hangs. The free end more than the part at the pole, and all of it less in strong wind
                float hang = Math.clamp(1.25F - wind * 1.15F, 0.03F, 1.2F) * (0.35F + 0.65F * u);
                hang += 0.06F * Mth.sin(state.time * 3.1F * slow - u * 5);
                if (c > 0) {
                    along += Mth.cos(hang) * step * state.length * (0.97F - 0.05F * Math.min(1, wind));
                    drop += Mth.sin(hang) * step * state.length;
                }
                float free = Math.min(1, u * 1.6F);
                float wave = Mth.sin(u * 7.5F - state.time * 5.2F * slow + v * 0.9F) * (0.045F + 0.055F * wind)
                    + Mth.sin(u * 13 - state.time * 9.1F * slow - v * 1.7F) * 0.028F * wind
                    + Mth.sin(u * 23 - state.time * 17 * slow + v * 3) * 0.013F * Math.max(0, wind - 0.6F);
                float side = wave * free * state.length;
                int i = r * (columns + 1) + c;
                x[i] = forwardX * along - forwardZ * side;
                z[i] = forwardZ * along + forwardX * side;
                y[i] = top - v * high * (1 - 0.04F * free * wind) - drop - 0.02F * state.length * Mth.sin(u * 7.5F - state.time * 5.2F * slow) * free * v;
            }
        }
        float[] nx = new float[x.length];
        float[] ny = new float[x.length];
        float[] nz = new float[x.length];
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= columns; c++) {
                int i = r * (columns + 1) + c;
                int left = c == 0 ? i : i - 1;
                int right = c == columns ? i : i + 1;
                int up = r == 0 ? i : i - columns - 1;
                int down = r == rows ? i : i + columns + 1;
                float ax = x[right] - x[left];
                float ay = y[right] - y[left];
                float az = z[right] - z[left];
                float bx = x[down] - x[up];
                float by = y[down] - y[up];
                float bz = z[down] - z[up];
                float px = ay * bz - az * by;
                float py = az * bx - ax * bz;
                float pz = ax * by - ay * bx;
                float size = Math.max(1e-6F, Mth.sqrt(px * px + py * py + pz * pz));
                nx[i] = px / size;
                ny[i] = py / size;
                nz[i] = pz / size;
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int a = r * (columns + 1) + c;
                int b = a + 1;
                int d = a + columns + 1;
                int e = d + 1;
                // Both sides, each with its own light
                corner(state, pose, out, x, y, z, nx, ny, nz, a, columns, rows, -1);
                corner(state, pose, out, x, y, z, nx, ny, nz, b, columns, rows, -1);
                corner(state, pose, out, x, y, z, nx, ny, nz, e, columns, rows, -1);
                corner(state, pose, out, x, y, z, nx, ny, nz, d, columns, rows, -1);
                corner(state, pose, out, x, y, z, nx, ny, nz, d, columns, rows, 1);
                corner(state, pose, out, x, y, z, nx, ny, nz, e, columns, rows, 1);
                corner(state, pose, out, x, y, z, nx, ny, nz, b, columns, rows, 1);
                corner(state, pose, out, x, y, z, nx, ny, nz, a, columns, rows, 1);
            }
        }
    }

    private static void corner(State state, PoseStack.Pose pose, VertexConsumer out, float[] x, float[] y, float[] z, float[] nx, float[] ny, float[] nz,
            int i, int columns, int rows, int side) {
        vertex(state, pose, out, x[i], y[i], z[i], i % (columns + 1) / (float) columns, i / (columns + 1) / (float) rows, nx[i] * side, ny[i] * side, nz[i] * side);
    }
}
