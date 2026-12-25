package betterminecraft.mixin;

import betterminecraft.jobs.Missions;
import betterminecraft.jobs.Work;
import net.minecraft.advancements.triggers.LootTableTrigger;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notices opened treasure chests. */
@Mixin(LootTableTrigger.class)
abstract class LootTableTriggerMixin {
    @Inject(method = "trigger", at = @At("HEAD"))
    private void betterMinecraftMod$count(ServerPlayer player, ResourceKey<LootTable> table, CallbackInfo ci) {
        Work.looted(player, table.identifier().getPath());
        Missions.looted(player);
    }
}
