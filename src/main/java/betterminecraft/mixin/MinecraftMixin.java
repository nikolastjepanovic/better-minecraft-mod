package betterminecraft.mixin;

import betterminecraft.client.DroneView;
import betterminecraft.client.RepulsorView;
import betterminecraft.client.VehicleView;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives clicks another meaning. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void betterMinecraftMod$fly(CallbackInfo ci) {
        DroneView.keys((Minecraft) (Object) this);
        VehicleView.tick((Minecraft) (Object) this);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuseUse(CallbackInfo ci) {
        if (DroneView.blocksClicks((Minecraft) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuseAttack(boolean down, CallbackInfo ci) {
        if (DroneView.isFlying()) {
            ci.cancel();
        }
    }

    /** The end of this method is only reached if no block, creature or item had a use for the click. */
    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void betterMinecraftMod$fire(CallbackInfo ci) {
        RepulsorView.press((Minecraft) (Object) this);
    }
}
