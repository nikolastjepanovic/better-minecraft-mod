package betterminecraft.mixin;

import betterminecraft.jobs.JobTracker;
import net.minecraft.advancements.triggers.LootTableTrigger;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts opened treasure chests for jobs. */
@Mixin(LootTableTrigger.class)
abstract class LootTableTriggerMixin {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void betterMinecraftMod$count(ServerPlayer player, ResourceKey<LootTable> table, CallbackInfo ci) {
        JobTracker.looted(player, table.identifier().getPath());
    }
}
