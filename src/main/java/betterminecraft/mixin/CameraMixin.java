package betterminecraft.mixin;

import betterminecraft.vehicle.ElectricVehicle;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** In third person the whole vehicle is in the picture. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float betterMinecraftMod$showVehicle(float distance) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && client.player.getVehicle() instanceof ElectricVehicle vehicle) {
            return Math.max(distance, vehicle.kind() == ElectricVehicle.Kind.HELICOPTER ? 9 : 6);
        }
        return distance;
    }
}
