package betterminecraft.mixin;

import betterminecraft.client.ExtraSlotsView;
import betterminecraft.inventory.ExtraSlots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shows the bought slots beside the window. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin {
    @Shadow
    @Final
    protected int imageWidth;
    @Shadow
    @Final
    protected AbstractContainerMenu menu;
    @Shadow
    protected int leftPos;
    @Shadow
    protected int topPos;

    @Inject(method = "<init>(Lnet/minecraft/world/inventory/AbstractContainerMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;II)V",
        at = @At("TAIL"))
    private void betterMinecraftMod$add(AbstractContainerMenu menu, Inventory inventory, Component title, int width, int height, CallbackInfo ci) {
        ExtraSlots.addTo(menu, inventory.player, width);
    }

    @Inject(method = "extractContents", at = @At("HEAD"))
    private void betterMinecraftMod$draw(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ExtraSlotsView.draw(graphics, menu, leftPos + imageWidth, topPos);
    }

    @Inject(method = "hasClickedOutside", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$inside(double x, double y, CallbackInfoReturnable<Boolean> ci) {
        if (ExtraSlotsView.contains(menu, x - leftPos - imageWidth, y - topPos)) {
            ci.setReturnValue(false);
        }
    }
}
