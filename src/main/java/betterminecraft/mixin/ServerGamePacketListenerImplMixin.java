package betterminecraft.mixin;

import betterminecraft.power.Drone;
import betterminecraft.power.Repulsor;
import net.minecraft.network.protocol.Packet;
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

/** An empty hand can do something, too, in the power suit. A drone has no hands at all. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleUseItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetLastActionTime()V"), cancellable = true)
    private void betterMinecraftMod$fire(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (Drone.isFlying(player)) {
            Drone.stop(player);
            ci.cancel();
        } else if (packet.hand() == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()) {
            player.absSnapRotationTo(Mth.wrapDegrees(packet.yRot()), Mth.wrapDegrees(packet.xRot()));
            Repulsor.fire(player);
        }
    }

    @Inject(method = {"handlePlayerAction", "handleUseItemOn", "handleInteract", "handleAttack", "handlePickItemFromBlock", "handlePickItemFromEntity"},
        at = @At("HEAD"), cancellable = true)
    private void betterMinecraftMod$refuse(@org.spongepowered.asm.mixin.injection.Coerce Packet<?> packet, CallbackInfo ci) {
        if (Drone.isFlying(player)) {
            ci.cancel();
        }
    }
}
