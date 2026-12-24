package betterminecraft.mixin;

import betterminecraft.inventory.ExtraSlots;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The bought slots in the player's own inventory. */
@Mixin(InventoryMenu.class)
abstract class InventoryMenuMixin {
    private static final int WIDTH = 176;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void betterMinecraftMod$add(Inventory inventory, boolean active, Player player, CallbackInfo ci) {
        ExtraSlots.addTo((InventoryMenu) (Object) this, player, WIDTH);
    }
}
