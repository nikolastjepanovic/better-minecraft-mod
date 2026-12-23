package betterminecraft.mixin;

import betterminecraft.tools.SuperTool;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Two super tools cannot be combined in the crafting grid. */
@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
    @Inject(method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuse(CraftingInput grid, Level level, CallbackInfoReturnable<Boolean> ci) {
        int size = grid.size();
        for (int i = 0; i < size; i++) {
            if (SuperTool.of(grid.getItem(i)) != null) {
                ci.setReturnValue(false);
                return;
            }
        }
    }
}
