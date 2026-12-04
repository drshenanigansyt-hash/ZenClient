package fr.allan.zenclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class Profiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String CODE_PREFIX = "ZEN1:";

    private Profiles() {
    }

    public static Path directory() {
        return Config.directory().resolve("profiles");
    }

    private static Path file(String name) {
        return directory().resolve(name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".json");
    }

    private static void writeDefaults() {
        defaultProfile(
            "PvP",
            List.of("Player ESP", "Tracers", "Trajectories", "Armor HUD", "Pearl Tracker", "Radar"),
            List.of("Block Search", "X-Ray", "Cave Finder", "Light Overlay", "Item ESP", "Schematic Builder", "New Chunks")
        );
        defaultProfile(
            "Minage",
            List.of("Block Search", "Cave Finder", "Fullbright", "Item ESP"),
            List.of("Player ESP", "Trajectories", "Pearl Tracker", "Schematic Builder", "New Chunks", "X-Ray")
        );
        defaultProfile(
            "Construction", List.of("Schematic Builder", "Fullbright"), List.of("Block Search", "X-Ray", "Cave Finder", "Item ESP", "Entity ESP", "Tracers")
        );
        defaultProfile(
            "Exploration",
            List.of("Stash Finder", "Storage ESP", "New Chunks", "Logout Spots", "Chest Memory", "Radar"),
            List.of("Block Search", "X-Ray", "Schematic Builder", "Light Overlay")
        );
    }

    private static void defaultProfile(String name, List<String> enable, List<String> disable) {
        JsonObject root = new JsonObject();
        JsonArray on = new JsonArray();
        enable.forEach(on::add);
        JsonArray off = new JsonArray();
        disable.forEach(off::add);
        root.add("enable", on);
        root.add("disable", off);
        write(name, root);
    }

    private static void write(String name, JsonObject root) {
        try {
            Files.createDirectories(directory());

            try (Writer w = Files.newBufferedWriter(file(name))) {
                GSON.toJson(root, w);
            }
        } catch (IOException var7) {
        }
    }

    static Path fileFor(String name) {
        return file(name);
    }

    static void writeRaw(String name, JsonObject root) {
        write(name, root);
    }

    private static boolean kitsChecked;

    public static List<String> names() {
        if (!Files.isDirectory(directory())) {
            writeDefaults();
        }
        if (!kitsChecked) {
            kitsChecked = true;
            KitConfigs.ensure(directory());
        }

        List<String> names = new ArrayList<>();

        try (Stream<Path> files = Files.list(directory())) {
            files.filter(f -> f.toString().endsWith(".json")).sorted().forEach(f -> names.add(f.getFileName().toString().replace(".json", "")));
        } catch (IOException var6) {
        }

        return names;
    }

    public static void saveCurrent(String name) {
        JsonObject root = new JsonObject();
        root.add("modules", Config.snapshot());
        write(name, root);
    }

    public static void delete(String name) {
        try {
            Files.deleteIfExists(file(name));
        } catch (IOException var2) {
        }
    }

    public static boolean load(String name) {
        try (Reader r = Files.newBufferedReader(file(name))) {
            apply(JsonParser.parseReader(r).getAsJsonObject());
            return true;
        } catch (RuntimeException | IOException var6) {
            return false;
        }
    }

    private static void apply(JsonObject root) {
        if (root.has("modules")) {
            Config.applySnapshot(root.getAsJsonObject("modules"));
        }

        for (String key : new String[]{"enable", "disable"}) {
            if (root.has(key)) {
                for (JsonElement e : root.getAsJsonArray(key)) {
                    for (Module m : Modules.ALL) {
                        if (m.name.equals(e.getAsString())) {
                            m.setActive(key.equals("enable"));
                        }
                    }
                }
            }
        }

        Config.save();
    }

    public static String shareCode() {
        JsonObject root = new JsonObject();
        root.add("modules", Config.snapshot());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException var7) {
            return "";
        }

        return "ZEN1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    public static boolean applyShareCode(String code) {
        String text = code == null ? "" : code.trim();
        if (!text.startsWith("ZEN1:")) {
            return false;
        }

        try (Reader r = new InputStreamReader(
                new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(text.substring("ZEN1:".length())))), StandardCharsets.UTF_8
            )) {
            apply(JsonParser.parseReader(r).getAsJsonObject());
            return true;
        } catch (RuntimeException | IOException var7) {
            return false;
        }
    }
}
