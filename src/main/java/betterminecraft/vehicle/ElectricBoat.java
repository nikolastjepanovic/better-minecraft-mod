package betterminecraft.vehicle;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Drives like every boat, but with a motor: twice as fast, and slowly once the battery is empty. */
public final class ElectricBoat extends AbstractBoat implements ElectricVehicle {
    private static final EntityDataAccessor<Integer> ENERGY = SynchedEntityData.defineId(ElectricBoat.class, EntityDataSerializers.INT);
    /** Added to what a boat moves with, which is 0.04. */
    private static final double MOTOR = 0.042;
    private static final double PADDLE = -0.02;
    private static final double SEAT = 0.5;
    private static final int SECOND = 20;

    private boolean forward;
    /** Of the propeller, in degrees. Only on the client. */
    public float angle;
    public float angleBefore;

    ElectricBoat(EntityType<? extends ElectricBoat> type, Level level) {
        super(type, level, () -> Vehicles.item(Kind.BOAT));
    }

    @Override
    public Kind kind() {
        return Kind.BOAT;
    }

    @Override
    public int energy() {
        return entityData.get(ENERGY);
    }

    @Override
    public void setEnergy(int energy) {
        entityData.set(ENERGY, energy);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ENERGY, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Energy", energy());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setEnergy(input.getIntOr("Energy", 0));
    }

    @Override
    public void setInput(boolean left, boolean right, boolean up, boolean down) {
        super.setInput(left, right, up, down);
        forward = up;
    }

    /** Both sides know the state of the paddles that this boat does not have. */
    public boolean isMotorOn() {
        return getPaddleState(PADDLE_LEFT) && getPaddleState(PADDLE_RIGHT) && energy() > 0 && getControllingPassenger() != null;
    }

    @Override
    public void tick() {
        if (level().isClientSide() && isLocalInstanceAuthoritative() && forward && isVehicle() && isInWater()) {
            double push = energy() > 0 ? MOTOR : PADDLE;
            double yaw = Math.toRadians(getYRot());
            addDeltaMovement(new Vec3(-Math.sin(yaw) * push, 0, Math.cos(yaw) * push));
        }
        super.tick();
        boolean on = isMotorOn();
        if (level().isClientSide()) {
            angleBefore = angle;
            angle += on ? 47 : 0;
            if (on && isInWater()) {
                Vec3 back = position().add(new Vec3(0, 0, -2).yRot((float) -Math.toRadians(getYRot())));
                for (int i = 0; i < 3; i++) {
                    level().addParticle(ParticleTypes.SPLASH, back.x + random.nextGaussian() * 0.25, getY() + 0.3, back.z + random.nextGaussian() * 0.25, 0, 0.1, 0);
                }
                level().addParticle(ParticleTypes.BUBBLE, back.x, getY() + 0.05, back.z, 0, 0.02, 0);
            }
        } else if (on && tickCount % SECOND == 0 && getControllingPassenger() instanceof ServerPlayer driver) {
            consume(driver, kind().use);
        }
    }

    @Override
    protected SoundEvent getPaddleSound() {
        return null;
    }

    @Override
    protected double rideHeight(EntityDimensions dimensions) {
        return SEAT;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0, SEAT, getPassengers().indexOf(passenger) > 0 ? -0.75 : 0.2).yRot((float) -Math.toRadians(getYRot()));
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
        InteractionResult result = super.interact(player, hand, at);
        if (player instanceof ServerPlayer driver && getControllingPassenger() == player) {
            refill(driver);
        }
        return result;
    }

    /** The item keeps the energy. */
    @Override
    public void destroy(ServerLevel level, Item item) {
        Helicopter.drop(this, level);
    }
}
