package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.PowerItems;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.FixedFormat;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * The board at the right of the screen: the money, what the power plants of the player make, and what that earns.
 * Only the player is told about it. It never becomes part of the scoreboard of the world, and gives way to one that the world shows there.
 */
public final class Board {
    private static final String NAME = "better-minecraft-mod";
    private static final Objective OBJECTIVE = new Objective(new Scoreboard(), NAME, ObjectiveCriteria.DUMMY,
        Compat.text("Better Minecraft", ChatFormatting.GOLD, ChatFormatting.BOLD), ObjectiveCriteria.RenderType.INTEGER, false, null);

    /** What every player sees now. A player who dies keeps the connection, and with it the board. */
    private final Map<ServerGamePacketListenerImpl, List<String>> shown = new IdentityHashMap<>();
    private long tick;

    /** @param grid null if it cannot be read */
    public void tick(MinecraftServer server, Economy economy, PowerGrid grid) {
        if (++tick % 10 != 0) {
            return;
        }
        shown.keySet().removeIf(connection -> server.getPlayerList().getPlayer(connection.player.getUUID()) != connection.player);
        Objective other = server.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (other == null && economy.isBoardShown(id)) {
                show(player, List.of(Money.format(economy.balance(id)), PowerItems.format(grid == null ? 0 : grid.made(id)) + "/s",
                    Money.format(grid == null ? 0 : PowerGrid.saleCents(grid.sold(id))) + "/s"));
            } else if (shown.remove(player.connection) != null) {
                player.connection.send(new ClientboundSetObjectivePacket(OBJECTIVE, ClientboundSetObjectivePacket.METHOD_REMOVE));
                if (other != null) {
                    player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, other));
                }
            }
        }
    }

    /** The money, the electricity and what it earns, as the player reads on the board, or an empty list if there is none. */
    public List<String> shown(ServerPlayer player) {
        return shown.getOrDefault(player.connection, List.of());
    }

    private void show(ServerPlayer player, List<String> values) {
        List<String> before = shown.put(player.connection, new ArrayList<>(values));
        if (before == null) {
            player.connection.send(new ClientboundSetObjectivePacket(OBJECTIVE, ClientboundSetObjectivePacket.METHOD_ADD));
            player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, OBJECTIVE));
        }
        String[] titles = {"Money", "Power plants", "Electricity sold"};
        ChatFormatting[] colors = {ChatFormatting.GREEN, ChatFormatting.AQUA, ChatFormatting.GREEN};
        for (int i = 0; i < titles.length; i++) {
            if (before == null || !before.get(i).equals(values.get(i))) {
                Component value = Compat.text(values.get(i), colors[i]);
                player.connection.send(new ClientboundSetScorePacket(titles[i], NAME, titles.length - i,
                    Optional.of(Compat.text(titles[i] + "  ", ChatFormatting.WHITE)), Optional.of(new FixedFormat(value))));
            }
        }
    }
}
