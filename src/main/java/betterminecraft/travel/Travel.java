package betterminecraft.travel;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.Teleporter;
import betterminecraft.shop.Goods;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/** Takes players to their homes and back to where they died, after they have stood still for a moment. */
public final class Travel {
    /** Ticks to stand still. Long enough that it is no way out of a fight. */
    private static final int WAIT = 60;
    /** How far from the place somebody may land if it is blocked by now. */
    private static final int SEARCH = 12;

    /** Somebody who is about to leave. */
    private static final class Trip {
        /** Null for the way back to the last death. */
        String home;
        Vec3 from;
        float health;
        int left = WAIT;
    }

    private final Map<UUID, Trip> trips = new HashMap<>();

    // --- commands

    /** Null if the player leaves in a moment, otherwise what is wrong. */
    public String home(ServerPlayer player, Economy economy, Homes homes, String name) {
        UUID id = player.getUUID();
        if (!homes.of(id).containsKey(name)) {
            return homes.of(id).isEmpty() ? "You have no home yet. Stand in it and type /sethome" : "You have no home called " + name + ". Your homes: "
                + String.join(", ", homes.of(id).keySet());
        }
        return start(player, economy, name, homes.trip(id, name, place(player)));
    }

    public String back(ServerPlayer player, Economy economy, Homes homes) {
        if (homes.death(player.getUUID()) == null) {
            return "You have not died, or you were back already";
        }
        return start(player, economy, null, homes.back(player.getUUID(), economy.balance(player.getUUID())));
    }

    private String start(ServerPlayer player, Economy economy, String home, long cents) {
        String problem = Teleporter.problem(player);
        if (problem != null) {
            return problem;
        }
        if (economy.balance(player.getUUID()) < cents) {
            return "You need " + Money.format(cents) + " for this";
        }
        Trip trip = new Trip();
        trip.home = home;
        trip.from = player.position();
        trip.health = player.getHealth();
        trips.put(player.getUUID(), trip);
        Compat.hint(player, Compat.text("Stand still for 3 seconds. This costs " + Money.format(cents), ChatFormatting.YELLOW));
        return null;
    }

    public static Homes.Place place(ServerPlayer player) {
        return new Homes.Place(Compat.dimension(Compat.level(player)), player.getX(), player.getY(), player.getZ());
    }

    // --- every tick

    public void tick(MinecraftServer server, Economy economy, Homes homes) {
        for (Iterator<Map.Entry<UUID, Trip>> i = trips.entrySet().iterator(); i.hasNext();) {
            Map.Entry<UUID, Trip> entry = i.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Trip trip = entry.getValue();
            if (player == null || !player.isAlive()) {
                i.remove();
            } else if (player.position().distanceToSqr(trip.from) > 0.3 || player.getHealth() < trip.health) {
                i.remove();
                refuse(player, "You moved or were hurt. Try again");
            } else if (--trip.left <= 0) {
                i.remove();
                String problem = Teleporter.problem(player); // three seconds are enough to take a parcel
                if (problem == null) {
                    problem = trip.home == null ? arriveBack(player, economy, homes) : arriveHome(player, economy, homes, trip.home);
                }
                if (problem != null) {
                    refuse(player, problem);
                }
            }
        }
    }

    private static void refuse(ServerPlayer player, String problem) {
        Compat.hint(player, Compat.text("", ChatFormatting.RED));
        Compat.tell(player, Compat.text(problem, ChatFormatting.RED));
    }

    private static String arriveHome(ServerPlayer player, Economy economy, Homes homes, String name) {
        Homes.Place home = homes.of(player.getUUID()).get(name);
        if (home == null) {
            return "That home is gone";
        }
        long cents = homes.trip(player.getUUID(), name, place(player));
        String problem = go(player, economy, home, cents, "Trip to " + name, "red_bed");
        if (problem == null) {
            Compat.hint(player, Compat.text("Welcome to " + name, ChatFormatting.GREEN));
        }
        return problem;
    }

    private static String arriveBack(ServerPlayer player, Economy economy, Homes homes) {
        Homes.Place death = homes.death(player.getUUID());
        if (death == null) {
            return "You have not died, or you were back already";
        }
        String problem = go(player, economy, death, homes.back(player.getUUID(), economy.balance(player.getUUID())), "Back to where you died", "recovery_compass");
        if (problem == null) {
            homes.forgetDeath(player.getUUID());
            Compat.protect(player);
            Compat.hint(player, Compat.text("Nothing can hurt you for 10 seconds", ChatFormatting.GREEN));
        }
        return problem;
    }

    private static String go(ServerPlayer player, Economy economy, Homes.Place place, long cents, String reason, String icon) {
        MinecraftServer server = ((ServerLevel) Compat.level(player)).getServer();
        for (ServerLevel level : server.getAllLevels()) {
            if (Compat.dimension(level).equals(place.dimension)) {
                Vec3 target = landing(level, new Vec3(place.x, place.y, place.z));
                if (target == null) {
                    return "There is no safe place to stand there anymore";
                }
                if (cents > 0 && !economy.pay(player.getUUID(), cents, reason, icon)) {
                    return "You need " + Money.format(cents) + " for this";
                }
                Teleporter.move(player, place.dimension, target.x, target.y, target.z);
                return null;
            }
        }
        return "That dimension does not exist anymore";
    }

    /** The place itself if one can stand there, otherwise the closest one, or null. */
    private static Vec3 landing(ServerLevel level, Vec3 wanted) {
        BlockPos center = BlockPos.containing(wanted);
        if (Teleporter.isSafe(level, center)) {
            return wanted;
        }
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-SEARCH, -SEARCH, -SEARCH), center.offset(SEARCH, SEARCH, SEARCH))) {
            if ((best == null || pos.distSqr(center) < best.distSqr(center)) && Teleporter.isSafe(level, pos)) {
                best = pos.immutable();
            }
        }
        // Slabs, carpets and beds are lower than a whole block, so the exact height counts if it is only that
        return best == null ? null : new Vec3(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
    }

    // --- deaths

    public static void died(ServerPlayer player) {
        if (homes(player) != null) {
            homes(player).died(player.getUUID(), place(player));
        }
    }

    /** What falls out of the inventory of somebody who dies stays there until it is picked up, even in lava. */
    public static void dropped(LivingEntity victim, ItemEntity item) {
        if (item != null && victim instanceof ServerPlayer player && player.isDeadOrDying()) {
            item.setUnlimitedLifetime();
            item.setPermanentlyInvulnerable(true);
            if (homes(player) != null) {
                homes(player).lost(player.getUUID(), Goods.worth(item.getItem()));
            }
        }
    }

    private static Homes homes(ServerPlayer player) {
        return BetterMinecraftMod.homes(((ServerLevel) Compat.level(player)).getServer());
    }
}
