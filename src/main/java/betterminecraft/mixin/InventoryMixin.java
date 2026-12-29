package betterminecraft.mixin;

import betterminecraft.inventory.ExtraSlots;
import java.util.function.Predicate;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What does not fit into the inventory goes to the bought slots, which are also dropped and cleared with it. */
@Mixin(Inventory.class)
abstract class InventoryMixin {
    @Shadow
    @Final
    public Player player;

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$overflow(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> ci) {
        if (slot == -1 && !stack.isEmpty() && ExtraSlots.of(player).insert(stack)) {
            ci.setReturnValue(true);
        }
    }

    /** What windows give back would fall on the ground without a look at the bought slots. */
    @Inject(method = "placeItemBackInInventory(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)V", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;drop(Lnet/minecraft/world/item/ItemStack;ZLnet/minecraft/util/Prediction;)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private void betterMinecraftMod$placeBack(ItemStack stack, boolean update, Prediction prediction, CallbackInfo ci) {
        if (ExtraSlots.of(player).insert(stack) && stack.isEmpty()) {
            ci.cancel();
        }
    }

    @Inject(method = "dropAll", at = @At("TAIL"))
    private void betterMinecraftMod$dropAll(CallbackInfo ci) {
        ExtraSlots.of(player).dropAll();
    }

    /** /clear */
    @Inject(method = "clearOrCountMatchingItems", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$clear(Predicate<ItemStack> filter, boolean count, int limit, Container crafting, CallbackInfoReturnable<Integer> ci) {
        int found = ci.getReturnValue();
        if (count || limit < 0 || found < limit) {
            ci.setReturnValue(found + ContainerHelper.clearOrCountMatchingItems(ExtraSlots.of(player), filter, limit < 0 ? limit : limit - found, count));
        }
    }
}
