package betterminecraft.mixin;

import betterminecraft.client.DroneView;
import betterminecraft.client.VehicleView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The camera of a drone shows its battery and position in place of hearts and items. */
@Mixin(Hud.class)
abstract class HudMixin {
    @Shadow
    public abstract Font getFont();

    @Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$drawDrone(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (DroneView.isFlying()) {
            DroneView.drawDisplay(graphics, getFont());
            ci.cancel();
        }
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At("TAIL"))
    private void betterMinecraftMod$drawVehicle(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        VehicleView.drawDisplay(graphics, getFont());
    }

    @Inject(method = {"extractCrosshair", "extractEffects"}, at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$hide(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (DroneView.isFlying()) {
            ci.cancel();
        }
    }
}
