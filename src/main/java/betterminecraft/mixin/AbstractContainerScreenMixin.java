package betterminecraft.mixin;

import betterminecraft.client.ExtraSlotsView;
import betterminecraft.client.BlueprintPicture;
import betterminecraft.client.MachineReadout;
import betterminecraft.client.StockChart;
import betterminecraft.inventory.ExtraSlots;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shows the bought slots beside the window. */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin extends Screen {
    @Shadow
    @Final
    protected int imageWidth;
    @Shadow
    @Final
    protected AbstractContainerMenu menu;
    @Shadow
    protected int leftPos;
    @Shadow
    protected int topPos;
    @Shadow
    @Final
    private List<SlotGroup> slotGroups;
    @Unique
    private final List<SlotWidget> betterMinecraftMod$extra = new ArrayList<>();

    private AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Shadow
    private Component getSlotGroupName(Slot.Section section) {
        throw new AssertionError();
    }

    @Shadow
    protected abstract int getTabOrderGroup(Slot.Section section);

    @Inject(method = "<init>(Lnet/minecraft/world/inventory/AbstractContainerMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;II)V",
        at = @At("TAIL"))
    private void betterMinecraftMod$add(AbstractContainerMenu menu, Inventory inventory, Component title, int width, int height, CallbackInfo ci) {
        ExtraSlots.addTo(menu, inventory.player, width);
    }

    /**
     * A group of slots catches every click in the rectangle around all of them. Together with the inventory, the bought
     * slots would cover half of the window, with the button of the recipe book. So they get a group of their own.
     */
    @ModifyVariable(method = "setSlotWidgets", at = @At("HEAD"), argsOnly = true)
    private List<SlotWidget> betterMinecraftMod$separate(List<SlotWidget> widgets) {
        betterMinecraftMod$extra.clear();
        List<SlotWidget> others = new ArrayList<>();
        for (SlotWidget widget : widgets) {
            (widget.slot() instanceof ExtraSlots.Place ? betterMinecraftMod$extra : others).add(widget);
        }
        return others;
    }

    @Inject(method = "setSlotWidgets", at = @At("TAIL"))
    private void betterMinecraftMod$group(List<SlotWidget> widgets, CallbackInfo ci) {
        if (!betterMinecraftMod$extra.isEmpty()) {
            SlotGroup group = addWidget(new SlotGroup(getSlotGroupName(Slot.Section.INVENTORY), new ArrayList<>(betterMinecraftMod$extra)));
            group.setTabOrderGroup(getTabOrderGroup(Slot.Section.INVENTORY));
            slotGroups.add(group);
        }
    }

    @Inject(method = "extractContents", at = @At("HEAD"))
    private void betterMinecraftMod$draw(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ExtraSlotsView.draw(graphics, menu, leftPos + imageWidth, topPos);
        StockChart.draw(graphics, menu, leftPos, topPos);
        BlueprintPicture.draw(graphics, menu, leftPos, topPos);
        MachineReadout.draw(graphics, menu, leftPos, topPos);
    }

    @Inject(method = "hasClickedOutside", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$inside(double x, double y, CallbackInfoReturnable<Boolean> ci) {
        if (ExtraSlotsView.contains(menu, x - leftPos - imageWidth, y - topPos)) {
            ci.setReturnValue(false);
        }
    }
}
