package fr.allan.zenclient.module.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.CompanionServer;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * Serves the companion window: a dashboard page and a JSON API on 127.0.0.1, read and changed on the game thread.
 * The port and the session token are written to config/zenclient/companion.json for the launcher next to the jars.
 */
public class Companion extends Module {
    private static final int COLOR = 0xFF7C5CFF;
    private final Setting.Number port = this.add(
        new Setting.Number("Port", "Local port the companion window connects to (it tries the next ones if this one is taken)", 47621.0, 1025.0, 65000.0)
    );
    private final Setting.Bool control = this.add(
        new Setting.Bool("Allow control", "Let the window switch modules and change settings (off: it only shows things)", true)
    );
    private final Setting.Action open = this.add(new Setting.Action("Open window", "Open the companion window next to the game", this::openWindow));
    private CompanionServer server;
    private String token;
    private byte[] page;
    private boolean hooked;

    public Companion() {
        super(
            "Companion",
            "Runs a dashboard window next to the game: Auction Flipper live, every module and setting, and a map of stashes, Seed Diff finds and waypoints.",
            Category.UTILITY
        );
    }

    @Override
    public void onEnable() {
        if (!fr.allan.zenclient.util.CompanionBridge.desiredOn()) { this.setActive(false); return; }
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        this.token = HexFormat.of().formatHex(bytes);
        try {
            this.server = CompanionServer.start(((Double)this.port.get()).intValue(), this.token, this::handle);
            JsonObject info = new JsonObject();
            info.addProperty("port", this.server.port());
            info.addProperty("token", this.token);
            info.addProperty("url", this.url());
            Files.createDirectories(this.infoFile().getParent());
            Files.writeString(this.infoFile(), info.toString());
            if (!this.hooked) {
                // the launcher should not find a key for a game that has closed
                this.hooked = true;
                Path file = this.infoFile();
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        Files.deleteIfExists(file);
                    } catch (IOException ignored) {
                    }
                }, "ZenClient companion cleanup"));
            }
        } catch (IOException e) {
            this.say(Lang.f("Couldn't start the companion server: %s", e.getMessage()));
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        if (this.server != null) {
            this.server.close();
            this.server = null;
        }
        try {
            Files.deleteIfExists(this.infoFile());
        } catch (IOException ignored) {
        }
    }

    @Override
    public String info() {
        return this.server == null ? "" : Integer.toString(this.server.port());
    }

    private Path infoFile() {
        return Config.directory().resolve("companion.json");
    }

    private String url() {
        return "http://127.0.0.1:" + this.server.port() + "/#" + this.token;
    }

    /** Opens the page as its own window (Edge or Chrome app mode), or in the default browser if neither is there. */
    private void openWindow() {
        if (this.server == null) {
            this.setActive(true);
            if (this.server == null) {
                return;
            }
        }
        String url = this.url();
        String[] browsers = {
            System.getenv("ProgramFiles(x86)") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("LOCALAPPDATA") + "\\Google\\Chrome\\Application\\chrome.exe"
        };
        for (String browser : browsers) {
            if (Files.isRegularFile(Path.of(browser))) {
                try {
                    new ProcessBuilder(browser, "--app=" + url, "--window-size=1180,800").start();
                    return;
                } catch (IOException ignored) {
                }
            }
        }
        Util.getPlatform().openUri(url);
    }

    // ---- requests ----

    /** AH Price Tracker's chart: the known items (most recent first) and one item's price now and per day. */
    private JsonElement prices(String item) {
        JsonObject o = new JsonObject();
        com.google.gson.JsonArray keys = new com.google.gson.JsonArray();
        for (String k : fr.allan.zenclient.util.PriceBook.keys()) keys.add(k);
        o.add("items", keys);
        String pick = item.isEmpty() && !keys.isEmpty() ? keys.get(0).getAsString() : item;
        o.addProperty("item", pick);
        double now = fr.allan.zenclient.util.PriceBook.price(pick);
        if (!Double.isNaN(now)) o.addProperty("price", now);
        o.add("history", fr.allan.zenclient.util.PriceBook.history(pick));
        return o;
    }

    private CompanionServer.Response handle(CompanionServer.Request r) throws Exception {
        if (r.method().equals("GET") && (r.path().equals("/") || r.path().equals("/index.html"))) {
            return CompanionServer.Response.html(this.page());
        }
        if (!r.path().startsWith("/api/")) {
            return CompanionServer.Response.error(404, "not found");
        }
        boolean write = r.method().equals("POST");
        if (write && !(Boolean)this.control.get()) {
            return CompanionServer.Response.error(403, Lang.t("Allow control is off in the Companion module"));
        }
        JsonObject body = write && !r.body().isBlank() ? JsonParser.parseString(r.body()).getAsJsonObject() : new JsonObject();
        Supplier<JsonElement> work = switch (r.method() + " " + r.path()) {
            case "GET /api/state" -> this::state;
            case "GET /api/modules" -> this::modules;
            case "GET /api/map" -> this::map;
            case "GET /api/prices" -> () -> this.prices(r.query().getOrDefault("item", ""));
            case "POST /api/toggle" -> () -> this.toggle(body);
            case "POST /api/setting" -> () -> this.setting(body);
            default -> null;
        };
        if (work == null) {
            return CompanionServer.Response.error(404, "not found");
        }
        try {
            return CompanionServer.Response.json(MC.submit(work).get(3L, TimeUnit.SECONDS).toString());
        } catch (ExecutionException e) {
            return CompanionServer.Response.error(400, String.valueOf(e.getCause().getMessage()));
        } catch (TimeoutException e) {
            return CompanionServer.Response.error(503, "the game is busy");
        }
    }

    private byte[] page() throws IOException {
        if (this.page == null) {
            try (InputStream in = Companion.class.getResourceAsStream("/assets/zenclient/companion/index.html")) {
                if (in == null) {
                    throw new IOException("companion page missing from the jar");
                }
                this.page = in.readAllBytes();
            }
        }
        return this.page;
    }

    private JsonElement state() {
        JsonObject o = new JsonObject();
        o.addProperty("version", FabricLoader.getInstance().getModContainer("zenclient").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
        o.addProperty("language", Lang.current().code.toLowerCase(Locale.ROOT));
        o.addProperty("control", (Boolean)this.control.get());
        Theme theme = ThemeManager.current();
        o.addProperty("accent", hex(theme.accent));
        o.addProperty("accent2", hex(theme.accent2));
        LocalPlayer p = MC.player;
        if (p != null && MC.level != null) {
            JsonObject pl = new JsonObject();
            pl.addProperty("name", p.getName().getString());
            pl.addProperty("x", Math.round(p.getX() * 10.0) / 10.0);
            pl.addProperty("y", Math.round(p.getY() * 10.0) / 10.0);
            pl.addProperty("z", Math.round(p.getZ() * 10.0) / 10.0);
            pl.addProperty("yaw", p.getYRot());
            pl.addProperty("dimension", MC.level.dimension().identifier().toString());
            pl.addProperty("health", p.getHealth());
            pl.addProperty("maxHealth", p.getMaxHealth());
            pl.addProperty("food", p.getFoodData().getFoodLevel());
            ServerData server = MC.getCurrentServer();
            pl.addProperty("server", server == null ? Lang.t("Singleplayer") : server.ip);
            o.add("player", pl);
        } else {
            o.add("player", JsonNull.INSTANCE);
        }
        JsonArray active = new JsonArray();
        for (Module m : Modules.ALL) {
            if (m.isActive()) {
                JsonObject a = new JsonObject();
                a.addProperty("name", m.name);
                a.addProperty("label", Lang.t(m.name));
                a.addProperty("info", m.info());
                active.add(a);
            }
        }
        o.add("active", active);
        o.add("flipper", Modules.auctionFlipper.status());
        return o;
    }

    private JsonElement modules() {
        JsonArray out = new JsonArray();
        for (Module m : Modules.ALL) {
            out.add(describe(m));
        }
        return out;
    }

    private static JsonObject describe(Module m) {
        JsonObject j = new JsonObject();
        j.addProperty("name", m.name);
        j.addProperty("label", Lang.t(m.name));
        j.addProperty("category", m.category.name());
        j.addProperty("categoryLabel", Lang.t(m.category.title));
        j.addProperty("description", Lang.t(m.description));
        j.addProperty("active", m.isActive());
        j.addProperty("info", m.info());
        JsonArray settings = new JsonArray();
        for (Setting<?> s : m.settings) {
            JsonObject o = new JsonObject();
            o.addProperty("name", s.name);
            o.addProperty("label", Lang.t(s.name));
            o.addProperty("description", Lang.t(s.description));
            o.addProperty("display", s.display());
            o.add("value", s.save());
            if (s instanceof Setting.Bool) {
                o.addProperty("type", "bool");
            } else if (s instanceof Setting.Number n) {
                o.addProperty("type", "number");
                o.addProperty("min", n.min);
                o.addProperty("max", n.max);
            } else if (s instanceof Setting.Choice<?> c) {
                o.addProperty("type", "choice");
                JsonArray options = new JsonArray();
                for (Enum<?> e : c.get().getDeclaringClass().getEnumConstants()) {
                    JsonObject option = new JsonObject();
                    option.addProperty("id", e.name());
                    option.addProperty("label", Lang.t(e.toString()));
                    options.add(option);
                }
                o.add("options", options);
            } else if (s instanceof Setting.Text) {
                o.addProperty("type", "text");
            } else if (s instanceof Setting.Color) {
                o.addProperty("type", "color");
            } else if (s instanceof Setting.BlockList) {
                o.addProperty("type", "list");
            } else if (s instanceof Setting.Action) {
                o.addProperty("type", "action");
            } else {
                o.addProperty("type", "other");
            }
            settings.add(o);
        }
        j.add("settings", settings);
        return j;
    }

    private static Module module(JsonObject body) {
        String name = body.has("module") ? body.get("module").getAsString() : "";
        for (Module m : Modules.ALL) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        throw new IllegalArgumentException("no module " + name);
    }

    private JsonElement toggle(JsonObject body) {
        Module m = module(body);
        if (m == this) {
            throw new IllegalArgumentException(Lang.t("Switch the Companion off in the game, not from its own window"));
        }
        m.toggle();
        Config.save();
        return describe(m);
    }

    private JsonElement setting(JsonObject body) {
        Module m = module(body);
        String name = body.has("setting") ? body.get("setting").getAsString() : "";
        for (Setting<?> s : m.settings) {
            if (s.name.equals(name)) {
                if (s instanceof Setting.Action a) {
                    a.run();
                } else {
                    // a new Port is used the next time the Companion starts
                    s.load(body.get("value"));
                }
                Config.save();
                return describe(m);
            }
        }
        throw new IllegalArgumentException("no setting " + name);
    }

    private JsonElement map() {
        JsonObject o = new JsonObject();
        String dimension = MC.level == null ? "" : MC.level.dimension().identifier().toString();
        o.addProperty("dimension", dimension);
        JsonArray stashes = new JsonArray();
        if (!dimension.isEmpty() && Modules.stashFinder != null) {
            for (StashFinder.Stash s : Modules.stashFinder.sorted(dimension)) {
                JsonObject j = new JsonObject();
                j.addProperty("x", s.centerX());
                j.addProperty("y", s.centerY());
                j.addProperty("z", s.centerZ());
                j.addProperty("total", s.total);
                j.addProperty("summary", s.summary());
                stashes.add(j);
            }
        }
        o.add("stashes", stashes);
        JsonArray waypoints = new JsonArray();
        if (!dimension.isEmpty() && Modules.waypoints != null) {
            for (Waypoints.Waypoint w : Modules.waypoints.all()) {
                if (w.visible && w.dimension.equals(dimension)) {
                    JsonObject j = new JsonObject();
                    j.addProperty("name", w.name);
                    j.addProperty("x", Math.round(w.x));
                    j.addProperty("y", Math.round(w.y));
                    j.addProperty("z", Math.round(w.z));
                    j.addProperty("color", hex(w.color));
                    waypoints.add(j);
                }
            }
        }
        o.add("waypoints", waypoints);
        o.add("seedDiff", Modules.seedDiff == null ? new JsonArray() : Modules.seedDiff.foundChunks(dimension));
        return o;
    }

    private static String hex(int argb) {
        return String.format("#%06x", argb & 0xFFFFFF);
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Companion] " + text), false);
        } else if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Companion", text, COLOR);
        }
    }
}
