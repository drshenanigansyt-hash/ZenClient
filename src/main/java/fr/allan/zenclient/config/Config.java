package fr.allan.zenclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.gui.ClickGuiScreen;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static String lastServerName = "";
    public static String lastServerIp = "";
    public static String seenChangelog = "";
    public static final Map<String, List<String>> moduleOrder = new LinkedHashMap<>();
    public static boolean listView;
    public static boolean tutorialDone;
    public static int snakeBest;

    private Config() {
    }

    public static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve("zenclient");
    }

    private static Path file() {
        return directory().resolve("config.json");
    }

    public static void load() {
        JsonObject root = new JsonObject();
        if (Files.exists(file())) {
            try (Reader r = Files.newBufferedReader(file())) {
                root = JsonParser.parseReader(r).getAsJsonObject();
            } catch (RuntimeException | IOException var8) {
                root = new JsonObject();
            }
        }

        if (root.has("language")) {
            Lang.set(root.get("language").getAsString().equalsIgnoreCase("fr") ? Lang.Language.FRENCH : Lang.Language.ENGLISH);
        } else {
            Lang.autoDetectPending = true;
        }

        Safety.set(!root.has("safeguards") || root.get("safeguards").getAsBoolean());
        int version = root.has("version") ? root.get("version").getAsInt() : 1;
        lastServerName = root.has("lastServerName") ? root.get("lastServerName").getAsString() : "";
        lastServerIp = root.has("lastServerIp") ? root.get("lastServerIp").getAsString() : "";
        seenChangelog = root.has("seenChangelog") ? root.get("seenChangelog").getAsString() : "";
        listView = root.has("listView") && root.get("listView").getAsBoolean();
        tutorialDone = root.has("tutorialDone") && root.get("tutorialDone").getAsBoolean();
        snakeBest = root.has("snakeBest") ? root.get("snakeBest").getAsInt() : 0;
        HudLayout.load(root.has("hud") ? root.getAsJsonObject("hud") : new JsonObject());
        moduleOrder.clear();
        if (root.has("order")) {
            for (Entry<String, JsonElement> e : root.getAsJsonObject("order").entrySet()) {
                List<String> names = new ArrayList<>();
                e.getValue().getAsJsonArray().forEach(n -> names.add(n.getAsString()));
                moduleOrder.put(e.getKey(), names);
            }
        }

        ThemeManager.load(version >= 4 && root.has("theme") ? root.get("theme").getAsString() : "glacier");
        if (!root.has("glacierShown")) {
            // V119: switch everyone to the new menu look once; THEME still cycles back to the old ones
            ThemeManager.select("glacier");
        }
        // the V120+ menu has its own size (Settings > Menu size); the old menu's "guiScale" (often shrunk a lot) is ignored
        ClickGuiScreen.scale = root.has("menuSize") ? Math.max(0.8F, Math.min(1.6F, root.get("menuSize").getAsFloat())) : 1.0F;
        try {
            ClickGuiScreen.style = root.has("uiStyle") ? fr.allan.zenclient.gui.UiStyle.valueOf(root.get("uiStyle").getAsString()) : fr.allan.zenclient.gui.UiStyle.ZEN;
        } catch (IllegalArgumentException e) {
            ClickGuiScreen.style = fr.allan.zenclient.gui.UiStyle.ZEN;
        }

        JsonObject modules = root.has("modules") ? root.getAsJsonObject("modules") : new JsonObject();

        for (Module m : Modules.ALL) {
            if (modules.has(m.name)) {
                JsonObject o = modules.getAsJsonObject(m.name);
                if (o.has("key") && (version >= 2 || o.get("key").getAsInt() >= 0)) {
                    m.keybind = o.get("key").getAsInt();
                }

                m.keyMods = o.has("keyMods") ? o.get("keyMods").getAsInt() : 0;
                m.favorite = o.has("favorite") && o.get("favorite").getAsBoolean();
                loadSettings(m, o);
                if (m.restoresOnLoad() && o.has("enabled") && (version >= 3 || !m.startsEnabled)) {
                    m.setActive(o.get("enabled").getAsBoolean());
                }
            }
        }
    }

    private static void loadSettings(Module m, JsonObject o) {
        if (o.has("settings")) {
            JsonObject s = o.getAsJsonObject("settings");

            for (Setting<?> setting : m.settings) {
                if (setting.persistent() && s.has(setting.name)) {
                    try {
                        setting.load(s.get(setting.name));
                    } catch (RuntimeException var6) {
                    }
                }
            }
        }
    }

    public static JsonObject snapshot() {
        JsonObject modules = new JsonObject();

        for (Module m : Modules.ALL) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.isActive());
            JsonObject s = new JsonObject();

            for (Setting<?> setting : m.settings) {
                if (setting.persistent()) {
                    s.add(setting.name, setting.save());
                }
            }

            o.add("settings", s);
            modules.add(m.name, o);
        }

        return modules;
    }

    public static void applySnapshot(JsonObject modules) {
        for (Module m : Modules.ALL) {
            if (modules.has(m.name)) {
                JsonObject o = modules.getAsJsonObject(m.name);
                loadSettings(m, o);
                if (o.has("enabled")) {
                    m.setActive(o.get("enabled").getAsBoolean());
                }
            }
        }
    }

    public static void save() {
        if (fr.allan.zenclient.late.LateBoot.isDetached()) {
            return;
        }

        JsonObject root = new JsonObject();
        root.addProperty("version", 5);
        root.addProperty("theme", ThemeManager.current().name);
        root.addProperty("menuSize", ClickGuiScreen.scale);
        root.addProperty("uiStyle", ClickGuiScreen.style.name());
        root.addProperty("language", Lang.current().code.toLowerCase());
        root.addProperty("lastServerName", lastServerName);
        root.addProperty("lastServerIp", lastServerIp);
        root.addProperty("seenChangelog", seenChangelog);
        root.addProperty("listView", listView);
        root.addProperty("tutorialDone", tutorialDone);
        root.addProperty("glacierShown", true);
        root.addProperty("snakeBest", snakeBest);
        root.addProperty("safeguards", Safety.isOn());
        root.add("hud", HudLayout.save());
        JsonObject order = new JsonObject();
        moduleOrder.forEach((category, names) -> {
            JsonArray array = new JsonArray();
            names.forEach(array::add);
            order.add(category, array);
        });
        root.add("order", order);
        JsonObject modules = snapshot();

        for (Module m : Modules.ALL) {
            JsonObject o = modules.getAsJsonObject(m.name);
            o.addProperty("key", m.keybind);
            o.addProperty("keyMods", m.keyMods);
            o.addProperty("favorite", m.favorite);
        }

        root.add("modules", modules);

        try {
            Files.createDirectories(directory());

            try (Writer w = Files.newBufferedWriter(file())) {
                GSON.toJson(root, w);
            }
        } catch (IOException var8) {
        }
    }
}
