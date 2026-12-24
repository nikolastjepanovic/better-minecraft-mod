package betterminecraft.mixin;

import betterminecraft.client.DroneView;
import betterminecraft.client.RepulsorView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Points the arm of a player at the target of the repulsor, and the sleeve with it. Puts both hands on the controller of a drone. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Shadow
    public abstract ModelPart getArm(HumanoidArm arm);

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void betterMinecraftMod$aim(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && DroneView.holdsController(avatar)) {
            DroneView.hold(getArm(HumanoidArm.RIGHT), getArm(HumanoidArm.LEFT));
            return;
        }
        float raised = RepulsorView.raised();
        Minecraft client = Minecraft.getInstance();
        if (raised > 0 && state instanceof AvatarRenderState avatar && client.player != null && avatar.id == client.player.getId()) {
            ModelPart arm = getArm(state.mainArm);
            arm.xRot += raised * ((float) Math.toRadians(state.xRot - 90) - arm.xRot);
            arm.yRot += raised * ((float) Math.toRadians(state.yRot) - arm.yRot);
            arm.zRot -= raised * arm.zRot;
        }
    }
}
