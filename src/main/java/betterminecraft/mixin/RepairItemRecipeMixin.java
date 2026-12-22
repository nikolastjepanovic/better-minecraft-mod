package betterminecraft.mixin;

import betterminecraft.tools.SuperTool;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=1.21 {
import net.minecraft.world.item.crafting.CraftingInput;
//?} else {
/*import net.minecraft.world.inventory.CraftingContainer;
*///?}

/** Two super tools cannot be combined in the crafting grid. 1.14 to 1.14.2 have no such recipe, hence "pseudo". */
@Pseudo
@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
    //? if >=1.21 {
    @Inject(method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuse(CraftingInput grid, Level level, CallbackInfoReturnable<Boolean> ci) {
        int size = grid.size();
    //?} else {
    /*@Inject(method = "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuse(CraftingContainer grid, Level level, CallbackInfoReturnable<Boolean> ci) {
        int size = grid.getContainerSize();
    *///?}
        for (int i = 0; i < size; i++) {
            if (SuperTool.of(grid.getItem(i)) != null) {
                ci.setReturnValue(false);
                return;
            }
        }
    }
}
