package betterminecraft.mixin;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets {@link betterminecraft.power.Storage} see the two halves of a double chest. */
@Mixin(CompoundContainer.class)
public interface CompoundContainerAccess {
    @Accessor("container1")
    Container betterMinecraftMod$first();

    @Accessor("container2")
    Container betterMinecraftMod$second();
}
