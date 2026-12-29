package betterminecraft.mixin;

import java.util.EnumSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Older versions saved chunks in which rain falls through machines and furniture: their heights are measured again. */
@Mixin(SerializableChunkData.class)
abstract class SerializableChunkDataMixin {
    @Inject(method = "read", at = @At("RETURN"))
    private void betterMinecraftMod$measure(CallbackInfoReturnable<ProtoChunk> ci) {
        if (ci.getReturnValue() instanceof ImposterProtoChunk full) {
            LevelChunk chunk = full.getWrapped();
            for (LevelChunkSection section : chunk.getSections()) {
                if (section.maybeHas(state -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("bmm"))) {
                    Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR));
                    return;
                }
            }
        }
    }
}
