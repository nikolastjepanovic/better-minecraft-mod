package betterminecraft.mixin;

import betterminecraft.power.Suit;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The power suit lets less through than any other armor. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$protect(DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof Player && !source.is(DamageTypeTags.BYPASSES_ARMOR) && Suit.isComplete((Player) (Object) this)) {
            cir.setReturnValue(cir.getReturnValue() / Suit.STRENGTH);
        }
    }
}
