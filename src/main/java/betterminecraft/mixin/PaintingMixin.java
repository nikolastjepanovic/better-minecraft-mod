package betterminecraft.mixin;

import betterminecraft.furniture.Art;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever takes down one of our paintings gets the same painting back. */
@Mixin(Painting.class)
abstract class PaintingMixin {
    @Inject(method = "dropItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/decoration/painting/Painting;spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/entity/item/ItemEntity;"),
        cancellable = true)
    private void betterMinecraftMod$dropSame(ServerLevel level, Entity breaker, CallbackInfo ci) {
        Painting painting = (Painting) (Object) this;
        ItemStack stack = Art.of(painting.getVariant().value(), level.getServer());
        if (stack != null && !stack.isEmpty()) {
            stack.set(DataComponents.CUSTOM_NAME, painting.getCustomName());
            painting.spawnAtLocation(level, stack);
            ci.cancel();
        }
    }
}
