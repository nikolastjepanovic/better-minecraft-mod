package betterminecraft.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** See {@link DisplayAccess}. */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayAccess {
    @Invoker("setText")
    void betterMinecraftMod$show(Component text);

    @Invoker("setBackgroundColor")
    void betterMinecraftMod$background(int color);
}
