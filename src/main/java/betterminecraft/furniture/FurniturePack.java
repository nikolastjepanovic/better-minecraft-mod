package betterminecraft.furniture;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
import betterminecraft.flag.Countries;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/** The models, recipes and names of the furniture: one template per kind, filled in for every wood. */
public final class FurniturePack implements PackResources {
    private static final String WOOD = "${wood}";
    private static final String COLOR = "${color}";
    private static final String FLAG = "${flag}";

    /** By type of pack, then by path within the folder "bmm" or "minecraft". */
    private static Map<PackType, Map<Identifier, byte[]>> files;

    /** With a version, or the game takes the paintings for an experiment and warns whenever a world is opened. */
    private final PackLocationInfo info = new PackLocationInfo(BetterMinecraftMod.ID + "_furniture", Component.literal("Better Minecraft Mod: Furniture"),
        PackSource.BUILT_IN, Optional.of(new KnownPack(BetterMinecraftMod.ID, "furniture", "1")));

    public FurniturePack(Path templates) {
        load(templates);
    }

    private static synchronized void load(Path templates) {
        if (files != null) {
            return;
        }
        Map<PackType, Map<Identifier, byte[]>> all = new java.util.EnumMap<>(PackType.class);
        for (PackType type : PackType.values()) {
            Map<Identifier, byte[]> found = new TreeMap<>();
            Path folder = templates.resolve(type.getDirectory()).resolve("bmm");
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.filter(Files::isRegularFile).collect(Collectors.toList())) {
                    String name = folder.relativize(path).toString().replace('\\', '/');
                    String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                    if (name.contains(WOOD)) {
                        for (String wood : Furniture.WOODS) {
                            found.put(Compat.modId(fill(name, wood)), fill(text, wood).getBytes(StandardCharsets.UTF_8));
                        }
                    } else if (name.contains(COLOR)) {
                        for (String color : Home.COLORS) {
                            found.put(Compat.modId(name.replace(COLOR, color)), text.replace(COLOR, color).getBytes(StandardCharsets.UTF_8));
                        }
                    } else if (name.contains(FLAG)) {
                        for (Countries.Country country : Countries.all()) {
                            found.put(Compat.modId(name.replace(FLAG, country.id())), text.replace(FLAG, country.id()).replace("${code}", country.code())
                                .getBytes(StandardCharsets.UTF_8));
                        }
                    } else {
                        found.put(Compat.modId(name), text.getBytes(StandardCharsets.UTF_8));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            all.put(type, found);
        }
        all.get(PackType.CLIENT_RESOURCES).put(Compat.modId("lang/en_us.json"), names().getBytes(StandardCharsets.UTF_8));
        mineable(all, "axe", Stream.concat(Furniture.WOODS.stream().flatMap(wood -> Stream.of(Furniture.Kind.values()).map(kind -> Furniture.id(wood, kind))),
            Stream.of(Home.Piece.values()).filter(piece -> !piece.isMetal()).flatMap(piece -> piece.ids().stream())));
        mineable(all, "pickaxe", Stream.of(Home.Piece.values()).filter(Home.Piece::isMetal).flatMap(piece -> piece.ids().stream()));
        // Everything solid, machines as well, keeps off rain, snow and lightning
        tag(all, "blocks_motion_no_leaves", BuiltInRegistries.BLOCK.stream().filter(block -> block.defaultBlockState().isSolid())
            .map(BuiltInRegistries.BLOCK::getKey).filter(id -> id.getNamespace().equals("bmm")).map(Identifier::getPath));
        files = all;
    }

    private static void mineable(Map<PackType, Map<Identifier, byte[]>> all, String tool, Stream<String> ids) {
        tag(all, "mineable/" + tool, ids);
    }

    private static void tag(Map<PackType, Map<Identifier, byte[]>> all, String tag, Stream<String> ids) {
        all.get(PackType.SERVER_DATA).put(Identifier.withDefaultNamespace("tags/block/" + tag + ".json"),
            ids.map(id -> "\"bmm:" + id + "\"").collect(Collectors.joining(",", "{\"values\":[", "]}")).getBytes(StandardCharsets.UTF_8));
    }

    private static String fill(String template, String wood) {
        return template.replace(WOOD, wood).replace("${log}", Furniture.log(wood));
    }

    private static String names() {
        StringBuilder text = new StringBuilder("{");
        for (String wood : Furniture.WOODS) {
            String title = Home.words(wood);
            for (Furniture.Kind kind : Furniture.Kind.values()) {
                text.append(text.length() > 1 ? "," : "").append("\"block.bmm.").append(Furniture.id(wood, kind)).append("\":\"")
                    .append(title).append(' ').append(kind.title).append('"');
            }
        }
        Home.names().forEach(name -> text.append(",\"block.bmm.").append(name[0]).append("\":\"").append(name[1]).append('"'));
        Countries.all().forEach(country -> text.append(",\"block.bmm.").append(country.id()).append("\":\"Flag: ").append(country.name()).append('"'));
        return text.append('}').toString();
    }

    private static IoSupplier<InputStream> open(byte[] content) {
        return () -> new ByteArrayInputStream(content);
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        byte[] content = files.get(type).get(id);
        return content == null ? null : open(content);
    }

    @Override
    public void listResources(PackType type, String namespace, String folder, ResourceOutput output) {
        files.get(type).forEach((id, content) -> {
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(folder + "/")) {
                output.accept(id, open(content));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return files.get(type).keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet());
    }

    /** Every file, for the tests. */
    static Map<Identifier, byte[]> all(PackType type) {
        return Collections.unmodifiableMap(files.get(type));
    }

    @Override
    public PackLocationInfo location() {
        return info;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public <T> T getMetadataSection(MetadataSectionType<T> type) {
        return null;
    }

    @Override
    public void close() {
    }
}
