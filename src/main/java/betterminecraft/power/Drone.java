package betterminecraft.power;

import betterminecraft.Compat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Lets a player fly away as a drone, while a {@link Pilot} that looks like them stays behind with the controller.
 *
 * <p>The player really is the drone: small, in the air, and unable to touch anything. That way the game loads the world
 * around it, at any distance. Where the body stands is saved with the player, so nobody gets lost if the game is closed.
 */
public final class Drone extends RightClickItem {
    public static final int CAPACITY = 40_000;
    /** Energy per second. A full drone flies for more than an hour. */
    public static final int USE = 10;
    public static final long CENTS = 40_000_00;
    private static final int LOW = 60 * USE;

    /** Marks a player who is a drone, for their own game and for others. The size is something the game itself sends around. */
    private static final Identifier MARK = Compat.modId("drone");
    private static final double SCALE = 0.4;
    private static final String TAG = "bmm_drone;";
    private static final int SECOND = 20;
    /** Ticks after landing before the drone starts again, so that a long press does not do both. */
    private static final int PAUSE = 20;
    private static final int LURE_RANGE = 16;
    /** Ticks a piglin brute is angry at the body. */
    private static final long ANGER = 200;
    /** Blocks below the world before the drone turns around. */
    private static final int VOID = 16;

    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();

    /** Where the body stands. */
    static final class Home {
        final String dimension;
        final double x;
        final double y;
        final double z;
        final float yaw;
        final float pitch;

        Home(String dimension, double x, double y, double z, float yaw, float pitch) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        private static Home parse(String text) {
            String[] parts = text.split(";");
            return new Home(parts[0], Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), Double.parseDouble(parts[3]),
                Float.parseFloat(parts[4]), Float.parseFloat(parts[5]));
        }

        @Override
        public String toString() {
            return dimension + ";" + x + ";" + y + ";" + z + ";" + yaw + ";" + pitch;
        }
    }

    private static final class Flight {
        final ServerPlayer player;
        final Home home;
        final int start;
        Pilot body;

        Flight(ServerPlayer player, Home home, int start) {
            this.player = player;
            this.home = home;
            this.start = start;
        }
    }

    Drone(Properties properties) {
        super(properties);
    }

    /** On both sides. */
    public static boolean isFlying(Player player) {
        AttributeInstance scale = player == null ? null : player.getAttribute(Attributes.SCALE);
        return scale != null && scale.hasModifier(MARK);
    }

    private static MinecraftServer server(ServerPlayer player) {
        return ((ServerLevel) Compat.level(player)).getServer();
    }

    // --- start

    @Override
    void activate(ServerPlayer player, ItemStack stack) {
        if (FLIGHTS.containsKey(player.getUUID())) {
            return;
        }
        Compat.cooldown(player, stack, PAUSE);
        long energy = PowerItems.energy(stack);
        if (Compat.isSneaking(player) || energy < USE) {
            long moved = PortableBattery.take(player, CAPACITY - energy);
            PowerItems.charge(stack, energy + moved);
            if (moved > 0) {
                Compat.hint(player, Compat.text("Drone battery: " + percent(energy + moved) + "%", ChatFormatting.GREEN));
                Compat.playSound(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.6F);
            } else {
                Compat.hint(player, energy >= CAPACITY ? Compat.text("The drone is full", ChatFormatting.AQUA)
                    : Compat.text("Carry a charged portable battery, or charge the drone at a battery", ChatFormatting.RED));
            }
        } else if (player.isPassenger() || !player.onGround() || player.isSpectator()) {
            Compat.hint(player, Compat.text("Stand on the ground to start the drone", ChatFormatting.RED));
        } else {
            start(player);
        }
    }

    private static int percent(long energy) {
        return (int) (energy * 100 / CAPACITY);
    }

    private static void start(ServerPlayer player) {
        Vec3 eyes = player.getEyePosition(1);
        Home home = new Home(Compat.dimension(Compat.level(player)), eyes.x, Compat.feet(player), eyes.z, player.getYRot(), player.getXRot());
        Flight flight = new Flight(player, home, server(player).getTickCount());
        FLIGHTS.put(player.getUUID(), flight);
        player.addTag(TAG + home);
        show(flight);
        mark(player, true);
        hover(player);
        ServerLevel level = (ServerLevel) Compat.level(player);
        Vec3 at = startingPoint(level, player, eyes);
        player.teleportTo(level, at.x, at.y, at.z, java.util.Collections.emptySet(), player.getYRot(), 0, true);
        Compat.playSound(player, SoundEvents.BEACON_ACTIVATE, 2);
    }

    /** In front of the face, if there is room. */
    private static Vec3 startingPoint(ServerLevel level, ServerPlayer player, Vec3 eyes) {
        double angle = Math.toRadians(player.getYRot());
        Vec3 ahead = new Vec3(-Math.sin(angle), 0, Math.cos(angle));
        for (double distance = 1.5; distance > 0; distance -= 0.5) {
            Vec3 at = eyes.add(ahead.scale(distance)).add(0, -0.3, 0);
            boolean free = true;
            for (double step = 0; step <= distance && free; step += 0.25) {
                Vec3 between = eyes.add(ahead.scale(step)).add(0, -0.3, 0);
                AABB room = new AABB(between.x - 0.15, between.y, between.z - 0.15, between.x + 0.15, between.y + 0.75, between.z + 0.15);
                free = level.noCollision(room) && level.getWorldBorder().isWithinBounds(room);
            }
            if (free) {
                return at;
            }
        }
        return new Vec3(eyes.x, eyes.y - 0.8, eyes.z);
    }

    private static void show(Flight flight) {
        ServerLevel level = level(server(flight.player), flight.home.dimension);
        if (level != null && level.isLoaded(BlockPos.containing(flight.home.x, flight.home.y, flight.home.z))) {
            flight.body = new Pilot(flight.player, level, flight.home);
            level.addFreshEntity(flight.body);
        }
    }

    private static ServerLevel level(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            if (Compat.dimension(level).equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    private static void mark(ServerPlayer player, boolean flying) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        scale.removeModifier(MARK);
        if (flying) {
            scale.addTransientModifier(new AttributeModifier(MARK, SCALE - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Nothing hurts a drone, and no monster looks at it. */
    private static void hover(ServerPlayer player) {
        Abilities abilities = Compat.abilities(player);
        if (!abilities.flying || !abilities.mayfly || !abilities.invulnerable) {
            abilities.flying = true;
            abilities.mayfly = true;
            abilities.invulnerable = true;
            player.onUpdateAbilities();
        }
    }

    // --- while it flies

    public static void tick(MinecraftServer server) {
        for (Iterator<Flight> i = FLIGHTS.values().iterator(); i.hasNext();) {
            Flight flight = i.next();
            // Left the world, died, or this world is another one by now
            if (server.getPlayerList().getPlayer(flight.player.getUUID()) != flight.player || !flight.player.isAlive()) {
                if (flight.body != null) {
                    flight.body.discard();
                }
                i.remove();
            }
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Flight flight = FLIGHTS.get(player.getUUID());
            if (flight != null) {
                fly(flight, server.getTickCount() - flight.start);
            } else if (player.isAlive()) {
                for (String tag : new ArrayList<>(player.entityTags())) {
                    if (tag.startsWith(TAG)) {
                        bringBack(player, Home.parse(tag.substring(TAG.length())));
                    }
                }
            }
        }
    }

    private static void fly(Flight flight, int time) {
        ServerPlayer player = flight.player;
        Pilot body = flight.body;
        ItemStack stack = find(player);
        if (body != null && body.hurtBy != null) {
            land(player, "Something attacks you!");
            player.hurtServer((ServerLevel) Compat.level(player), body.hurtBy, body.damage);
            return;
        }
        if (stack.isEmpty()) {
            land(player, "The drone is gone");
            return;
        }
        if (Compat.feet(player) < Compat.level(player).getMinY() - VOID) {
            land(player, "The drone turned around");
            return;
        }
        hover(player);
        player.fallDistance = 0;
        player.setPortalCooldown();
        if (body == null || body.isRemoved()) {
            show(flight);
        }
        if (time % SECOND == 0) {
            long energy = PowerItems.energy(stack);
            long left = Math.max(0, energy - USE);
            PowerItems.chargeDrone(stack, left, flight.home);
            if (left == 0) {
                land(player, "The drone is out of energy and came back");
            } else if (energy > LOW && left <= LOW) {
                Compat.hint(player, Compat.text("Drone battery is low, one minute left", ChatFormatting.RED));
                Compat.playSound(player, SoundEvents.BEACON_DEACTIVATE, 2);
            }
            lure(flight);
        }
    }

    /** The drone that is in the air stays in the inventory. */
    private static ItemStack find(ServerPlayer player) {
        Inventory inventory = Compat.inventory(player);
        ItemStack found = ItemStack.EMPTY;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getItem() instanceof Drone && (found.isEmpty() || PowerItems.home(stack) != null)) {
                found = stack;
            }
        }
        return found;
    }

    /** Monsters go for the body, as they would for the player. */
    private static void lure(Flight flight) {
        Pilot body = flight.body;
        if (body == null || body.isRemoved() || flight.player.isCreative()) {
            return;
        }
        List<Mob> mobs = body.level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(LURE_RANGE));
        for (Mob mob : mobs) {
            if (mob.getTarget() == null && Field.isMonster(mob) && mob.hasLineOfSight(body)) {
                mob.setTarget(body);
                // Hoglins, zoglins and piglin brutes look here instead. A warden has to hear somebody first, and a breeze only attacks players
                if (!(mob instanceof Warden)) {
                    mob.getBrain().setMemoryWithExpiry(MemoryModuleType.ANGRY_AT, body.getUUID(), ANGER);
                    mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, body);
                }
            }
        }
    }

    // --- end

    /** The player clicked. */
    public static void stop(ServerPlayer player) {
        Flight flight = FLIGHTS.get(player.getUUID());
        if (flight != null && server(player).getTickCount() - flight.start > PAUSE / 2) {
            land(player, null);
        }
    }

    private static void land(ServerPlayer player, String reason) {
        Flight flight = FLIGHTS.remove(player.getUUID());
        Home home = flight.home;
        if (flight.body != null) {
            if (!flight.body.isRemoved()) {
                home = flight.body.place(home); // water or a piston may have moved it
            }
            flight.body.discard();
        }
        bringBack(player, home);
        if (reason != null) {
            Compat.hint(player, Compat.text(reason, ChatFormatting.RED));
        }
    }

    /** Makes a drone the player again who started it. */
    private static void bringBack(ServerPlayer player, Home home) {
        for (String tag : new ArrayList<>(player.entityTags())) {
            if (tag.startsWith(TAG)) {
                player.removeTag(tag);
            }
        }
        ServerLevel level = level(server(player), home.dimension);
        if (level != null) {
            player.teleportTo(level, home.x, home.y, home.z, java.util.Collections.emptySet(), home.yaw, home.pitch, true);
        }
        mark(player, false);
        Abilities abilities = Compat.abilities(player);
        abilities.flying = false;
        player.gameMode.getGameModeForPlayer().updatePlayerAbilities(abilities);
        // First that it is no drone anymore. A client that still takes itself for one would fly on
        player.connection.send(new ClientboundUpdateAttributesPacket(player.getId(), java.util.List.of(player.getAttribute(Attributes.SCALE))));
        player.onUpdateAbilities();
        player.fallDistance = 0;
        ItemStack stack = find(player);
        if (!stack.isEmpty()) {
            PowerItems.charge(stack, PowerItems.energy(stack));
            Compat.cooldown(player, stack, PAUSE);
        }
        Compat.playSound(player, SoundEvents.BEACON_DEACTIVATE, 2);
    }
}
