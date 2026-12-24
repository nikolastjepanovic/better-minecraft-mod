package betterminecraft.client;

import betterminecraft.power.Drone;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** The hum of the rotors, higher the faster the drone flies. */
final class DroneSound extends AbstractTickableSoundInstance {
    private final LocalPlayer player;

    DroneSound(LocalPlayer player) {
        super(SoundEvents.BEE_LOOP, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.player = player;
        looping = true;
        delay = 0;
        relative = true;
        volume = 0.15F;
        pitch = 1.3F;
    }

    @Override
    public void tick() {
        if (player.isRemoved() || !Drone.isFlying(player)) {
            stop();
        } else {
            pitch = 1.3F + 0.6F * Math.min(1, (float) player.getDeltaMovement().length());
        }
    }
}
