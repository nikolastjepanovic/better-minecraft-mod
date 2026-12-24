package betterminecraft.power;

import betterminecraft.Compat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The weapon in the palm of the power suit. It has a charge of its own, for a few shots, that a portable battery refills. */
public final class Repulsor {
    public static final int SHOTS = 20;
    /** Energy of one shot. */
    public static final int USE = 300;
    static final int CAPACITY = SHOTS * USE;
    public static final int RANGE = 40;
    public static final int DAMAGE = 10;
    private static final double PUSH = 0.5;
    /** Ticks between two shots. The client waits a little longer, so that none of its shots gets lost. */
    private static final int PAUSE = 10;
    /** Ticks it takes to load a battery. */
    private static final int LOADING = 40;
    private static final int LOW = 3;

    /** When a player may shoot again, and when a battery is loaded, in ticks of the server. */
    private static final Map<UUID, Integer> READY = new HashMap<>();
    private static final Map<UUID, Integer> LOADED = new HashMap<>();

    private Repulsor() {
    }

    private static int now(ServerPlayer player) {
        return ((ServerLevel) Compat.level(player)).getServer().getTickCount();
    }

    /** Ticks left. What is too far away was set in a world that has been closed since. */
    private static int left(Map<UUID, Integer> times, ServerPlayer player) {
        int left = times.getOrDefault(player.getUUID(), 0) - now(player);
        return left > LOADING ? 0 : Math.max(0, left);
    }

    private static ItemStack chestplate(ServerPlayer player) {
        return player.getItemBySlot(SuitPiece.Kind.CHESTPLATE.slot);
    }

    /** The player clicked with an empty hand. */
    public static void fire(ServerPlayer player) {
        if (player.isSpectator() || !Suit.isComplete(player) || left(READY, player) > 0) {
            return;
        }
        READY.put(player.getUUID(), now(player) + PAUSE);
        ItemStack chestplate = chestplate(player);
        long charge = PowerItems.repulsor(chestplate);
        if (charge < USE) {
            load(player);
            return;
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        Vec3 look = player.getViewVector(1);
        EnergyWeapon.Shot shot = EnergyWeapon.aim(player, RANGE);
        if (shot.target != null) {
            Compat.shock(level, shot.target, player, DAMAGE);
            Compat.push(shot.target, look, PUSH);
        }
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(Compat.isRightHanded(player) ? 0.35 : -0.35);
        Compat.beam(level, shot.from.add(side).add(0, -0.25, 0).add(look.scale(0.7)), shot.to);
        Compat.playSound(player, SoundEvents.WARDEN_SONIC_BOOM, 2);
        Compat.playSound(player, SoundEvents.FIREWORK_ROCKET_BLAST, 1.4F);
        PowerItems.chargeRepulsor(chestplate, charge - USE);
        long shots = (charge - USE) / USE;
        Compat.hint(player, Compat.text("Repulsor " + shots + " / " + SHOTS, shots <= LOW ? ChatFormatting.RED : ChatFormatting.AQUA));
    }

    /** Starts to load the portable batteries in the inventory. */
    static void load(ServerPlayer player) {
        if (LOADED.containsKey(player.getUUID()) && left(LOADED, player) > 0) {
            return;
        }
        long charge = PowerItems.repulsor(chestplate(player));
        if (charge >= CAPACITY) {
            Compat.hint(player, Compat.text("Repulsor is full", ChatFormatting.AQUA));
        } else if (charge + batteries(player, 0) < USE) {
            Compat.hint(player, Compat.text("Repulsor is empty. Carry a charged portable battery, or charge the suit at a battery", ChatFormatting.RED));
            Compat.playSound(player, SoundEvents.DISPENSER_FAIL, 1.5F);
            READY.put(player.getUUID(), now(player) + 2 * PAUSE);
        } else {
            LOADED.put(player.getUUID(), now(player) + LOADING);
            Compat.hint(player, Compat.text("Loading the battery...", ChatFormatting.YELLOW));
            Compat.playSound(player, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.6F);
        }
    }

    /** Every tick, for a player who wears the whole suit. */
    static void tick(ServerPlayer player) {
        if (!LOADED.containsKey(player.getUUID()) || left(LOADED, player) > 0) {
            return;
        }
        LOADED.remove(player.getUUID());
        long charge = PowerItems.repulsor(chestplate(player));
        long moved = batteries(player, CAPACITY - charge);
        if (moved > 0) {
            PowerItems.chargeRepulsor(chestplate(player), charge + moved);
            Compat.hint(player, Compat.text("Repulsor " + (charge + moved) / USE + " / " + SHOTS, ChatFormatting.GREEN));
            Compat.playSound(player, SoundEvents.BEACON_POWER_SELECT, 2);
        }
    }

    /** Takes up to this much energy out of the portable batteries, or counts all of it if nothing is wanted. */
    private static long batteries(ServerPlayer player, long wanted) {
        Inventory inventory = Compat.inventory(player);
        long found = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (PowerItems.isPortable(stack)) {
                long inside = PowerItems.energy(stack);
                long taken = wanted == 0 ? inside : Math.min(inside, wanted - found);
                if (wanted > 0 && taken > 0) {
                    PowerItems.charge(stack, inside - taken);
                }
                found += taken;
            }
        }
        return found;
    }
}
