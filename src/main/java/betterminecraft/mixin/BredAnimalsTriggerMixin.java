package betterminecraft.mixin;

import betterminecraft.jobs.JobTracker;
import net.minecraft.advancements.triggers.BredAnimalsTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts bred animals for jobs. */
@Mixin(BredAnimalsTrigger.class)
abstract class BredAnimalsTriggerMixin {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void betterMinecraftMod$count(ServerPlayer player, Animal parent, Animal partner, AgeableMob child, CallbackInfo ci) {
        JobTracker.bred(player, parent, child);
    }
}
