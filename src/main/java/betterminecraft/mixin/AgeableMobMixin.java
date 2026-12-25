package betterminecraft.mixin;

import betterminecraft.Growth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Baby villagers grow up faster if the player wants that. */
@Mixin(AgeableMob.class)
abstract class AgeableMobMixin {
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void betterMinecraftMod$hurry(CallbackInfo ci) {
        AgeableMob mob = (AgeableMob) (Object) this;
        if (Growth.speed() > Growth.NORMAL && mob instanceof Villager && mob.level() instanceof ServerLevel && mob.isAlive()
                && mob.getAge() < 0 && mob.canAgeUp() && !mob.isAgeLocked()) {
            mob.setAge(Growth.hurry(mob.getAge()));
        }
    }
}
