package betterminecraft.mixin;

import betterminecraft.power.Drone;
import betterminecraft.vehicle.Helicopter;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spectators keep flying when they touch the ground or press jump twice, and so do drones. Also steers the helicopter. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Shadow
    public ClientInput input;

    @Inject(method = "rideTick", at = @At("TAIL"))
    private void betterMinecraftMod$steer(CallbackInfo ci) {
        if (((LocalPlayer) (Object) this).getControlledVehicle() instanceof Helicopter helicopter) {
            helicopter.setInput(input.keyPresses);
        }
    }

    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isSpectator()Z"))
    private boolean betterMinecraftMod$keepFlying(MultiPlayerGameMode mode) {
        return mode.isSpectator() || Drone.isFlying((LocalPlayer) (Object) this);
    }
}
