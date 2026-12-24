package betterminecraft.mixin;

import betterminecraft.inventory.ExtraSlots;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Windows with the bought slots of a player. */
@Mixin(AbstractContainerMenu.class)
abstract class AbstractContainerMenuMixin implements ExtraSlots.MenuAccess {
    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Shadow
    protected abstract Slot addSlot(Slot slot);

    @Shadow
    protected abstract DataSlot addDataSlot(DataSlot slot);

    @Override
    public void betterMinecraftMod$add(ExtraSlots extra, int windowWidth) {
        for (int i = 0; i < extra.getContainerSize(); i++) {
            addSlot(new ExtraSlots.Place(extra, i, windowWidth));
        }
        addDataSlot(extra.count());
    }

    /** Many windows shift-click into "all slots from here to the end", which would start with the last extra one. */
    @ModifyVariable(method = "moveItemStackTo", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private int betterMinecraftMod$end(int end) {
        int last = end;
        while (last > 0 && last <= slots.size() && slots.get(last - 1) instanceof ExtraSlots.Place) {
            last--;
        }
        return last;
    }

    /** What does not fit into the inventory goes to the extra slots. */
    @Inject(method = "moveItemStackTo", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$overflow(ItemStack stack, int start, int end, boolean backwards, CallbackInfoReturnable<Boolean> ci) {
        if (!stack.isEmpty() && start < end && slots.get(start).container instanceof Inventory
                && slots.get(start).getContainerSlot() < 36 && end - start >= 9 && ExtraSlots.fill((AbstractContainerMenu) (Object) this, stack)) {
            ci.setReturnValue(true);
        }
    }
}
