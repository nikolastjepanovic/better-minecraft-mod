package betterminecraft.mixin;

import betterminecraft.power.PowerBlock;
import betterminecraft.tools.Digging;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets super tools break more than one block, and machines keep their energy. */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    //? if >=1.17 {
    @Shadow
    protected ServerPlayer player;
    //?} else {
    /*@Shadow
    public ServerPlayer player;
    *///?}

    @Unique
    private Digging betterMinecraftMod$digging;
    @Unique
    private boolean betterMinecraftMod$busy;

    @Shadow
    public abstract boolean destroyBlock(BlockPos pos);

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void betterMinecraftMod$plan(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (!betterMinecraftMod$busy) {
            betterMinecraftMod$digging = Digging.plan(player, pos.immutable());
        }
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void betterMinecraftMod$dig(BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValue()) {
            PowerBlock.brokenBy(player, pos);
        }
        Digging digging = betterMinecraftMod$digging;
        if (betterMinecraftMod$busy || digging == null) {
            return;
        }
        betterMinecraftMod$digging = null;
        if (ci.getReturnValue()) {
            betterMinecraftMod$busy = true;
            try {
                digging.run(player, this::destroyBlock);
            } finally {
                betterMinecraftMod$busy = false;
            }
        }
    }
}
