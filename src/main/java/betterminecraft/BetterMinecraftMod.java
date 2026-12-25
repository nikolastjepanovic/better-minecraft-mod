package betterminecraft;

import betterminecraft.economy.Economy;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.jobs.Missions;
import betterminecraft.jobs.Work;
import betterminecraft.power.Drone;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.Suit;
import betterminecraft.shop.LoanTimer;
import java.io.IOException;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Owns the economy and the machines of the world that is currently open. */
public final class BetterMinecraftMod {
    public static final String ID = "better-minecraft-mod";
    public static final Logger LOGGER = LogManager.getLogger(ID);

    private static MinecraftServer server;
    private static Economy economy;
    private static MinecraftServer powerServer;
    private static PowerGrid power;
    private static MinecraftServer careerServer;
    private static Careers careers;
    private static MinecraftServer missionServer;
    private static MissionBoard missions;
    private static final Suit SUIT = new Suit();
    public static final LoanTimer LOAN_TIMER = new LoanTimer();
    public static final Work WORK = new Work();
    public static final Missions MISSIONS = new Missions();

    private BetterMinecraftMod() {
    }

    /** Loads the economy on first use. Throws rather than starting over if the save file cannot be read. */
    public static synchronized Economy economy(MinecraftServer current) throws IOException {
        if (server != current) {
            economy = new Economy(Compat.worldFolder(current).resolve(ID).resolve("economy.properties"));
            server = current;
        }
        return economy;
    }

    /** All machines of the world. Null if the save file cannot be read; it is left alone then. */
    public static synchronized PowerGrid power(MinecraftServer current) {
        if (powerServer != current) {
            powerServer = current;
            try {
                power = new PowerGrid(Compat.worldFolder(current).resolve(ID).resolve("electricity.tsv"));
            } catch (IOException e) {
                power = null;
                LOGGER.error("Could not load the machines. Electricity is off in this world.", e);
            }
        }
        return power;
    }

    /** The careers of all players. Null if the save file cannot be read; it is left alone then. */
    public static synchronized Careers careers(MinecraftServer current) {
        if (careerServer != current) {
            careerServer = current;
            try {
                careers = new Careers(Compat.worldFolder(current).resolve(ID).resolve("careers.properties"));
            } catch (IOException e) {
                careers = null;
                LOGGER.error("Could not load the careers. There are none in this world.", e);
            }
        }
        return careers;
    }

    /** The missions of all players. Null if the save file cannot be read; it is left alone then. */
    public static synchronized MissionBoard missions(MinecraftServer current) {
        if (missionServer != current) {
            missionServer = current;
            try {
                missions = new MissionBoard(Compat.worldFolder(current).resolve(ID).resolve("missions.properties"));
            } catch (IOException e) {
                missions = null;
                LOGGER.error("Could not load the missions. There are none in this world.", e);
            }
        }
        return missions;
    }

    public static void tick(MinecraftServer current) {
        Drone.tick(current);
        SUIT.tick(current);
        collectLoans(current);
        PowerGrid grid = power(current);
        if (grid != null) {
            try {
                grid.tick(current, economy(current));
            } catch (IOException e) {
                powerServer = current;
                power = null;
                LOGGER.error("Could not load the economy. Electricity is off in this world.", e);
            }
        }
    }

    private static void collectLoans(MinecraftServer current) {
        if (server != current) {
            return; // Nothing has needed the economy yet. What falls due until then is collected later.
        }
        for (Economy.Notice notice : economy.collect(Compat.now(current))) {
            ServerPlayer player = current.getPlayerList().getPlayer(notice.player);
            if (player != null) {
                Compat.tell(player, Compat.text(notice.text, notice.good ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
        }
        LOAN_TIMER.tick(current, economy);
        if (careers(current) != null) {
            WORK.tick(current, careers);
        }
        if (missions(current) != null) {
            MISSIONS.tick(current, economy, missions);
        }
    }

    /** Runs whenever Minecraft saves the world. */
    public static synchronized void save(MinecraftServer current) {
        try {
            if (server == current) {
                economy.save();
            }
            if (powerServer == current && power != null) {
                power.save();
            }
            if (careerServer == current && careers != null) {
                careers.save();
            }
            if (missionServer == current && missions != null) {
                missions.save();
            }
        } catch (IOException e) {
            LOGGER.error("Could not save the economy, the machines, the careers or the missions", e);
        }
    }
}
