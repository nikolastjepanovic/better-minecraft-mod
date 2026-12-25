package betterminecraft.jobs;

import betterminecraft.Compat;
import java.util.function.Predicate;

/** Looks for names that the running version of the game does not know. */
public final class JobCheck {
    private JobCheck() {
    }

    public static void requireNames() {
        Wages.MINING.keySet().forEach(name -> require(name, Compat::isBlock));
        Wages.HARVEST.keySet().forEach(name -> require(name, Compat::isBlock));
        Wages.HUNTING.keySet().forEach(name -> require(name, Compat::isEntity));
        for (Career career : Career.values()) {
            require(Work.icon(career), Compat::isItem);
        }
        for (int level = 0; level < Mission.LEVELS; level++) {
            require(MissionBoard.REWARDS[level], Compat::isItem);
            require(MissionBoard.OUTLAWS[level], Compat::isEntity);
            require(MissionBoard.BEASTS[level], Compat::isEntity);
        }
        require(MissionBoard.LOOT, Compat::isItem);
    }

    private static void require(String[] pairs, Predicate<String> exists) {
        for (String pair : pairs) {
            require(pair.split(":")[0], exists);
        }
    }

    private static void require(String name, Predicate<String> exists) {
        if (!exists.test(name)) {
            throw new IllegalStateException("There is no " + name + " in this version of the game");
        }
    }
}
