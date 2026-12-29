package betterminecraft.mixin;

import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** See {@link DisplayAccess}. */
@Mixin(Display.BlockDisplay.class)
public interface BlockDisplayAccess {
    @Invoker("setBlockState")
    void betterMinecraftMod$show(net.minecraft.world.level.block.state.BlockState state);
}
