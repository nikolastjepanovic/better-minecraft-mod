package betterminecraft.mixin;

import betterminecraft.jobs.Missions;
import betterminecraft.power.Drone;
import betterminecraft.power.Suit;
import betterminecraft.travel.Travel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The power suit lets less through than any other armor, and missions hear of every death. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "die", at = @At("HEAD"))
    private void betterMinecraftMod$died(DamageSource source, CallbackInfo ci) {
        Missions.died((LivingEntity) (Object) this);
    }

    @Inject(method = "createItemStackToDrop", at = @At("RETURN"))
    private void betterMinecraftMod$dropped(ItemStack stack, boolean everywhere, boolean named, CallbackInfoReturnable<ItemEntity> cir) {
        Travel.dropped((LivingEntity) (Object) this, cir.getReturnValue());
    }

    /** A drone would leave the body of its player behind, and the portal in the End even shows the end of the game. */
    @Inject(method = "canUsePortal", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$stay(boolean withPassengers, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && Drone.isFlying(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$protect(DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof Player && !source.is(DamageTypeTags.BYPASSES_ARMOR) && Suit.isComplete((Player) (Object) this)) {
            cir.setReturnValue(cir.getReturnValue() / Suit.STRENGTH);
        }
    }
}
