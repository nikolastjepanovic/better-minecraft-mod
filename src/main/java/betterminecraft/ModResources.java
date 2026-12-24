package betterminecraft;

import betterminecraft.furniture.FurniturePack;
import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;

/** The textures of the mod as a resource pack. Only used on the client. */
public final class ModResources {
    private static final String FOLDER = "pack";

    private ModResources() {
    }

    public static PackResources open() {
        PackLocationInfo info = new PackLocationInfo(BetterMinecraftMod.ID, Compat.text("Better Minecraft Mod"), PackSource.BUILT_IN, Optional.empty());
        return new PathPackResources(info, folder());
    }

    /** Also a data pack, with the recipes. */
    public static PackResources openFurniture() {
        return new FurniturePack(folder("furniture"));
    }

    static Path folder() {
        return folder(FOLDER);
    }

    private static Path folder(String name) {
        return FabricLoader.getInstance().getModContainer(BetterMinecraftMod.ID).orElseThrow().findPath(name).orElseThrow();
    }
}
