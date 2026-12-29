package betterminecraft.mixin;

import betterminecraft.BetterMinecraftMod;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Saves the economy in the same moment as the world, and keeps the machines running. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    @Inject(method = "saveAllChunks", at = @At("RETURN"))
    private void betterMinecraftMod$save(CallbackInfoReturnable<Boolean> ci) {
        BetterMinecraftMod.save((MinecraftServer) (Object) this);
    }

    /** Before the world is saved the last time. */
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void betterMinecraftMod$stop(CallbackInfo ci) {
        BetterMinecraftMod.stop((MinecraftServer) (Object) this);
    }

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void betterMinecraftMod$tick(CallbackInfo ci) {
        BetterMinecraftMod.tick((MinecraftServer) (Object) this);
    }
}
