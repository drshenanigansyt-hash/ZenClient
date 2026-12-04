package fr.allan.zenclient.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.fun.Achievements;
import java.awt.Color;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class ThemeManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Theme> THEMES = new ArrayList<>();
    private static Theme current = new Theme();

    private ThemeManager() {
    }

    public static Theme current() {
        if ("rgb".equals(current.name)) {
            float hue = (float)(System.currentTimeMillis() % 6000L) / 6000.0F;
            current.accent = 0xFF000000 | Color.HSBtoRGB(hue, 0.85F, 1.0F) & 16777215;
            current.accent2 = 0xFF000000 | Color.HSBtoRGB(hue + 0.33F, 0.85F, 1.0F) & 16777215;
            current.hover = 570425344 | current.accent & 16777215;
        }

        return current;
    }

    public static Path directory() {
        return Config.directory().resolve("themes");
    }

    public static void load(String selected) {
        THEMES.clear();
        Path dir = directory();

        try {
            Files.createDirectories(dir);
            writeDefault(dir, "zenith", new Theme());
            Theme midnight = new Theme();
            midnight.name = "midnight";
            midnight.panel = -267710694;
            midnight.header = -15589318;
            midnight.settingBg = -15787984;
            midnight.track = -14996403;
            midnight.border = -14335893;
            midnight.accent = -12798721;
            midnight.textDim = -8416331;
            writeDefault(dir, "midnight", midnight);
            Theme light = new Theme();
            light.name = "light";
            light.dim = 1728053247;
            light.panel = -252382470;
            light.header = -2304272;
            light.headerText = -15001808;
            light.text = -15001808;
            light.textDim = -9738608;
            light.hover = 570425344;
            light.settingBg = -1580043;
            light.track = -3159578;
            light.border = -4607270;
            writeDefault(dir, "light", light);
            Theme neon = new Theme();
            neon.name = "neon";
            neon.dim = 402653184;
            neon.panel = -435548652;
            neon.header = -15787482;
            neon.headerText = -1508353;
            neon.text = -3544846;
            neon.textDim = -10584692;
            neon.accent = -16718337;
            neon.accent2 = -53609;
            neon.hover = 570484223;
            neon.settingBg = -15985635;
            neon.track = -14996936;
            neon.border = -15644582;
            writeDefault(dir, "neon", neon);
            Theme cyber = new Theme();
            cyber.name = "cyber";
            cyber.dim = 402653184;
            cyber.panel = -435482614;
            cyber.header = -15590384;
            cyber.headerText = -1048600;
            cyber.text = -3282748;
            cyber.textDim = -10059682;
            cyber.accent = -12976364;
            cyber.accent2 = -6656;
            cyber.hover = 574226196;
            cyber.settingBg = -15919861;
            cyber.track = -14865383;
            cyber.border = -14722543;
            writeDefault(dir, "cyber", cyber);
            Theme rgb = new Theme();
            rgb.name = "rgb";
            rgb.copyFrom(neon);
            rgb.name = "rgb";
            writeDefault(dir, "rgb", rgb);
            writeDefault(dir, "glacier", glacier());

            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                    try (Reader r = Files.newBufferedReader(p)) {
                        JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                        String file = p.getFileName().toString().replace(".json", "");
                        THEMES.add(Theme.fromJson(file, o));
                    } catch (RuntimeException var16) {
                    }
                }
            }
        } catch (IOException var18) {
        }

        if (THEMES.isEmpty()) {
            THEMES.add(new Theme());
        }

        current = THEMES.stream().filter(t -> t.name.equals(selected)).findFirst().orElse(THEMES.get(0));
    }

    /** Navy glass with an electric blue accent: the V119 menu look. */
    public static Theme glacier() {
        Theme t = new Theme();
        t.name = "glacier";
        t.dim = 0x8C04060E;
        t.panel = 0xF0090B18;
        t.header = 0xF00D1022;
        t.headerText = 0xFFFFFFFF;
        t.text = 0xFFC9CFE6;
        t.textDim = 0xFF8F98BD;
        t.accent = 0xFF3DBBFF;
        t.accent2 = 0xFF8FDCFF;
        t.hover = 0x14FFFFFF;
        t.settingBg = 0xF20F1326;
        t.track = 0xFF1D2343;
        t.border = 0xFF1B2142;
        return t;
    }

    public static void select(String name) {
        THEMES.stream().filter(t -> t.name.equals(name)).findFirst().ifPresent(t -> current = t);
    }

    public static void saveCurrent() {
        try {
            Files.createDirectories(directory());

            try (Writer w = Files.newBufferedWriter(directory().resolve(fileName(current.name) + ".json"))) {
                GSON.toJson(current.toJson(), w);
            }
        } catch (IOException var5) {
        }
    }

    public static void resetCurrent() {
        Path file = directory().resolve(fileName(current.name) + ".json");
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                current.copyFrom(Theme.fromJson(current.name, JsonParser.parseReader(r).getAsJsonObject()));
            } catch (RuntimeException | IOException var6) {
            }
        }
    }

    public static void createCopy(String name) {
        String clean = name.trim();
        if (!clean.isEmpty()) {
            Theme copy = new Theme();
            copy.copyFrom(current);
            copy.name = clean;
            THEMES.removeIf(t -> t.name.equalsIgnoreCase(clean));
            THEMES.add(copy);
            current = copy;
            saveCurrent();
            Config.save();
        }
    }

    private static String fileName(String themeName) {
        return themeName.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    public static void cycle() {
        current = THEMES.get((THEMES.indexOf(current) + 1) % THEMES.size());
        Config.save();
        Achievements.unlock(Achievements.CUSTOMIZER);
    }

    public static void unlockKonami() {
        Theme konami = new Theme();
        konami.name = "konami";
        konami.dim = 805306368;
        konami.panel = -267122164;
        konami.header = -14020588;
        konami.headerText = -2858;
        konami.text = -860480;
        konami.textDim = -6652054;
        konami.accent = -14275;
        konami.accent2 = -49810;
        konami.hover = 587188285;
        konami.settingBg = -14807278;
        konami.track = -12968414;
        konami.border = -9749986;
        THEMES.removeIf(t -> t.name.equals("konami"));
        THEMES.add(konami);
        current = konami;
        saveCurrent();
        Config.save();
    }

    private static void writeDefault(Path dir, String file, Theme theme) throws IOException {
        Path p = dir.resolve(file + ".json");
        if (!Files.exists(p)) {
            try (Writer w = Files.newBufferedWriter(p)) {
                GSON.toJson(theme.toJson(), w);
            }
        }
    }
}
