package betterminecraft.mixin;

import betterminecraft.jobs.JobTracker;
import net.minecraft.advancements.triggers.TameAnimalTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts tamed animals for jobs. */
@Mixin(TameAnimalTrigger.class)
abstract class TameAnimalTriggerMixin {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void betterMinecraftMod$count(ServerPlayer player, Animal animal, CallbackInfo ci) {
        JobTracker.tamed(player, animal);
    }
}
