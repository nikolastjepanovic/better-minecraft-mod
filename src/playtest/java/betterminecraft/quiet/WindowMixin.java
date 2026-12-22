package betterminecraft.quiet;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
//? if >=26.4 {
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?}

/** Keeps the window of the test hidden, so that it can run while somebody uses the computer. */
@Mixin(Window.class)
abstract class WindowMixin {
    //? if >=26.3 {
    private static final long SDL_WINDOW_HIDDEN = 8;

    @ModifyArg(method = "createWindow", index = 3,
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long hide(long flags) {
        return flags | SDL_WINDOW_HIDDEN;
    }
    //?} else {
    /*@ModifyArg(method = {"<init>", "createGlfwWindow"}, index = 2,
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private static CharSequence hide(CharSequence title) {
        org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_VISIBLE, 0);
        return title;
    }
    *///?}

    //? if >=26.4 {
    @Inject(method = "show", at = @At("HEAD"), cancellable = true)
    private void stayHidden(CallbackInfo ci) {
        ci.cancel();
    }
    //?}
}
