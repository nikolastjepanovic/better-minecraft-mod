package betterminecraft.power;

import betterminecraft.Compat;
import betterminecraft.jobs.JobTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Brings its owner back to the teleporter, once. */
final class ReturnRemote extends RightClickItem {
    ReturnRemote(Properties properties) {
        super(properties);
    }

    static ItemStack create(ServerPlayer player) {
        ItemStack stack = new ItemStack(PowerItems.returnRemote());
        Compat.setMark(stack, "return:" + player.getUUID() + ";" + Compat.dimension(Compat.level(player)) + ";"
            + player.getEyePosition(1).x + ";" + Compat.feet(player) + ";" + player.getEyePosition(1).z);
        return Compat.icon(stack, null, java.util.Arrays.asList(
            Compat.text("Right-click to return to the teleporter", ChatFormatting.GREEN),
            Compat.text("Works once, and only for you", ChatFormatting.GRAY)));
    }

    @Override
    void activate(ServerPlayer player, ItemStack stack) {
        if (!Compat.mark(stack).startsWith("return:")) {
            return;
        }
        String[] parts = Compat.mark(stack).substring("return:".length()).split(";");
        if (!parts[0].equals(player.getUUID().toString())) {
            Compat.tell(player, Compat.text("This remote belongs to someone else", ChatFormatting.RED));
        } else if (JobTracker.carriesParcel(player)) {
            Compat.tell(player, Compat.text("Your parcel must not be teleported", ChatFormatting.RED));
        } else if (Teleporter.move(player, parts[1], Double.parseDouble(parts[2]), Double.parseDouble(parts[3]), Double.parseDouble(parts[4]))) {
            stack.shrink(1);
        }
    }
}
