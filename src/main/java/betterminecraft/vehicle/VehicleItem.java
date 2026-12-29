package betterminecraft.vehicle;

import betterminecraft.Compat;
import betterminecraft.power.PowerItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A vehicle in the inventory, with the energy that was in it. */
public final class VehicleItem extends Item {
    public final ElectricVehicle.Kind kind;

    VehicleItem(ElectricVehicle.Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        ItemStack stack = player.getItemInHand(hand);
        VehicleEntity vehicle = kind == ElectricVehicle.Kind.BOAT ? new ElectricBoat(Vehicles.boat(), level) : new Helicopter(Vehicles.helicopter(), level);
        vehicle.snapTo(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, player.getYRot(), 0);
        if (!level.noCollision(vehicle, vehicle.getBoundingBox().deflate(0.05))) {
            Compat.hint((ServerPlayer) player, Compat.text("Not enough room here", ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        ((ElectricVehicle) vehicle).setEnergy((int) PowerItems.energy(stack));
        vehicle.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        level.addFreshEntity(vehicle);
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }
}
