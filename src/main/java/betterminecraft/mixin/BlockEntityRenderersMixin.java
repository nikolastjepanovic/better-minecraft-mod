package betterminecraft.mixin;

import betterminecraft.client.FlagRenderer;
import betterminecraft.client.WardrobeRenderer;
import betterminecraft.flag.Flag;
import betterminecraft.furniture.Furniture;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.WritableRegistry;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows what is in a wardrobe, and lets flags wave. */
@Mixin(BlockEntityRenderers.class)
abstract class BlockEntityRenderersMixin {
    @Shadow
    private static <T extends BlockEntity, S extends BlockEntityRenderState> void register(WritableRegistry<BlockEntityRendererProvider<?, ?>> registry,
            BlockEntityType<? extends T> type, BlockEntityRendererProvider<T, S> provider) {
        throw new AssertionError();
    }

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void betterMinecraftMod$register(WritableRegistry<BlockEntityRendererProvider<?, ?>> registry, CallbackInfo ci) {
        register(registry, Furniture.contents(), WardrobeRenderer::new);
        register(registry, Flag.type(), FlagRenderer::new);
    }
}
