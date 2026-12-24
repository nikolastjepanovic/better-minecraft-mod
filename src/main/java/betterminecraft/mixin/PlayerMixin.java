package betterminecraft.mixin;

import betterminecraft.power.Drone;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A drone does not pick up items or experience. */
@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "touch", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$ignore(Entity entity, CallbackInfo ci) {
        if (Drone.isFlying((Player) (Object) this)) {
            ci.cancel();
        }
    }
}
