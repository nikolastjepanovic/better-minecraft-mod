package betterminecraft.power;

import betterminecraft.Compat;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.TagValueInput;

/** The body that stays behind while its player is a {@link Drone}. It looks at the controller, and is never saved. */
final class Pilot extends Mannequin {
    private static final EquipmentSlot[] CLOTHES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Pose[] POSES = {Pose.STANDING, Pose.CROUCHING, Pose.SWIMMING};
    private static final float LOOKS_DOWN = 32;

    /** The first thing that hurt this body, or null. */
    DamageSource hurtBy;
    float damage;

    Pilot(ServerPlayer player, ServerLevel level, Drone.Home home) {
        super(level);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("hide_description", true);
        readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
        entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, player.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        setMainArm(player.getMainArm());
        for (EquipmentSlot slot : CLOTHES) {
            setItemSlot(slot, player.getItemBySlot(slot).copy());
        }
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(PowerItems.droneController()));
        snapTo(home.x, home.y, home.z, home.yaw, LOOKS_DOWN);
        setYHeadRot(home.yaw);
        setYBodyRot(home.yaw);
        for (Pose pose : POSES) { // crouches or crawls where the ceiling is low, like the player
            setPose(pose);
            if (level.noCollision(this)) {
                break;
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (hurtBy == null && !isInvulnerableTo(level, source)) {
            hurtBy = source;
            damage = amount;
        }
        return false;
    }

    /** The body of a player who saves the world in the air is made again. A second one in the world file would stay for good. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    Drone.Home place(Drone.Home before) {
        return new Drone.Home(Compat.dimension(level()), getX(), getY(), getZ(), before.yaw, before.pitch);
    }
}
