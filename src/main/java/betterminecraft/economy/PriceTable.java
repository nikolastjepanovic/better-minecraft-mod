package betterminecraft.economy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Prices of every tradable item from every supported Minecraft version. */
public final class PriceTable {
    private static final String FILE = "/better-minecraft-mod/prices.tsv";
    private static final Map<String, Price> PRICES = load();

    private PriceTable() {
    }

    /** The price for a full item id such as "minecraft:stone", or null if the shop does not trade it. */
    public static Price get(String id) {
        return id.startsWith("minecraft:") ? PRICES.get(id.substring("minecraft:".length())) : null;
    }

    /** Goods that may be picked as a daily demand. */
    static List<Price> demandable() {
        List<Price> result = new ArrayList<>();
        for (Price price : PRICES.values()) {
            if (price.demandable) {
                result.add(price);
            }
        }
        return result;
    }

    private static Map<String, Price> load() {
        Map<String, Price> prices = new LinkedHashMap<>();
        try (InputStream in = PriceTable.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException(FILE + " is missing from the mod jar");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split("\t", -1);
                prices.put(f[0], new Price(f[0], Long.parseLong(f[1]), f[2], f[3], !f[4].contains("sell"), f[4].contains("demand")));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return prices;
    }
}
