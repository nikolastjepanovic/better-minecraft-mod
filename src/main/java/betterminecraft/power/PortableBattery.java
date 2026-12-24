package betterminecraft.power;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Carries energy. In the hand of somebody who wears the power suit, it loads the {@link Repulsor}. */
final class PortableBattery extends RightClickItem {
    PortableBattery(Properties properties) {
        super(properties);
    }

    @Override
    void activate(ServerPlayer player, ItemStack stack) {
        Repulsor.load(player);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return Suit.isComplete(player) ? super.use(level, player, hand) : InteractionResult.PASS;
    }
}
