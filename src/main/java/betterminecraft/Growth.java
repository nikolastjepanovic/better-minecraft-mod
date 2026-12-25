package betterminecraft;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** How fast baby villagers grow up. The same in all worlds, because it is kept with the settings of the game. */
public final class Growth {
    public static final int NORMAL = 1;
    public static final int FASTEST = 100;
    private static final String KEY = "growth";
    private static int speed = -1;

    private Growth() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(BetterMinecraftMod.ID + ".properties");
    }

    /** 1 is as slow as usual, 10 is ten times as fast. */
    public static synchronized int speed() {
        if (speed < 0) {
            speed = NORMAL;
            try {
                if (Files.exists(file())) {
                    speed = limit(Integer.parseInt(load().getProperty(KEY, "1").trim()));
                }
            } catch (IOException | IllegalArgumentException e) {
                BetterMinecraftMod.LOGGER.error("Could not read " + file() + ". Villagers grow up as usual.", e);
            }
        }
        return speed;
    }

    public static synchronized void set(int faster) throws IOException {
        Properties settings = Files.exists(file()) ? load() : new Properties();
        settings.setProperty(KEY, Integer.toString(limit(faster)));
        Files.createDirectories(file().getParent());
        try (OutputStream out = Files.newOutputStream(file())) {
            settings.store(out, "Better Minecraft Mod. growth: how many times as fast baby villagers grow up, from 1 to " + FASTEST);
        }
        speed = limit(faster);
    }

    private static Properties load() throws IOException {
        Properties settings = new Properties();
        try (InputStream in = Files.newInputStream(file())) {
            settings.load(in);
        }
        return settings;
    }

    private static int limit(int faster) {
        return Math.max(NORMAL, Math.min(FASTEST, faster));
    }

    /** The age of a baby after one more tick at the current speed. It is below 0 until the baby has grown up. */
    public static int hurry(int age) {
        return Math.min(0, age + speed() - 1);
    }
}
