package betterminecraft.mixin;

import betterminecraft.jobs.JobTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts kills for jobs. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "awardKillScore", at = @At("HEAD"))
    private void betterMinecraftMod$count(Entity victim, DamageSource source, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (victim != player) {
            JobTracker.killed(player, victim, source.getWeaponItem(), source.isDirect() && source.getDirectEntity() == player);
        }
    }
}
