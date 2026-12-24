package betterminecraft.client;

import betterminecraft.vehicle.ElectricBoat;
import betterminecraft.vehicle.Helicopter;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;

/** The electric motor of a vehicle, and the beat of a rotor. */
final class VehicleSound extends AbstractTickableSoundInstance {
    private static final int BEAT = 3;

    final VehicleEntity vehicle;
    private int time;

    VehicleSound(VehicleEntity vehicle) {
        super(SoundEvents.BEE_LOOP, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.vehicle = vehicle;
        looping = true;
        delay = 0;
        volume = 0.01F;
        tick();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        x = vehicle.getX();
        y = vehicle.getY();
        z = vehicle.getZ();
        double speed = Math.sqrt(vehicle.distanceToSqr(vehicle.xo, vehicle.yo, vehicle.zo));
        if (vehicle instanceof Helicopter helicopter) {
            volume = 0.35F * helicopter.spin;
            pitch = 0.5F + 0.35F * helicopter.spin + 0.1F * (float) Math.min(1.5, speed);
            if (helicopter.spin > 0.3F && ++time % BEAT == 0) {
                vehicle.level().playLocalSound(x, y + 2, z, SoundEvents.PHANTOM_FLAP, SoundSource.NEUTRAL, 0.35F * helicopter.spin, 1.5F, false);
            }
            if (helicopter.spin <= 0 && !helicopter.isEngineOn()) {
                stop();
            }
        } else if (vehicle instanceof ElectricBoat boat) {
            volume += ((boat.isMotorOn() ? 0.25F : 0) - volume) * 0.2F;
            pitch = 0.6F + (float) Math.min(0.8, speed);
            if (!boat.isVehicle()) {
                stop();
            }
        }
        if (vehicle.isRemoved()) {
            stop();
        }
    }
}
