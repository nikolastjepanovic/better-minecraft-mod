package betterminecraft.vehicle;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Flies with a pilot and a passenger. As with a boat, the game of the pilot moves it. */
public final class Helicopter extends VehicleEntity implements ElectricVehicle {
    private static final EntityDataAccessor<Integer> ENERGY = SynchedEntityData.defineId(Helicopter.class, EntityDataSerializers.INT);
    private static final int SECOND = 20;
    private static final int SEATS = 2;
    private static final double SEAT_SIDE = 0.375;
    private static final double SEAT_HEIGHT = 0.78;
    private static final double SEAT_AHEAD = 0.42;

    // Blocks per tick
    private static final double SPEED = 1;
    private static final double FAST = 1.6;
    private static final double BACKWARD = 0.4;
    private static final double CLIMB = 0.45;
    /** Without a pilot or without energy, it sinks slowly enough to be safe. */
    private static final double SINK = 0.3;
    private static final float TURN = 4;
    /** The rotor must be this fast to carry it. */
    private static final float LIFT = 0.8F;
    /** Ticks on the ground before one can get out, because the key for that also flies down. */
    private static final int LANDED = 8;

    private Input input = Input.EMPTY;
    private float turn;
    private int landed;
    /** The rest is only used on the client. Speed of the rotor, from 0 to 1. */
    public float spin;
    /** Of the rotor, in degrees. */
    public float angle;
    public float angleBefore;
    public float pitch;
    public float pitchBefore;
    public float roll;
    public float rollBefore;

    Helicopter(EntityType<? extends Helicopter> type, Level level) {
        super(type, level);
    }

    @Override
    public Kind kind() {
        return Kind.HELICOPTER;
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
        output.putInt("Energy", energy());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        setEnergy(input.getIntOr("Energy", 0));
    }

    // --- flying

    /** The keys of the pilot, from their own game. */
    public void setInput(Input input) {
        this.input = input;
    }

    public boolean isEngineOn() {
        return energy() > 0 && getControllingPassenger() instanceof Player;
    }

    private boolean touchesGround() {
        return isInWater() || !level().noCollision(this, getBoundingBox().move(0, -0.2, 0));
    }

    /** Sneaking flies down, and only gets the players out once it stands. */
    public boolean canLeave() {
        return landed >= LANDED;
    }

    @Override
    public void tick() {
        if (getHurtTime() > 0) {
            setHurtTime(getHurtTime() - 1);
        }
        if (getDamage() > 0) {
            setDamage(getDamage() - 1);
        }
        super.tick();
        boolean ground = touchesGround();
        landed = ground ? landed + 1 : 0;
        if (level().isClientSide()) {
            spin = Math.clamp(spin + (isEngineOn() ? 0.03F : -0.015F), 0, 1);
        }
        if (isLocalInstanceAuthoritative()) {
            fly(level().isClientSide() && isEngineOn(), ground);
            move(MoverType.SELF, getDeltaMovement());
        } else {
            setDeltaMovement(Vec3.ZERO);
        }
        applyEffectsFromBlocks();
        if (level().isClientSide()) {
            animate(ground);
        } else if (isEngineOn() && tickCount % SECOND == 0 && getControllingPassenger() instanceof ServerPlayer pilot) {
            consume(pilot, ground ? kind().use / 6 : kind().use);
        }
    }

    private void fly(boolean controlled, boolean ground) {
        Vec3 speed = getDeltaMovement();
        if (!controlled || spin < LIFT) {
            turn *= 0.8F;
            double down = isInWater() ? 0.05 : -SINK;
            setDeltaMovement(speed.x * (ground ? 0.6 : 0.97), speed.y + (down - speed.y) * 0.15, speed.z * (ground ? 0.6 : 0.97));
            return;
        }
        float wanted = (input.right() ? TURN : 0) - (input.left() ? TURN : 0);
        turn += (wanted - turn) * 0.2F;
        setYRot(getYRot() + turn);
        // On the ground it only goes up
        double ahead = ground ? 0 : (input.forward() ? input.sprint() ? FAST : SPEED : 0) - (input.backward() ? BACKWARD : 0);
        double up = (input.jump() ? CLIMB : 0) - (input.shift() ? CLIMB : 0);
        double yaw = Math.toRadians(getYRot());
        double follow = ground ? 0.4 : 0.06;
        setDeltaMovement(speed.x + (-Math.sin(yaw) * ahead - speed.x) * follow, speed.y + (up - speed.y) * 0.12,
            speed.z + (Math.cos(yaw) * ahead - speed.z) * follow);
    }

    private void animate(boolean ground) {
        angleBefore = angle;
        angle += spin * 53;
        double yaw = Math.toRadians(getYRot());
        double dx = getX() - xo;
        double dz = getZ() - zo;
        double ahead = -dx * Math.sin(yaw) + dz * Math.cos(yaw);
        pitchBefore = pitch;
        pitch += ((ground ? 0 : (float) Math.clamp(ahead * 11, -8, 18)) - pitch) * 0.12F;
        rollBefore = roll;
        roll += ((ground ? 0 : (getYRot() - yRotO) * (float) Math.min(1, Math.abs(ahead)) * 4) - roll) * 0.12F;
        if (spin > LIFT && tickCount % 2 == 0) {
            wind();
        }
    }

    /** Dust and spray below the rotor. */
    private void wind() {
        BlockPos below = blockPosition();
        for (int i = 0; i < 6; i++, below = below.below()) {
            BlockState state = level().getBlockState(below);
            boolean water = !state.getFluidState().isEmpty();
            if (water || !state.getCollisionShape(level(), below).isEmpty()) {
                double angle = random.nextDouble() * 2 * Math.PI;
                double x = Math.cos(angle);
                double z = Math.sin(angle);
                level().addParticle(water ? ParticleTypes.SPLASH : ParticleTypes.POOF, getX() + x * 2.2, below.getY() + 1.05, getZ() + z * 2.2, x * 0.25, 0.01, z * 0.25);
                return;
            }
        }
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    /** Neither the helicopter nor the people in it are hurt by a landing. */
    @Override
    protected void checkFallDamage(boolean onGround, BlockState state, BlockPos pos) {
        resetFallDistance();
    }

    // --- people

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 at) {
        InteractionResult result = super.interact(player, hand, at);
        if (result != InteractionResult.PASS) {
            return result;
        }
        if (player.isSecondaryUseActive() || !level().isClientSide() && !player.startRiding(this)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer pilot) {
            refill(pilot);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < SEATS;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player pilot ? pilot : null;
    }

    /** The pilot sits on the right, as in a real one. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        double side = getPassengers().indexOf(passenger) > 0 ? SEAT_SIDE : -SEAT_SIDE;
        return new Vec3(side, SEAT_HEIGHT, SEAT_AHEAD).yRot((float) -Math.toRadians(getYRot()));
    }

    /** People turn with it, but can look around. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction function) {
        super.positionRider(passenger, function);
        if (isLocalInstanceAuthoritative() && level().isClientSide()) {
            passenger.setYRot(passenger.getYRot() + turn);
            passenger.setYHeadRot(passenger.getYHeadRot() + turn);
        }
        passenger.setYBodyRot(getYRot());
    }

    /** Beside the door. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        for (int side : new int[] {-1, 1}) {
            for (double up = 0; up <= 1; up += 0.5) {
                Vec3 spot = position().add(new Vec3(side * 1.8, up, SEAT_AHEAD).yRot((float) -Math.toRadians(getYRot())));
                AABB room = passenger.getDimensions(passenger.getPose()).makeBoundingBox(spot);
                if (level().noCollision(passenger, room)) {
                    return spot;
                }
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    // --- being a thing

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return true;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return AbstractBoat.canVehicleCollide(this, other);
    }

    @Override
    protected Item getDropItem() {
        return Vehicles.item(kind());
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }

    /** The item keeps the energy. */
    @Override
    public void destroy(ServerLevel level, Item item) {
        drop(this, level);
    }

    static <T extends VehicleEntity & ElectricVehicle> void drop(T vehicle, ServerLevel level) {
        vehicle.kill(level);
        if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
            ItemStack stack = Vehicles.create(vehicle.kind(), vehicle.energy());
            stack.set(DataComponents.CUSTOM_NAME, vehicle.getCustomName());
            vehicle.spawnAtLocation(level, stack);
        }
        vehicle.gameEvent(GameEvent.ENTITY_DIE);
    }
}
