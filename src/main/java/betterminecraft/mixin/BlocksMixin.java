package betterminecraft.mixin;

import betterminecraft.power.PowerItems;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the blocks of this mod right after the game's own. */
@Mixin(Blocks.class)
abstract class BlocksMixin {
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void betterMinecraftMod$register(CallbackInfo ci) {
        PowerItems.registerBlocks();
    }
}
