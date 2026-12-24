package betterminecraft.mixin;

import betterminecraft.client.RepulsorView;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The end of this method is only reached if no block, creature or item had a use for the click. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void betterMinecraftMod$fire(CallbackInfo ci) {
        RepulsorView.press((Minecraft) (Object) this);
    }
}
