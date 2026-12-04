package fr.allan.zenclient.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.modules.AuctionFlipper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Auction prices per item and server, fed by the Auction Flipper and by any /ah page you open (AH Price Tracker), read
 * by the price tooltips, Item Value ESP, Spawner Profit and the Companion's price chart. Keeps the listings seen in the
 * last 48 hours (60 per item) for the current price and a low/average/count per day for the history, in
 * config/zenclient/prices/<server>.json. Keys are AuctionFlipper.key (item id, plus enchantments, potion, damage...).
 * Game thread only.
 */
public final class PriceBook {
    private static final long RECENT_MS = 48L * 3600_000L;
    private static final int KEEP = 60;
    private static String server = "";
    private static Map<String, List<double[]>> recent = new HashMap<>();
    private static Map<String, TreeMap<String, double[]>> days = new HashMap<>();
    private static final Set<String> seenListings = new HashSet<>();
    private static boolean dirty;
    private static long saved;

    private PriceBook() {
    }

    public static String key(ItemStack stack) {
        return AuctionFlipper.key(stack);
    }

    /** One listing's price for one item. {@code listing} tells repeats of the same listing apart (seller, slot...). */
    public static void record(String key, double unit, String listing) {
        if (!(unit > 0) || Double.isInfinite(unit)) {
            return;
        }
        load();
        if (listing != null && !seenListings.add(key + "|" + listing + "|" + unit)) {
            return;
        }
        long now = System.currentTimeMillis();
        List<double[]> list = recent.computeIfAbsent(key, k -> new ArrayList<>());
        list.add(new double[]{now, unit});
        list.removeIf(s -> now - s[0] > RECENT_MS);
        while (list.size() > KEEP) list.remove(0);
        double[] day = days.computeIfAbsent(key, k -> new TreeMap<>()).computeIfAbsent(LocalDate.now().toString(), d -> new double[]{unit, 0, 0});
        day[0] = Math.min(day[0], unit);
        day[1] += unit;
        day[2]++;
        dirty = true;
        if (seenListings.size() > 20000) seenListings.clear();
        if (now - saved > 60_000L) save();
    }

    /** Today's going price for one item: the lower quarter of the last 24 hours' listings (else of the last 48). NaN when unknown. */
    public static double price(String key) {
        load();
        List<double[]> list = recent.get(key);
        if (list == null || list.isEmpty()) {
            TreeMap<String, double[]> d = days.get(key);
            return d == null || d.isEmpty() ? Double.NaN : d.lastEntry().getValue()[0];
        }
        long now = System.currentTimeMillis();
        List<Double> units = new ArrayList<>();
        for (double[] s : list) if (now - s[0] <= 24L * 3600_000L) units.add(s[1]);
        if (units.isEmpty()) for (double[] s : list) units.add(s[1]);
        units.sort(Double::compare);
        return units.get(units.size() / 4);
    }

    public static double price(ItemStack stack) {
        return stack.isEmpty() ? Double.NaN : price(key(stack));
    }

    /** What a stack is worth: price × count, plus everything inside a shulker box or bundle. unknown[0] counts items without a price. */
    public static double value(ItemStack stack, int[] unknown) {
        if (stack.isEmpty()) return 0;
        double total = 0;
        double p = price(key(stack));
        if (Double.isNaN(p)) {
            // a full box is priced by what is in it; an unknown empty box or item counts as unknown
            ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
            if (contents == null || contents.nonEmptyStream().findAny().isEmpty()) unknown[0] += stack.getCount();
        } else {
            total += p * stack.getCount();
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents != null) {
            for (ItemStack inside : contents.nonEmptyItems()) total += value(inside, unknown);
        }
        return total;
    }

    /** Known item keys, most recently priced first. */
    public static List<String> keys() {
        load();
        List<String> out = new ArrayList<>(days.keySet());
        out.sort((a, b) -> days.get(b).lastKey().compareTo(days.get(a).lastKey()));
        return out;
    }

    /** Per day: date, low, average, listings seen. */
    public static JsonArray history(String key) {
        load();
        JsonArray out = new JsonArray();
        TreeMap<String, double[]> d = days.get(key);
        if (d != null) {
            for (Map.Entry<String, double[]> e : d.entrySet()) {
                JsonObject o = new JsonObject();
                o.addProperty("date", e.getKey());
                o.addProperty("low", e.getValue()[0]);
                o.addProperty("avg", e.getValue()[1] / Math.max(1, e.getValue()[2]));
                o.addProperty("count", (int)e.getValue()[2]);
                out.add(o);
            }
        }
        return out;
    }

    private static Path file(String s) {
        return Config.directory().resolve("prices").resolve(s.replaceAll("[^\\w.\\-]", "_") + ".json");
    }

    private static void load() {
        String now = WorldKey.current();
        if (now.equals(server)) return;
        if (dirty) save();
        server = now;
        recent = new HashMap<>();
        days = new HashMap<>();
        seenListings.clear();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file(now))).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("recent").entrySet()) {
                List<double[]> list = new ArrayList<>();
                for (JsonElement s : e.getValue().getAsJsonArray()) {
                    JsonArray a = s.getAsJsonArray();
                    list.add(new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble()});
                }
                recent.put(e.getKey(), list);
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("days").entrySet()) {
                TreeMap<String, double[]> d = new TreeMap<>();
                for (Map.Entry<String, JsonElement> day : e.getValue().getAsJsonObject().entrySet()) {
                    JsonArray a = day.getValue().getAsJsonArray();
                    d.put(day.getKey(), new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()});
                }
                days.put(e.getKey(), d);
            }
        } catch (IOException | RuntimeException ignored) {
        }
    }

    public static void save() {
        dirty = false;
        saved = System.currentTimeMillis();
        if (server.isEmpty()) return;
        JsonObject root = new JsonObject();
        JsonObject r = new JsonObject();
        long now = System.currentTimeMillis();
        for (Map.Entry<String, List<double[]>> e : recent.entrySet()) {
            JsonArray list = new JsonArray();
            for (double[] s : e.getValue()) {
                if (now - s[0] > RECENT_MS) continue;
                JsonArray a = new JsonArray();
                a.add((long)s[0]);
                a.add(s[1]);
                list.add(a);
            }
            if (!list.isEmpty()) r.add(e.getKey(), list);
        }
        JsonObject d = new JsonObject();
        for (Map.Entry<String, TreeMap<String, double[]>> e : days.entrySet()) {
            JsonObject per = new JsonObject();
            for (Map.Entry<String, double[]> day : e.getValue().entrySet()) {
                JsonArray a = new JsonArray();
                for (double v : day.getValue()) a.add(v);
                per.add(day.getKey(), a);
            }
            d.add(e.getKey(), per);
        }
        root.add("recent", r);
        root.add("days", d);
        try {
            Path f = file(server);
            Files.createDirectories(f.getParent());
            Files.writeString(f, root.toString());
        } catch (IOException ignored) {
        }
    }
}
