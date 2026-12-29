package betterminecraft.blueprint;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/** All blueprints: those that come with the mod, and the files in the folder of the player. */
public final class Library {
    /** Before the names of our own designs. */
    public static final String BUILT_IN = "design:";

    private static String lastName;
    private static long lastChange;
    private static Blueprint last;

    private Library() {
    }

    /** The same for all worlds, so that buildings can be taken along. */
    public static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("blueprints");
    }

    /** File names, newest first. */
    public static List<String> files() {
        List<Path> found = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (Stream<Path> files = Files.list(folder())) {
                files.filter(file -> BlueprintFiles.ENDINGS.stream().anyMatch(file.getFileName().toString().toLowerCase(Locale.ROOT)::endsWith)).forEach(found::add);
            }
        } catch (IOException e) {
            return List.of();
        }
        found.sort(java.util.Comparator.comparing((Path file) -> -file.toFile().lastModified()));
        return found.stream().map(file -> file.getFileName().toString()).toList();
    }

    public static String title(String name) {
        if (name.startsWith(BUILT_IN)) {
            Designs design = Designs.byId(name.substring(BUILT_IN.length()));
            return design == null ? name : design.title;
        }
        return name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
    }

    public static synchronized Blueprint load(String name) throws IOException {
        if (name.startsWith(BUILT_IN)) {
            Designs design = Designs.byId(name.substring(BUILT_IN.length()));
            if (design == null) {
                throw new IOException("There is no such blueprint");
            }
            return design.build();
        }
        Path file = folder().resolve(name).normalize();
        if (!folder().normalize().equals(file.getParent()) || !Files.exists(file)) {
            throw new IOException("The file is not in the folder any more");
        }
        long change = Files.getLastModifiedTime(file).toMillis();
        if (last == null || !name.equals(lastName) || change != lastChange) {
            last = BlueprintFiles.read(file);
            lastName = name;
            lastChange = change;
        }
        return last;
    }

    /** Saves a building under this name. Returns the name of the file. */
    public static String save(Blueprint blueprint, String title) throws IOException {
        String clean = title.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        clean = clean.isEmpty() ? "Building" : clean.substring(0, Math.min(40, clean.length()));
        String name = clean + ".nbt";
        for (int i = 2; Files.exists(folder().resolve(name)); i++) {
            name = clean + " " + i + ".nbt";
        }
        BlueprintFiles.write(blueprint, folder().resolve(name));
        return name;
    }
}
