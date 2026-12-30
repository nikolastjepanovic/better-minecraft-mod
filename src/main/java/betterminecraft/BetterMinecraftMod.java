package betterminecraft;

import betterminecraft.economy.Economy;
import betterminecraft.economy.Exchange;
import betterminecraft.jobs.Careers;
import betterminecraft.jobs.MissionBoard;
import betterminecraft.jobs.Missions;
import betterminecraft.jobs.Work;
import betterminecraft.power.Drone;
import betterminecraft.power.PowerGrid;
import betterminecraft.power.Surveyor;
import betterminecraft.power.Suit;
import betterminecraft.shop.Board;
import betterminecraft.shop.LoanTimer;
import betterminecraft.travel.Homes;
import betterminecraft.travel.Travel;
import betterminecraft.shop.Screens;
import java.io.IOException;
import java.util.List;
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
    private static MinecraftServer stockServer;
    private static Exchange stocks;
    private static MinecraftServer homeServer;
    private static Homes homes;
    private static final Suit SUIT = new Suit();
    public static final LoanTimer LOAN_TIMER = new LoanTimer();
    public static final Board BOARD = new Board();
    public static final Work WORK = new Work();
    public static final Missions MISSIONS = new Missions();
    public static final Travel TRAVEL = new Travel();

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

    /** The stock exchange. Null if the save file cannot be read; it is left alone then. */
    public static synchronized Exchange stocks(MinecraftServer current) {
        if (stockServer != current) {
            stockServer = current;
            try {
                stocks = new Exchange(Compat.worldFolder(current).resolve(ID).resolve("stocks.properties"));
            } catch (IOException e) {
                stocks = null;
                LOGGER.error("Could not load the stock exchange. It is closed in this world.", e);
            }
        }
        return stocks;
    }

    /** The homes of all players. Null if the save file cannot be read; it is left alone then. */
    public static synchronized Homes homes(MinecraftServer current) {
        if (homeServer != current) {
            homeServer = current;
            try {
                homes = new Homes(Compat.worldFolder(current).resolve(ID).resolve("homes.properties"));
            } catch (IOException e) {
                homes = null;
                LOGGER.error("Could not load the homes. There are none in this world.", e);
            }
        }
        return homes;
    }

    public static void tick(MinecraftServer current) {
        Drone.tick(current);
        SUIT.tick(current);
        Surveyor.tick(current);
        betterminecraft.furniture.Seat.tick(current);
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
        List<Economy.Notice> notices = economy.collect(Compat.now(current));
        if (stocks(current) != null) {
            for (ServerPlayer player : current.getPlayerList().getPlayers()) {
                Economy.Notice refund = stocks.refund(player.getUUID(), economy);
                if (refund != null) {
                    notices.add(refund);
                }
            }
            notices.addAll(stocks.tick(Compat.now(current), economy));
        }
        for (Economy.Notice notice : notices) {
            ServerPlayer player = current.getPlayerList().getPlayer(notice.player);
            if (player != null) {
                Compat.tell(player, Compat.text(notice.text, notice.good ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
        }
        LOAN_TIMER.tick(current, economy);
        BOARD.tick(current, economy, power(current));
        if (careers(current) != null) {
            WORK.tick(current, careers);
        }
        if (homes(current) != null) {
            TRAVEL.tick(current, economy, homes);
        }
        if (missions(current) != null) {
            MISSIONS.tick(current, economy, missions);
        }
    }

    /** Takes away the beams and drones that are only shown, so that they do not become part of the world. */
    public static synchronized void stop(MinecraftServer current) {
        current.getPlayerList().getPlayers().forEach(Screens::returnGoods);
        Surveyor.clear();
        betterminecraft.furniture.Seat.clear();
        if (powerServer == current && power != null) {
            power.stop(current);
        }
    }

    private interface Save {
        void save() throws IOException;
    }

    /** One file that cannot be written does not keep the others from it. */
    private static void save(boolean condition, Save save) {
        if (condition) {
            try {
                save.save();
            } catch (IOException e) {
                LOGGER.error("Could not save the economy, the machines, the careers, the missions, the stocks or the homes", e);
            }
        }
    }

    /** Runs whenever Minecraft saves the world. */
    public static synchronized void save(MinecraftServer current) {
        save(server == current, () -> economy.save());
        save(powerServer == current && power != null, () -> power.save());
        save(careerServer == current && careers != null, () -> careers.save());
        save(missionServer == current && missions != null, () -> missions.save());
        save(stockServer == current && stocks != null, () -> stocks.save());
        save(homeServer == current && homes != null, () -> homes.save());
    }
}
