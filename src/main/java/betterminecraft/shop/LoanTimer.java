package betterminecraft.shop;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import betterminecraft.economy.Money;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/** Counts down to the next installment, in a bar at the top of the screen and in the open /loan window. */
public final class LoanTimer {
    private static final class Bar {
        final ServerPlayer player;
        final ServerBossEvent event;

        Bar(ServerPlayer player) {
            this.player = player;
            //? if >=26.1 {
            event = new ServerBossEvent(UUID.randomUUID(), Compat.text(""), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
            //?} else {
            /*event = new ServerBossEvent(Compat.text(""), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
            *///?}
            event.addPlayer(player);
        }
    }

    private final Map<UUID, Bar> bars = new HashMap<>();
    private long second = -1;

    public void tick(MinecraftServer server, Economy economy) {
        long now = Compat.now(server);
        if (now / 20 == second) {
            return;
        }
        second = now / 20;
        bars.values().removeIf(bar -> {
            // Dying or joining again makes a new player, who gets a new bar.
            boolean gone = server.getPlayerList().getPlayer(bar.player.getUUID()) != bar.player;
            if (gone) {
                bar.event.removeAllPlayers();
            }
            return gone;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            if (economy.debt(id) > 0 && economy.isTimerShown(id)) {
                show(bars.computeIfAbsent(id, i -> new Bar(player)).event, economy, id, now);
            } else {
                Bar bar = bars.remove(id);
                if (bar != null) {
                    bar.event.removeAllPlayers();
                }
            }
            if (player.containerMenu instanceof LoanMenu) {
                ((LoanMenu) player.containerMenu).redraw();
            }
        }
    }

    public boolean isShown(UUID player) {
        return bars.containsKey(player);
    }

    private static void show(ServerBossEvent bar, Economy economy, UUID id, long now) {
        long payment = economy.nextPayment(id);
        long missing = payment - economy.balance(id);
        String time = time(economy, id, now);
        boolean overdue = economy.overdue(id) > 0;
        String text = missing > 0 ? (overdue ? "Loan overdue! " : "Loan: ") + Money.format(missing) + " missing, 10% interest in " + time
            : "Loan: " + Money.format(payment) + " due in " + time;
        bar.setName(Compat.text(text, missing > 0 ? ChatFormatting.RED : ChatFormatting.WHITE));
        bar.setColor(missing > 0 ? BossEvent.BossBarColor.RED : overdue ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        float left = Math.min(1, economy.untilPayment(id, now) / (float) Economy.DAY);
        //? if >=1.17 {
        bar.setProgress(left);
        //?} else {
        /*bar.setPercent(left);
        *///?}
    }

    /** Minutes and seconds until the next installment. */
    static String time(Economy economy, UUID id, long now) {
        long seconds = (economy.untilPayment(id, now) + 19) / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
