package betterminecraft.furniture;

import betterminecraft.BetterMinecraftMod;
import betterminecraft.Compat;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/** The models, recipes and names of the furniture: one template per kind, filled in for every wood. */
public final class FurniturePack implements PackResources {
    /** By type of pack, then by path within the folder "bmm" or "minecraft". */
    private static Map<PackType, Map<Identifier, byte[]>> files;

    private final PackLocationInfo info = new PackLocationInfo(BetterMinecraftMod.ID + "_furniture", Component.literal("Better Minecraft Mod: Furniture"),
        PackSource.BUILT_IN, Optional.empty());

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
                    for (String wood : Furniture.WOODS) {
                        found.put(Compat.modId(fill(name, wood)), fill(text, wood).getBytes(StandardCharsets.UTF_8));
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            all.put(type, found);
        }
        all.get(PackType.CLIENT_RESOURCES).put(Compat.modId("lang/en_us.json"), names().getBytes(StandardCharsets.UTF_8));
        String ids = Furniture.WOODS.stream().flatMap(wood -> Stream.of(Furniture.Kind.values()).map(kind -> "\"bmm:" + Furniture.id(wood, kind) + "\""))
            .collect(Collectors.joining(","));
        all.get(PackType.SERVER_DATA).put(Identifier.withDefaultNamespace("tags/block/mineable/axe.json"),
            ("{\"values\":[" + ids + "]}").getBytes(StandardCharsets.UTF_8));
        files = all;
    }

    private static String fill(String template, String wood) {
        return template.replace("${wood}", wood).replace("${log}", Furniture.log(wood));
    }

    private static String names() {
        StringBuilder text = new StringBuilder("{");
        for (String wood : Furniture.WOODS) {
            String title = Stream.of(wood.split("_")).map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1)).collect(Collectors.joining(" "));
            for (Furniture.Kind kind : Furniture.Kind.values()) {
                text.append(text.length() > 1 ? "," : "").append("\"block.bmm.").append(Furniture.id(wood, kind)).append("\":\"")
                    .append(title).append(' ').append(kind.title).append('"');
            }
        }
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
