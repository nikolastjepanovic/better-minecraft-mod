package betterminecraft.client;

import betterminecraft.furniture.Wardrobe;
import betterminecraft.furniture.WardrobeContents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Puts the contents of a wardrobe on its shelves. */
public final class WardrobeRenderer implements BlockEntityRenderer<WardrobeContents, WardrobeRenderer.State> {
    private static final int COLUMNS = 3;
    private static final float SIZE = 0.25F;
    /** The height between two shelves. */
    private static final float ROOM = 4.1F / 16;
    private static final float DISTANCE = 0.29F;
    /** Where things stand on each shelf, from the top. */
    private static final float[] SHELVES = {11.1F / 16, 5.9F / 16, 1.02F / 16};

    private final ItemModelResolver models;

    /** What to draw. */
    public static final class State extends BlockEntityRenderState {
        final ItemStackRenderState[] items = new ItemStackRenderState[WardrobeContents.VISIBLE];
        int count;
        float angle;
    }

    public WardrobeRenderer(BlockEntityRendererProvider.Context context) {
        models = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(WardrobeContents contents, State state, float partial, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(contents, state, partial, camera, overlay);
        state.angle = -contents.getBlockState().getValue(Wardrobe.FACING).toYRot();
        List<ItemStack> visible = Wardrobe.showsContents(contents.getBlockState()) ? contents.visible() : List.of();
        state.count = visible.size();
        for (int i = 0; i < state.count; i++) {
            state.items[i] = new ItemStackRenderState();
            models.updateForTopItem(state.items[i], visible.get(i), ItemDisplayContext.ON_SHELF, contents.getLevel(), null, i);
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        for (int i = 0; i < state.count; i++) {
            pose.pushPose();
            pose.translate(0.5F, SHELVES[i / COLUMNS], 0.5F);
            pose.rotateDegrees(Axis.YP, state.angle);
            pose.translate((i % COLUMNS - 1) * DISTANCE, 0, 0);
            // Tall things, such as shields, are made to fit
            AABB box = state.items[i].getModelBoundingBox();
            float size = (float) Math.min(SIZE, ROOM / Math.max(0.01, box.getYsize()));
            pose.scale(size, size, size);
            pose.translate(0, -box.minY, 0);
            state.items[i].submit(pose, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
    }
}
