package betterminecraft.mixin;

import betterminecraft.tools.Enchants;
import betterminecraft.tools.SuperTool;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Super tools are repaired with /repair and enchanted with /upgrade only. Levels above the normal maximum survive the anvil. */
@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
    @Inject(method = "createResult", at = @At("RETURN"))
    private void betterMinecraftMod$refuse(CallbackInfo ci) {
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (SuperTool.of(menu.getSlot(0).getItem()) != null || SuperTool.of(menu.getSlot(1).getItem()) != null) {
            menu.getSlot(2).set(ItemStack.EMPTY);
        } else {
            Enchants.keepLevels(menu.getSlot(0).getItem(), menu.getSlot(2).getItem());
            Enchants.keepLevels(menu.getSlot(1).getItem(), menu.getSlot(2).getItem());
        }
    }
}
