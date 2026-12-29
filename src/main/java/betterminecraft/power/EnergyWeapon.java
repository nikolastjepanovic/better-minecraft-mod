package betterminecraft.power;

import betterminecraft.Compat;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hits whatever the player looks at, for energy. Charged in the window of a battery. */
public final class EnergyWeapon extends RightClickItem {
    /** The weapons of the shop. */
    public enum Kind {
        RAYGUN("raygun", 150_000_00, 20_000, 200, 40, 12, false, 10),
        STUNNER("stunner", 50_000_00, 5_000, 100, 16, 1, true, 20);

        public final String id;
        public final long cents;
        public final int capacity;
        public final int use;
        public final int range;
        public final int damage;
        final boolean stuns;
        final int cooldown;

        Kind(String id, long cents, int capacity, int use, int range, int damage, boolean stuns, int cooldown) {
            this.id = id;
            this.cents = cents;
            this.capacity = capacity;
            this.use = use;
            this.range = range;
            this.damage = damage;
            this.stuns = stuns;
            this.cooldown = cooldown;
        }
    }

    final Kind kind;

    EnergyWeapon(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    void activate(ServerPlayer player, ItemStack stack) {
        long energy = PowerItems.energy(stack);
        if (energy < kind.use) {
            Compat.tell(player, Compat.text("Empty. Charge it in the window of a battery", ChatFormatting.RED));
            Compat.cooldown(player, stack, 20);
            return;
        }
        ServerLevel level = (ServerLevel) Compat.level(player);
        Shot shot = aim(player, kind.range);
        if (shot.target != null) {
            Compat.shock(level, shot.target, player, kind.damage);
            if (kind.stuns) {
                Compat.stun(shot.target);
            }
        }
        Compat.sparks(level, shot.from.add(0, -0.3, 0), shot.to);
        Compat.playSound(player, SoundEvents.FIREWORK_ROCKET_BLAST, 2);
        PowerItems.charge(stack, energy - kind.use);
        Compat.cooldown(player, stack, kind.cooldown);
    }

    /** From the eyes of a player to what they look at. */
    static final class Shot {
        final Vec3 from;
        final Vec3 to;
        /** Null if there is only a wall, or nothing. */
        final LivingEntity target;

        private Shot(Vec3 from, Vec3 to, LivingEntity target) {
            this.from = from;
            this.to = to;
            this.target = target;
        }
    }

    static Shot aim(ServerPlayer player, int range) {
        ServerLevel level = (ServerLevel) Compat.level(player);
        Vec3 from = player.getEyePosition(1);
        Vec3 to = from.add(player.getViewVector(1).scale(range));
        HitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) {
            to = wall.getLocation();
        }
        LivingEntity target = null;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(from.x, from.y, from.z, to.x, to.y, to.z).inflate(1))) {
            // Neither what the player rides, or who rides along, nor somebody who is not really there
            boolean spared = entity.getRootVehicle() == player.getRootVehicle() || !entity.isAlive() || entity.isSpectator();
            Optional<Vec3> hit = spared ? Optional.empty() : entity.getBoundingBox().inflate(0.3).clip(from, to);
            if (hit.isPresent()) {
                target = entity; // the closest one, because the line now ends here
                to = hit.get();
            }
        }
        return new Shot(from, to, target);
    }
}
