package betterminecraft.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets {@link betterminecraft.power.Shape} move and turn what it shows. */
@Mixin(Display.class)
public interface DisplayAccess {
    @Invoker("setTransformation")
    void betterMinecraftMod$transform(Transformation transformation);

    @Invoker("setTransformationInterpolationDuration")
    void betterMinecraftMod$duration(int ticks);

    @Invoker("setTransformationInterpolationDelay")
    void betterMinecraftMod$delay(int ticks);

    @Invoker("setPosRotInterpolationDuration")
    void betterMinecraftMod$moveDuration(int ticks);

    @Invoker("setBrightnessOverride")
    void betterMinecraftMod$brightness(Brightness brightness);

    @Invoker("setViewRange")
    void betterMinecraftMod$viewRange(float range);
}
