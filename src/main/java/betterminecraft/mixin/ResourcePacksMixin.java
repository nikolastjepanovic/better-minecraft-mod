package betterminecraft.mixin;

import betterminecraft.ModResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.16 {
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?} else {
/*import net.minecraft.server.packs.Pack;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.SimpleReloadableResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

/**
 * Makes the game load the textures in this jar, which otherwise needs Fabric API. They go right after the game's own,
 * so that resource packs chosen by the player still win.
 */
//? if >=1.16 {
@Mixin(PackRepository.class)
abstract class ResourcePacksMixin {
    @Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$addTextures(CallbackInfoReturnable<List<PackResources>> ci) {
        // Data packs use the same class
        if ((Object) this == Minecraft.getInstance().getResourcePackRepository()) {
            List<PackResources> packs = new ArrayList<>(ci.getReturnValue());
            packs.add(Math.min(1, packs.size()), ModResources.open());
            ci.setReturnValue(packs);
        }
    }
}
//?} else {
/*@Mixin(SimpleReloadableResourceManager.class)
abstract class ResourcePacksMixin {
    @Shadow
    @Final
    private PackType type;

    @Shadow
    public abstract void add(Pack pack);

    @Unique
    private boolean betterMinecraftMod$added;

    @Inject(method = "clear", at = @At("HEAD"))
    private void betterMinecraftMod$startOver(CallbackInfo ci) {
        betterMinecraftMod$added = false;
    }

    @Inject(method = "add", at = @At("RETURN"))
    private void betterMinecraftMod$addTextures(Pack pack, CallbackInfo ci) {
        if (type == PackType.CLIENT_RESOURCES && !betterMinecraftMod$added) {
            betterMinecraftMod$added = true;
            add(ModResources.open());
        }
    }
}
*///?}
