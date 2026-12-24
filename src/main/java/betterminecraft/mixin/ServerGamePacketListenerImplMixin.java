package betterminecraft.mixin;

import betterminecraft.power.Repulsor;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An empty hand can do something, too, in the power suit. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"))
    private void betterMinecraftMod$fire(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (packet.hand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()) {
            player.absSnapRotationTo(Mth.wrapDegrees(packet.yRot()), Mth.wrapDegrees(packet.xRot()));
            Repulsor.fire(player);
        }
    }
}
