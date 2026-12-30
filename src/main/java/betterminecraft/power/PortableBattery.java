package betterminecraft.power;

import betterminecraft.Compat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Carries energy. In the hand of somebody who wears the power suit, it loads the {@link Repulsor}. */
final class PortableBattery extends RightClickItem {
    final Portable size;

    PortableBattery(Portable size, Properties properties) {
        super(properties);
        this.size = size;
    }

    /** How much energy is in all portable batteries of a player. */
    static long count(ServerPlayer player) {
        return move(player, Long.MAX_VALUE, false);
    }

    /** Takes up to this much energy out of the portable batteries of a player. Returns how much it was. */
    static long take(ServerPlayer player, long wanted) {
        return move(player, wanted, true);
    }

    private static long move(ServerPlayer player, long wanted, boolean really) {
        Inventory inventory = Compat.inventory(player);
        long found = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            long inside = PowerItems.isPortable(stack) ? PowerItems.energy(stack) : 0;
            long taken = Math.min(inside, wanted - found);
            if (really && taken > 0) {
                PowerItems.charge(stack, inside - taken);
            }
            found += taken;
        }
        return found;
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
