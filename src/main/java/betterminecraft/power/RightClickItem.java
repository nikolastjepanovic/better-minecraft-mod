package betterminecraft.power;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An item that does something on the server when it is used. */
abstract class RightClickItem extends Item {
    RightClickItem(Properties properties) {
        super(properties);
    }

    abstract void activate(ServerPlayer player, ItemStack stack);

    private void used(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer) {
            activate((ServerPlayer) player, player.getItemInHand(hand));
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        used(player, hand);
        return InteractionResult.SUCCESS;
    }
}
