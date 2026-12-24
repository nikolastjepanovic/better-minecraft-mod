package betterminecraft.mixin;

import betterminecraft.vehicle.Vehicles;
import net.minecraft.world.entity.EntityTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the vehicles of this mod right after the game's own creatures and things. */
@Mixin(EntityTypes.class)
abstract class EntityTypesMixin {
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void betterMinecraftMod$register(CallbackInfo ci) {
        Vehicles.registerEntities();
    }
}
