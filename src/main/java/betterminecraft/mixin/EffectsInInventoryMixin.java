package betterminecraft.mixin;

import betterminecraft.client.ExtraSlotsView;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;

/** Potion effects are listed to the right of the bought slots. */
@Mixin(EffectsInInventory.class)
abstract class EffectsInInventoryMixin {
    @Shadow
    @Final
    private AbstractContainerScreen<?> screen;

    /** The distance to the window. */
    @ModifyConstant(method = {"canSeeEffects", "extractRenderState"}, constant = @Constant(intValue = 2, ordinal = 0))
    private int betterMinecraftMod$distance(int distance) {
        return distance + ExtraSlotsView.width(screen.getMenu());
    }
}
