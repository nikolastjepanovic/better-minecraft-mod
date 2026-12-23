package betterminecraft.quiet;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the window of the test hidden, so that it can run while somebody uses the computer. */
@Mixin(Window.class)
abstract class WindowMixin {
    private static final long SDL_WINDOW_HIDDEN = 8;

    @ModifyArg(method = "createWindow", index = 3,
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long hide(long flags) {
        return flags | SDL_WINDOW_HIDDEN;
    }

    @Inject(method = "show", at = @At("HEAD"), cancellable = true)
    private void stayHidden(CallbackInfo ci) {
        ci.cancel();
    }
}
