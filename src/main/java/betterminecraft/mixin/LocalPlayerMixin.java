package betterminecraft.mixin;

import betterminecraft.power.Drone;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Spectators keep flying when they touch the ground or press jump twice, and so do drones. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    @Redirect(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isSpectator()Z"))
    private boolean betterMinecraftMod$keepFlying(MultiPlayerGameMode mode) {
        return mode.isSpectator() || Drone.isFlying((LocalPlayer) (Object) this);
    }
}
