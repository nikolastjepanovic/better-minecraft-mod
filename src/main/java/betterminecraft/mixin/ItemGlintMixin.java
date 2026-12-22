package betterminecraft.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.20.5 {
/*import betterminecraft.tools.SuperTool;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

/** The purple shine of enchanted items would hide the colors of super tools. Newer items can turn it off themselves. */
@Mixin(ItemStack.class)
abstract class ItemGlintMixin {
    //? if <1.20.5 {
    /*@Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$noShine(CallbackInfoReturnable<Boolean> ci) {
        if (SuperTool.of((ItemStack) (Object) this) != null) {
            ci.setReturnValue(false);
        }
    }
    *///?}
}
