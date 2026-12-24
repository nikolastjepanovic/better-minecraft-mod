package betterminecraft.mixin;

import betterminecraft.inventory.ExtraSlots;
import betterminecraft.power.Drone;
import betterminecraft.power.Suit;
import betterminecraft.vehicle.Helicopter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A drone does not pick up items or experience, and nobody is hurt by a fall in the power suit. */
@Mixin(Player.class)
abstract class PlayerMixin implements ExtraSlots.Owner {
    /** Made when it is first asked for, because the inventory window is older than the fields of this class. */
    @Unique
    private ExtraSlots betterMinecraftMod$extra;

    @Override
    public ExtraSlots betterMinecraftMod$extraSlots() {
        if (betterMinecraftMod$extra == null) {
            betterMinecraftMod$extra = new ExtraSlots((Player) (Object) this);
        }
        return betterMinecraftMod$extra;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void betterMinecraftMod$save(ValueOutput output, CallbackInfo ci) {
        betterMinecraftMod$extraSlots().save(output);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void betterMinecraftMod$load(ValueInput input, CallbackInfo ci) {
        betterMinecraftMod$extraSlots().load(input);
    }

    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$stay(CallbackInfoReturnable<Boolean> ci) {
        if (((Player) (Object) this).getVehicle() instanceof Helicopter helicopter && !helicopter.canLeave()) {
            ci.setReturnValue(false);
        }
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$land(double distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (Suit.isComplete((Player) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "touch", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$ignore(Entity entity, CallbackInfo ci) {
        if (Drone.isFlying((Player) (Object) this)) {
            ci.cancel();
        }
    }
}
