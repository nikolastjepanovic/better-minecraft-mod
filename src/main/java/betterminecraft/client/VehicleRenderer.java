package betterminecraft.client;

import betterminecraft.Compat;
import betterminecraft.vehicle.ElectricBoat;
import betterminecraft.vehicle.ElectricVehicle;
import betterminecraft.vehicle.Helicopter;
import betterminecraft.vehicle.Vehicles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Draws the helicopter and the boat from item models, in which 8 pixels are a block. */
public final class VehicleRenderer<T extends VehicleEntity & ElectricVehicle> extends EntityRenderer<T, VehicleRenderer.State> {
    private static final float SCALE = 2;
    private static final float PIXEL = 1 / 8F;

    private final ElectricVehicle.Kind kind;
    /** Body, rotor and tail rotor. Made late, because there are no items yet when the game asks for this renderer. */
    private final String[] names;
    private ItemStack[] parts;

    /** What to draw. */
    public static final class State extends EntityRenderState {
        final ItemStackRenderState body = new ItemStackRenderState();
        final ItemStackRenderState rotor = new ItemStackRenderState();
        final ItemStackRenderState tail = new ItemStackRenderState();
        boolean flies;
        float yaw;
        float pitch;
        float roll;
        float angle;
        float hurt;
    }

    public static VehicleRenderer<Helicopter> helicopter(EntityRendererProvider.Context context) {
        return new VehicleRenderer<>(context, ElectricVehicle.Kind.HELICOPTER, "helicopter_rotor", "helicopter_tail_rotor");
    }

    public static VehicleRenderer<ElectricBoat> boat(EntityRendererProvider.Context context) {
        return new VehicleRenderer<>(context, ElectricVehicle.Kind.BOAT, "electric_boat_propeller", "electric_boat_propeller");
    }

    private VehicleRenderer(EntityRendererProvider.Context context, ElectricVehicle.Kind kind, String rotor, String tail) {
        super(context);
        shadowRadius = kind == ElectricVehicle.Kind.BOAT ? 0.8F : 1.4F;
        this.kind = kind;
        names = new String[] {kind.id + "_body", rotor, tail};
    }

    private ItemStack part(String name) {
        ItemStack stack = new ItemStack(Vehicles.item(kind));
        stack.set(DataComponents.ITEM_MODEL, Compat.modId(name));
        return stack;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    /** The tail and the rotor are longer than what one can bump into. */
    @Override
    protected AABB getBoundingBoxForCulling(T vehicle, float partial) {
        return super.getBoundingBoxForCulling(vehicle, partial).inflate(3);
    }

    @Override
    public void extractRenderState(T vehicle, State state, float partial) {
        super.extractRenderState(vehicle, state, partial);
        state.yaw = vehicle.getYRot(partial);
        float time = vehicle.getHurtTime() - partial;
        state.hurt = time > 0 ? Mth.sin(time) * time * Math.max(0, vehicle.getDamage() - partial) / 40 * vehicle.getHurtDir() : 0;
        if (vehicle instanceof Helicopter helicopter) {
            state.flies = true;
            state.pitch = Mth.lerp(partial, helicopter.pitchBefore, helicopter.pitch);
            state.roll = Mth.lerp(partial, helicopter.rollBefore, helicopter.roll);
            state.angle = Mth.lerp(partial, helicopter.angleBefore, helicopter.angle);
        } else if (vehicle instanceof ElectricBoat boat) {
            state.angle = Mth.lerp(partial, boat.angleBefore, boat.angle);
        }
        if (parts == null) {
            parts = Arrays.stream(names).map(this::part).toArray(ItemStack[]::new);
        }
        resolve(state.body, parts[0], vehicle);
        resolve(state.rotor, parts[1], vehicle);
        resolve(state.tail, parts[2], vehicle);
    }

    private void resolve(ItemStackRenderState state, ItemStack stack, T vehicle) {
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, vehicle.level(), null, 0);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, 180 - state.yaw);
        // It hangs from its rotor
        pose.translate(0, state.flies ? 22 * PIXEL : 0, 0);
        pose.rotateDegrees(Axis.XP, state.hurt - state.pitch);
        pose.rotateDegrees(Axis.ZP, -state.roll);
        pose.translate(0, state.flies ? -22 * PIXEL : 0, 0);
        if (state.flies) {
            // The mast is the middle
            part(state, state.body, pose, nodes, 0, 8, 5, null);
            part(state, state.rotor, pose, nodes, 0, 22.3F, 0, Axis.YP);
            part(state, state.tail, pose, nodes, 1.2F, 14.5F, 25.8F, Axis.XP);
        } else {
            part(state, state.body, pose, nodes, 0, 8, 4, null);
            part(state, state.rotor, pose, nodes, 0, -1.9F, 15.9F, Axis.ZP);
        }
        pose.popPose();
        super.submit(state, pose, nodes, camera);
    }

    /** Puts the middle of a model at a place, given in pixels, and turns it there. */
    private static void part(State state, ItemStackRenderState item, PoseStack pose, SubmitNodeCollector nodes, float x, float y, float z, Axis axis) {
        pose.pushPose();
        pose.translate(x * PIXEL, y * PIXEL, z * PIXEL);
        if (axis != null) {
            pose.rotateDegrees(axis, state.angle % 360);
        }
        pose.scale(SCALE, SCALE, SCALE);
        item.submit(pose, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
