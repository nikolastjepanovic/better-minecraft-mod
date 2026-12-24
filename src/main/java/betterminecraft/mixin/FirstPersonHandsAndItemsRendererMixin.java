package betterminecraft.mixin;

import betterminecraft.client.RepulsorView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the arm of the power suit, which the game leaves out in first person. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonHandsAndItemsRendererMixin {
    @Inject(method = "submitPlayerArm", at = @At("HEAD"))
    private void betterMinecraftMod$raise(PoseStack pose, SubmitNodeCollector nodes, int light, float height, float swing, InteractionHand hand,
            HumanoidArm arm, PlayerRenderState player, CallbackInfo ci) {
        RepulsorView.raise(pose, arm);
    }

    @Inject(method = "submitPlayerHand", at = @At("TAIL"))
    private void betterMinecraftMod$dress(PoseStack pose, SubmitNodeCollector nodes, int light, HumanoidArm arm, PlayerRenderState player, CallbackInfo ci) {
        RepulsorView.draw(pose, nodes, light, arm, player.avatarRenderState.skin.model());
    }
}
