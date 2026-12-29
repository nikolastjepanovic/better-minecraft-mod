package betterminecraft.strategies;

import betterminecraft.economy.Price;
import betterminecraft.economy.PriceTable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Recipes, villager trades and barter goods of the installed game, read from its jar, with the prices of the shop. */
final class CheaterData {
    /** Best way to get one of these items, in cents. */
    record Way(double cents, String how) {
    }

    /** One thing that a villager sells or buys. */
    record Trade(String villager, String name, int level, String wants, int count, String also, int alsoCount, String gives, int given,
                 int uses, double multiplier, boolean enchanted) {
    }

    private static final String DATA = "data/minecraft/";
    /** What an empty container is worth again after crafting. */
    private static final Map<String, String> LEFT = Map.of("lava_bucket", "bucket", "water_bucket", "bucket", "milk_bucket", "bucket",
        "powder_snow_bucket", "bucket", "honey_bottle", "glass_bottle", "dragon_breath", "glass_bottle");

    final Map<String, JsonElement> files = new TreeMap<>();
    /** How many of the trades of a level each villager has, by "armorer/5". */
    final Map<String, Integer> amounts = new HashMap<>();
    final List<Trade> trades = new ArrayList<>();
    final Map<String, Way> best = new LinkedHashMap<>();
    int recipes;

    CheaterData() {
        try {
            String url = CheaterData.class.getResource("/" + DATA + "recipe/stick.json").toURI().getSchemeSpecificPart();
            try (JarFile jar = new JarFile(Path.of(java.net.URI.create(url.substring(0, url.indexOf('!')).replace(" ", "%20"))).toFile())) {
                for (Enumeration<JarEntry> all = jar.entries(); all.hasMoreElements();) {
                    JarEntry entry = all.nextElement();
                    String name = entry.getName();
                    if (name.startsWith(DATA) && name.endsWith(".json") && name.substring(DATA.length())
                            .matches("(recipe|tags/item|tags/villager_trade|villager_trade|trade_set)/.*|loot_table/gameplay/piglin_bartering.json")) {
                        try (Reader in = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                            files.put(name.substring(DATA.length(), name.length() - 5), JsonParser.parseReader(in));
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
        readTrades();
        craft();
    }

    static String plain(String id) {
        return id.replace("minecraft:", "");
    }

    static double buy(String item) {
        Price price = PriceTable.get("minecraft:" + item);
        return price == null || !price.buyable ? Double.POSITIVE_INFINITY : price.buyCents;
    }

    /** What the shop pays for a new one on a normal day, in cents. */
    static double sell(String item) {
        Price price = PriceTable.get("minecraft:" + item);
        return price == null ? 0 : price.buyCents * price.soldShare;
    }

    // --- crafting

    private List<String> items(JsonElement ingredient) {
        List<String> all = new ArrayList<>();
        if (ingredient == null || ingredient.isJsonNull()) {
            return all;
        }
        if (ingredient.isJsonArray()) {
            ingredient.getAsJsonArray().forEach(one -> all.addAll(items(one)));
        } else if (ingredient.isJsonPrimitive()) {
            String name = plain(ingredient.getAsString());
            if (name.startsWith("#")) {
                JsonElement tag = files.get("tags/item/" + name.substring(1));
                if (tag != null) {
                    all.addAll(items(tag.getAsJsonObject().get("values")));
                }
            } else {
                all.add(name);
            }
        } else if (ingredient.getAsJsonObject().has("id")) {
            all.addAll(items(ingredient.getAsJsonObject().get("id")));
        }
        return all;
    }

    private double cheapest(JsonElement ingredient) {
        double least = Double.POSITIVE_INFINITY;
        for (String item : items(ingredient)) {
            Way way = best.get(item);
            String left = LEFT.get(item);
            if (way != null) {
                least = Math.min(least, way.cents - (left == null ? 0 : sell(left)));
            }
        }
        return least;
    }

    /** Looks for the cheapest way to every item until nothing gets cheaper. Fuel is free here, so the result is too kind. */
    private void craft() {
        files.keySet().stream().filter(name -> name.startsWith("tags/item/")).forEach(name -> items(files.get(name).getAsJsonObject().get("values")).forEach(this::offer));
        List<JsonObject> all = new ArrayList<>();
        files.forEach((name, file) -> {
            if (name.startsWith("recipe/")) {
                all.add(file.getAsJsonObject());
                JsonElement result = file.getAsJsonObject().get("result");
                if (result != null) {
                    items(result).forEach(this::offer);
                }
                for (String key : new String[] {"ingredient", "ingredients", "base", "addition", "template", "input", "material"}) {
                    items(file.getAsJsonObject().get(key)).forEach(this::offer);
                }
                if (file.getAsJsonObject().has("key")) {
                    file.getAsJsonObject().getAsJsonObject("key").entrySet().forEach(e -> items(e.getValue()).forEach(this::offer));
                }
            }
        });
        boolean changed = true;
        for (int round = 0; changed && round < 50; round++) {
            changed = false;
            recipes = 0;
            for (JsonObject recipe : all) {
                double cents = 0;
                switch (plain(recipe.get("type").getAsString())) {
                    case "crafting_shaped":
                        for (JsonElement row : recipe.getAsJsonArray("pattern")) {
                            for (char c : row.getAsString().toCharArray()) {
                                cents += c == ' ' ? 0 : cheapest(recipe.getAsJsonObject("key").get(String.valueOf(c)));
                            }
                        }
                        break;
                    case "crafting_shapeless":
                        for (JsonElement one : recipe.getAsJsonArray("ingredients")) {
                            cents += cheapest(one);
                        }
                        break;
                    case "smelting": case "blasting": case "smoking": case "campfire_cooking": case "stonecutting":
                        cents = cheapest(recipe.get("ingredient"));
                        break;
                    case "smithing_transform":
                        cents = cheapest(recipe.get("base")) + cheapest(recipe.get("addition")) + cheapest(recipe.get("template"));
                        break;
                    case "crafting_transmute":
                        cents = cheapest(recipe.get("input")) + cheapest(recipe.get("material"));
                        break;
                    default:
                        continue; // potions, banners, fireworks and maps: their contents have prices of their own or are not sold
                }
                JsonObject result = recipe.getAsJsonObject("result");
                if (!result.has("id")) {
                    continue; // the same thing again with something changed
                }
                recipes++;
                String item = plain(result.get("id").getAsString());
                cents /= result.has("count") ? result.get("count").getAsInt() : 1;
                if (cents < best.getOrDefault(item, new Way(Double.POSITIVE_INFINITY, "")).cents - 1e-6) {
                    best.put(item, new Way(cents, plain(recipe.get("type").getAsString())));
                    changed = true;
                }
            }
        }
    }

    private void offer(String item) {
        if (buy(item) < Double.POSITIVE_INFINITY) {
            best.putIfAbsent(item, new Way(buy(item), "shop"));
        }
    }

    // --- villagers

    private void readTrades() {
        files.forEach((name, file) -> {
            if (!name.startsWith("trade_set/") || name.contains("wandering")) {
                return;
            }
            String place = name.substring("trade_set/".length());
            JsonObject set = file.getAsJsonObject();
            amounts.put(place, set.get("amount").isJsonPrimitive() ? set.get("amount").getAsInt() : 2);
            for (String id : listed(set.get("trades"))) {
                JsonObject t = files.get("villager_trade/" + id).getAsJsonObject();
                JsonObject wants = t.getAsJsonObject("wants");
                JsonObject also = t.has("additional_wants") ? t.getAsJsonObject("additional_wants") : null;
                JsonObject gives = t.getAsJsonObject("gives");
                trades.add(new Trade(place.split("/")[0], id.substring(id.lastIndexOf('/') + 1), Integer.parseInt(place.replaceAll(".*level_", "")),
                    plain(wants.get("id").getAsString()), count(wants), also == null ? null : plain(also.get("id").getAsString()), also == null ? 0 : count(also),
                    plain(gives.get("id").getAsString()), count(gives), t.has("max_uses") ? t.get("max_uses").getAsInt() : 4,
                    t.has("reputation_discount") ? t.get("reputation_discount").getAsDouble() : 0, t.toString().contains("include_additional_cost_component")));
            }
        });
    }

    private static int count(JsonObject item) {
        return item.has("count") && item.get("count").isJsonPrimitive() ? item.get("count").getAsInt() : 1;
    }

    private List<String> listed(JsonElement trades) {
        List<String> all = new ArrayList<>();
        if (trades.isJsonArray()) {
            trades.getAsJsonArray().forEach(one -> all.addAll(listed(one)));
        } else {
            String name = plain(trades.getAsString());
            if (name.startsWith("#")) {
                all.addAll(listed(files.get("tags/villager_trade/" + name.substring(1)).getAsJsonObject().get("values")));
            } else {
                all.add(name);
            }
        }
        return all;
    }

    // --- piglins

    /** What the goods for one gold ingot bring in the shop on average, in cents. */
    double barter() {
        JsonArray entries = files.get("loot_table/gameplay/piglin_bartering").getAsJsonObject().getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries");
        double sum = 0;
        double weights = 0;
        for (JsonElement e : entries) {
            JsonObject entry = e.getAsJsonObject();
            double count = 1;
            if (entry.has("modifier") && entry.getAsJsonObject("modifier").has("count") && entry.getAsJsonObject("modifier").get("count").isJsonObject()) {
                JsonObject range = entry.getAsJsonObject("modifier").getAsJsonObject("count");
                count = (range.get("min").getAsDouble() + range.get("max").getAsDouble()) / 2;
            }
            String item = plain(entry.get("name").getAsString());
            item = item.equals("book") ? "enchanted_book" : item;
            weights += entry.get("weight").getAsDouble();
            sum += entry.get("weight").getAsDouble() * count * sell(item);
        }
        return sum / weights;
    }
}
