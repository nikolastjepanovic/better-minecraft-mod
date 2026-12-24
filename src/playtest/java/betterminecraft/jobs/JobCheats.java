package betterminecraft.jobs;

import betterminecraft.Compat;
import betterminecraft.economy.Economy;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Lets the play test have the jobs it wants. */
public final class JobCheats {
    private JobCheats() {
    }

    /** Takes a job of any size without waiting until it is offered. */
    public static Contract take(ServerPlayer player, JobBoard board, Economy economy, String id, int amount, MinecraftServer server) {
        Job job = JobTable.get(id);
        if (job == null) {
            throw new AssertionError("There is no job " + id);
        }
        Offer offer = new Offer(job, amount, 10_00, 100_00, 0);
        String problem = JobTracker.accept(player, board, economy, offer, Compat.now(server));
        if (problem != null) {
            throw new AssertionError(problem);
        }
        List<Contract> contracts = board.contracts(player.getUUID());
        return contracts.get(contracts.size() - 1);
    }
}
