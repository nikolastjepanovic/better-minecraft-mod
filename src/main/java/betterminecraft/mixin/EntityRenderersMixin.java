package betterminecraft.mixin;

import betterminecraft.client.VehicleRenderer;
import betterminecraft.vehicle.Vehicles;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the vehicles. */
@Mixin(EntityRenderers.class)
abstract class EntityRenderersMixin {
    @Shadow
    private static <T extends Entity> EntityRendererProvider<T> register(Registry<EntityRendererProvider<?>> registry, EntityType<? extends T> type,
            EntityRendererProvider<T> provider) {
        throw new AssertionError();
    }

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void betterMinecraftMod$register(WritableRegistry<EntityRendererProvider<?>> registry, CallbackInfo ci) {
        register(registry, Vehicles.helicopter(), VehicleRenderer::helicopter);
        register(registry, Vehicles.boat(), VehicleRenderer::boat);
    }
}
