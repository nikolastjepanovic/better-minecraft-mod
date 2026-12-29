package betterminecraft.power;

import betterminecraft.Compat;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Lets the play test ask one machine about one creature, without waiting for its next second. */
public final class MobCheats {
    private MobCheats() {
    }

    private static Device device(Machine machine, ServerLevel level, BlockPos pos) {
        Device device = new Device(machine, pos, UUID.randomUUID());
        device.level = level;
        device.active = true;
        return device;
    }

    /** Whether a turret here shoots exactly this one. It does so at once. */
    public static boolean turret(ServerLevel level, BlockPos pos, Mob mob) {
        Device turret = device(Machine.TURRET, level, pos);
        boolean seen = Field.target(level, turret) == mob;
        if (seen) {
            Field.shoot(level, turret);
        }
        return seen;
    }

    public static void fence(ServerLevel level, BlockPos pos) {
        Field.sting(level, device(Machine.FENCE, level, pos));
    }

    /** One tick of a shield. Returns "vanishes", "pushed" or "passes". */
    public static String shield(ServerLevel level, BlockPos pos, Mob mob) {
        Guard guard = new Guard();
        guard.watch(List.of(device(Machine.SHIELD, level, pos)));
        mob.setDeltaMovement(Vec3.ZERO);
        guard.tick(1);
        return mob.isRemoved() ? "vanishes" : mob.getDeltaMovement().length() > 0.3 ? "pushed" : "passes";
    }

    public static List<String> radar(ServerLevel level, BlockPos pos) {
        Device radar = device(Machine.RADAR, level, pos);
        new Guard().scan(radar);
        return radar.signals;
    }

    /** A shot of the repulsor right after the last one. */
    public static void repulsor(ServerPlayer player) throws ReflectiveOperationException {
        java.lang.reflect.Field ready = Repulsor.class.getDeclaredField("READY");
        ready.setAccessible(true);
        ((Map<?, ?>) ready.get(null)).clear();
        PowerItems.chargeRepulsor(player.getItemBySlot(SuitPiece.Kind.CHESTPLATE.slot), Repulsor.CAPACITY);
        Repulsor.fire(player);
    }

    /** What the raygun of this player would hit. */
    public static LivingEntity aim(ServerPlayer player) {
        return EnergyWeapon.aim(player, 40).target;
    }

    private static Object flight(ServerPlayer player) throws ReflectiveOperationException {
        java.lang.reflect.Field flights = Drone.class.getDeclaredField("FLIGHTS");
        flights.setAccessible(true);
        return ((Map<?, ?>) flights.get(null)).get(player.getUUID());
    }

    /** The body of a player who is a drone, or null. */
    public static LivingEntity body(ServerPlayer player) throws ReflectiveOperationException {
        Object flight = flight(player);
        if (flight == null) {
            return null;
        }
        java.lang.reflect.Field body = flight.getClass().getDeclaredField("body");
        body.setAccessible(true);
        return (LivingEntity) body.get(flight);
    }

    /** Lets the monsters around the body look at it. */
    public static void lure(ServerPlayer player) throws ReflectiveOperationException {
        Object flight = flight(player);
        Method lure = Drone.class.getDeclaredMethod("lure", flight.getClass());
        lure.setAccessible(true);
        lure.invoke(null, flight);
    }

    /** Whether a hit of this creature would end the flight. The flight goes on. */
    public static boolean hitsBody(ServerPlayer player, Mob mob) throws ReflectiveOperationException {
        Pilot body = (Pilot) body(player);
        body.hurtBy = null;
        try {
            mob.doHurtTarget((ServerLevel) Compat.level(player), body);
        } catch (IllegalArgumentException e) {
            return false; // no attack
        }
        boolean hit = body.hurtBy != null;
        body.hurtBy = null;
        return hit;
    }

    /** Whether the machines take it for a monster. */
    public static boolean isMonster(Mob mob) {
        return Field.isMonster(mob);
    }
}
