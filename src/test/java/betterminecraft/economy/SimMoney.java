package betterminecraft.economy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Opens the real economy and the real stock exchange with a fixed seed. */
public final class SimMoney {
    private SimMoney() {
    }

    public static Economy economy(Path folder, long seed) throws IOException {
        Path file = folder.resolve("economy");
        Files.writeString(file, "salt=" + seed + "\nwhole-loans-raise-limits=true\n");
        return new Economy(file);
    }

    public static Exchange exchange(long seed) throws IOException {
        return new Exchange(null, seed);
    }
}
