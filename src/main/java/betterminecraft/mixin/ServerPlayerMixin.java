package betterminecraft.mixin;

import betterminecraft.inventory.ExtraSlots;
import betterminecraft.jobs.JobTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts kills for jobs. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "initMenu", at = @At("HEAD"))
    private void betterMinecraftMod$addSlots(AbstractContainerMenu menu, CallbackInfo ci) {
        ExtraSlots.addTo(menu, (ServerPlayer) (Object) this, 0);
    }

    /** After a death, the slots were emptied if the inventory was. */
    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void betterMinecraftMod$restore(ServerPlayer old, boolean everything, CallbackInfo ci) {
        ExtraSlots.of((ServerPlayer) (Object) this).copy(ExtraSlots.of(old));
    }

    @Inject(method = "awardKillScore", at = @At("HEAD"))
    private void betterMinecraftMod$count(Entity victim, DamageSource source, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (victim != player) {
            JobTracker.killed(player, victim, source.getWeaponItem(), source.isDirect() && source.getDirectEntity() == player);
        }
    }
}
