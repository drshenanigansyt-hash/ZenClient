package fr.allan.zenclient.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;

/**
 * The Auction Flipper's totals per server and per day (spent, earned, profit, flips, buys, best flip), kept in one JSON
 * file so they survive restarts. Plain Java and Gson, so it can be tested without the game. Days are local dates.
 */
public final class FlipHistory {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path file;
    private JsonObject root;

    public FlipHistory(Path file) {
        this.file = file;
    }

    private JsonObject root() {
        if (this.root == null) {
            try {
                this.root = JsonParser.parseString(Files.readString(this.file)).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                this.root = new JsonObject();
            }
        }
        return this.root;
    }

    private JsonObject day(String server, LocalDate date) {
        JsonObject servers = child(this.root(), "servers");
        JsonObject days = child(servers, server);
        return child(days, date.toString());
    }

    private static JsonObject child(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        if (e == null || !e.isJsonObject()) {
            JsonObject o = new JsonObject();
            parent.add(key, o);
            return o;
        }
        return e.getAsJsonObject();
    }

    private static double num(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0.0;
    }

    public void bought(String server, double cost) {
        this.bought(server, cost, LocalDate.now());
    }

    void bought(String server, double cost, LocalDate date) {
        JsonObject d = this.day(server, date);
        d.addProperty("spent", num(d, "spent") + cost);
        d.addProperty("buys", (int)num(d, "buys") + 1);
        this.save();
    }

    /** A sale or a delivery of items it bought for {@code cost}. */
    public void sold(String server, String item, int count, double got, double cost) {
        this.sold(server, item, count, got, cost, LocalDate.now());
    }

    void sold(String server, String item, int count, double got, double cost, LocalDate date) {
        JsonObject d = this.day(server, date);
        double gain = got - cost;
        d.addProperty("earned", num(d, "earned") + got);
        d.addProperty("profit", num(d, "profit") + gain);
        d.addProperty("flips", (int)num(d, "flips") + 1);
        if (!d.has("best") || gain > num(d.getAsJsonObject("best"), "profit")) {
            JsonObject best = new JsonObject();
            best.addProperty("item", item);
            best.addProperty("count", count);
            best.addProperty("profit", gain);
            d.add("best", best);
        }
        this.save();
    }

    /** The last {@code n} days, oldest first, with empty days filled in, plus totals for today, 7 days, 30 days and all time. */
    public JsonObject summary(String server, int n) {
        return this.summary(server, n, LocalDate.now());
    }

    JsonObject summary(String server, int n, LocalDate today) {
        JsonObject servers = this.root().has("servers") && this.root().get("servers").isJsonObject() ? this.root().getAsJsonObject("servers") : new JsonObject();
        JsonObject days = servers.has(server) && servers.get(server).isJsonObject() ? servers.getAsJsonObject(server) : new JsonObject();
        JsonArray list = new JsonArray();
        double week = 0.0;
        double month = 0.0;
        for (int i = n - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            JsonObject d = days.has(date.toString()) && days.get(date.toString()).isJsonObject() ? days.getAsJsonObject(date.toString()) : new JsonObject();
            JsonObject o = new JsonObject();
            o.addProperty("date", date.toString());
            for (String k : new String[]{"spent", "earned", "profit"}) {
                o.addProperty(k, num(d, k));
            }
            o.addProperty("flips", (int)num(d, "flips"));
            o.addProperty("buys", (int)num(d, "buys"));
            if (d.has("best")) {
                o.add("best", d.get("best").deepCopy());
            }
            list.add(o);
            if (i < 7) {
                week += num(d, "profit");
            }
            if (i < 30) {
                month += num(d, "profit");
            }
        }
        double all = 0.0;
        int allFlips = 0;
        for (var e : days.entrySet()) {
            if (e.getValue().isJsonObject()) {
                all += num(e.getValue().getAsJsonObject(), "profit");
                allFlips += (int)num(e.getValue().getAsJsonObject(), "flips");
            }
        }
        JsonObject out = new JsonObject();
        out.add("days", list);
        JsonObject today0 = list.isEmpty() ? new JsonObject() : list.get(list.size() - 1).getAsJsonObject();
        out.addProperty("today", num(today0, "profit"));
        out.addProperty("week", week);
        out.addProperty("month", month);
        out.addProperty("allTime", all);
        out.addProperty("allFlips", allFlips);
        return out;
    }

    private void save() {
        try {
            Files.createDirectories(this.file.getParent());
            Path temp = this.file.resolveSibling(this.file.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(this.root()));
            Files.move(temp, this.file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
    }
}
