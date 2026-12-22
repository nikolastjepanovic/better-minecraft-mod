package betterminecraft;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
//? if >=1.16 {
import net.minecraft.server.packs.PackResources;
//?} else {
/*import net.minecraft.server.packs.FolderResourcePack;
import net.minecraft.server.packs.Pack;
*///?}
//? if >=1.19.3 {
import net.minecraft.server.packs.PathPackResources;
//?} elif >=1.16 {
/*import net.minecraft.server.packs.FolderPackResources;
*///?}
//? if >=1.20.5 {
import java.util.Optional;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
//?}
//? if <1.19.3 {
/*import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
*///?}

/** The textures of the mod as a resource pack. Only used on the client. */
public final class ModResources {
    private static final String FOLDER = "pack";

    private ModResources() {
    }

    //? if >=1.16 {
    public static PackResources open() {
        //? if >=1.20.5 {
        PackLocationInfo info = new PackLocationInfo(BetterMinecraftMod.ID, Compat.text("Better Minecraft Mod"), PackSource.BUILT_IN, Optional.empty());
        return new PathPackResources(info, folder());
        //?} elif >=1.19.3 {
        /*return new PathPackResources(BetterMinecraftMod.ID, folder(), true);
        *///?} else {
        /*return new FolderPackResources(unpacked().toFile());
        *///?}
    }
    //?} else {
    /*public static Pack open() {
        return new FolderResourcePack(unpacked().toFile());
    }
    *///?}

    static Path folder() {
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            if (mod.getMetadata().getId().startsWith(BetterMinecraftMod.ID + "-mc")) {
                return mod.getPath(FOLDER);
            }
        }
        throw new IllegalStateException("Better Minecraft Mod cannot find itself");
    }

    //? if <1.19.3 {
    /*private static Path unpacked;

    /^* These versions can only read resource packs from ordinary folders. ^/
    private static synchronized Path unpacked() {
        if (unpacked == null) {
            try (Stream<Path> stream = Files.walk(folder())) {
                Path target = Files.createTempDirectory(BetterMinecraftMod.ID);
                List<Path> files = stream.filter(Files::isRegularFile).collect(Collectors.toList());
                for (Path file : files) {
                    Path copy = target.resolve(folder().relativize(file).toString());
                    Files.createDirectories(copy.getParent());
                    Files.copy(file, copy);
                    copy.toFile().deleteOnExit();
                }
                unpacked = target;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return unpacked;
    }
    *///?}
}
