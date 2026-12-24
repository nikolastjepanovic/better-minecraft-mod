package betterminecraft.power;

import betterminecraft.Compat;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What the power suit does for a player who wears all four parts: flying, running, jumping, and no fall damage. Its weapon is the {@link Repulsor}. */
public final class Suit {
    /** All four parts together let through this many times less damage than a full set of netherite, with or without energy. */
    public static final float STRENGTH = 3.5F;
    private static final int SECOND = 20;
    private static final int FLYING_USE = 40;
    private static final int STANDING_USE = 1;
    private static final int LOW = 5_000;

    /** Players who can fly because of their suit, and not because of their game mode. */
    private final Set<UUID> powered = new HashSet<>();

    public void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (Drone.isFlying(player)) {
                continue; // the suit stays with the body
            }
            boolean complete = isComplete(player);
            if (complete) {
                Repulsor.tick(player);
            }
            if (player.isCreative() || player.isSpectator()) {
                powered.remove(player.getUUID());
                continue;
            }
            ItemStack chestplate = player.getItemBySlot(SuitPiece.Kind.CHESTPLATE.slot);
            long energy = complete ? PowerItems.energy(chestplate) : 0;
            if (energy > 0) {
                run(player, chestplate, energy, server.getTickCount());
            } else if (powered.remove(player.getUUID())) {
                stop(player, complete);
            }
        }
    }

    public static boolean isComplete(Player player) {
        for (SuitPiece.Kind kind : SuitPiece.Kind.values()) {
            ItemStack stack = player.getItemBySlot(kind.slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof SuitPiece)) {
                return false;
            }
        }
        return true;
    }

    private void run(ServerPlayer player, ItemStack chestplate, long energy, int time) {
        Abilities abilities = Compat.abilities(player);
        if (powered.add(player.getUUID())) {
            Compat.tell(player, Compat.text("Suit online. Press jump twice to fly", ChatFormatting.GREEN));
        }
        if (!abilities.mayfly) {
            abilities.mayfly = true;
            player.onUpdateAbilities();
        }
        player.fallDistance = 0;
        if (abilities.flying && time % 2 == 0) {
            Vec3 eyes = player.getEyePosition(1);
            ((ServerLevel) Compat.level(player)).sendParticles(ParticleTypes.FLAME, eyes.x, Compat.feet(player) - 0.1, eyes.z, 3, 0.12, 0.05, 0.12, 0.01);
        }
        if (time % SECOND == 0) {
            long left = Math.max(0, energy - (abilities.flying ? FLYING_USE : STANDING_USE));
            PowerItems.charge(chestplate, left);
            Compat.boost(player);
            if (energy > LOW && left <= LOW) {
                Compat.tell(player, Compat.text("Suit energy is low. Land soon", ChatFormatting.RED));
            }
        }
    }

    /** @param empty whether the energy ran out, and not just a part was taken off */
    private void stop(ServerPlayer player, boolean empty) {
        Abilities abilities = Compat.abilities(player);
        boolean falling = abilities.flying;
        abilities.mayfly = false;
        abilities.flying = false;
        player.onUpdateAbilities();
        if (empty) {
            Compat.tell(player, Compat.text("Suit is out of energy. Charge the chestplate at a battery", ChatFormatting.RED));
            if (falling) {
                Compat.glide(player);
            }
        }
    }
}
