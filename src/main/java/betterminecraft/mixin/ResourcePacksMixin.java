package betterminecraft.mixin;

import betterminecraft.ModResources;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the game load the textures in this jar, which otherwise needs Fabric API. They go right after the game's own,
 * so that resource packs chosen by the player still win.
 */
@Mixin(PackRepository.class)
abstract class ResourcePacksMixin {
    @Inject(method = "openAllSelected", at = @At("RETURN"), cancellable = true)
    private void betterMinecraftMod$addTextures(CallbackInfoReturnable<List<PackResources>> ci) {
        List<PackResources> packs = new ArrayList<>(ci.getReturnValue());
        packs.add(Math.min(1, packs.size()), ModResources.openFurniture());
        // Data packs use the same class
        if ((Object) this == Minecraft.getInstance().getResourcePackRepository()) {
            packs.add(Math.min(1, packs.size()), ModResources.open());
        }
        ci.setReturnValue(packs);
    }
}
