package betterminecraft.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
//? if <1.20.5 {
/*import betterminecraft.tools.Digging;
import betterminecraft.tools.SuperTool;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}

/** Makes super tools last longer. Since 1.20.5 the item itself says how long, and nothing is needed here. */
@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    //? if <1.20.5 {
    /*@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$lastLonger(CallbackInfoReturnable<Boolean> ci) {
        ItemStack stack = (ItemStack) (Object) this;
        if (SuperTool.of(stack) != null && !Digging.losesDurability(stack)) {
            ci.setReturnValue(false);
        }
    }
    *///?}
}
