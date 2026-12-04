package fr.allan.zenclient.fun;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.AchievementToast;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;

public final class Achievements {
    public static final Achievements.Achievement HELLO = new Achievements.Achievement("hello", "Hello there", "Open the ZenClient menu", 'Z');
    public static final Achievements.Achievement CUSTOMIZER = new Achievements.Achievement("customizer", "Customizer", "Change the menu theme", '*');
    public static final Achievements.Achievement PHOTOGRAPHER = new Achievements.Achievement("photographer", "Photographer", "Take a photo in photo mode", 'P');
    public static final Achievements.Achievement REWIND = new Achievements.Achievement("rewind", "Rewind", "Watch a replay of yourself", 'R');
    public static final Achievements.Achievement GLOBETROTTER = new Achievements.Achievement("globetrotter", "Globetrotter", "Travel 10 km in one session", 'G');
    public static final Achievements.Achievement SKY_HIGH = new Achievements.Achievement("sky_high", "Sky high", "Go above Y 320", '^');
    public static final Achievements.Achievement BEDROCK = new Achievements.Achievement("bedrock", "Rock bottom", "Go below Y -60", 'v');
    public static final Achievements.Achievement SPEED = new Achievements.Achievement("speed", "Speed demon", "Move faster than 20 blocks per second", '>');
    public static final Achievements.Achievement NIGHT_OWL = new Achievements.Achievement(
        "night_owl", "Night owl", "Play between midnight and 4 in the morning", 'N'
    );
    public static final Achievements.Achievement MARATHON = new Achievements.Achievement("marathon", "Marathon", "Play 2 hours in one session", 'M');
    public static final Achievements.Achievement HUNTER = new Achievements.Achievement("hunter", "Hunter", "Defeat 50 creatures in one session", 'H');
    public static final Achievements.Achievement MINER = new Achievements.Achievement("miner", "Miner", "Break 500 blocks in one session", 'B');
    public static final Achievements.Achievement BUILDER = new Achievements.Achievement("builder", "Builder", "Place 500 blocks in one session", '#');
    public static final Achievements.Achievement PHOENIX = new Achievements.Achievement("phoenix", "Phoenix", "Die and come back", '+');
    public static final Achievements.Achievement GHOST = new Achievements.Achievement("ghost", "Ghost", "Leave your body with Freecam", 'F');
    public static final Achievements.Achievement KONAMI = new Achievements.Achievement("konami", "Up up down down", "Find the secret code", 'K');
    public static final Achievements.Achievement SNAKE = new Achievements.Achievement("snake", "Snake charmer", "Score 20 in the hidden game", 'S');
    public static final Achievements.Achievement CARTOGRAPHER = new Achievements.Achievement(
        "cartographer", "Cartographer", "Explore 1000 chunks of one world", 'C'
    );
    public static final List<Achievements.Achievement> ALL = List.of(
        HELLO,
        CUSTOMIZER,
        PHOTOGRAPHER,
        REWIND,
        GLOBETROTTER,
        SKY_HIGH,
        BEDROCK,
        SPEED,
        NIGHT_OWL,
        MARATHON,
        HUNTER,
        MINER,
        BUILDER,
        PHOENIX,
        GHOST,
        KONAMI,
        SNAKE,
        CARTOGRAPHER
    );
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> UNLOCKED = new LinkedHashSet<>();
    private static boolean loaded;

    private Achievements() {
    }

    private static Path file() {
        return Config.directory().resolve("achievements.json");
    }

    private static void load() {
        if (!loaded) {
            loaded = true;
            Path p = file();
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    for (JsonElement e : JsonParser.parseReader(r).getAsJsonArray()) {
                        UNLOCKED.add(e.getAsString());
                    }
                } catch (RuntimeException | IOException var6) {
                }
            }
        }
    }

    private static void save() {
        JsonArray a = new JsonArray();
        UNLOCKED.forEach(a::add);

        try {
            Files.createDirectories(file().getParent());

            try (Writer w = Files.newBufferedWriter(file())) {
                GSON.toJson(a, w);
            }
        } catch (IOException var6) {
        }
    }

    public static boolean has(Achievements.Achievement a) {
        load();
        return UNLOCKED.contains(a.id());
    }

    public static int count() {
        load();
        return (int)ALL.stream().filter(a -> UNLOCKED.contains(a.id())).count();
    }

    public static void unlock(Achievements.Achievement a) {
        load();
        if (UNLOCKED.add(a.id())) {
            save();
            Minecraft.getInstance().getToastManager().addToast(new AchievementToast(a));
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player != null) {
            double y = mc.player.getY();
            if (y > 320.0) {
                unlock(SKY_HIGH);
            }

            if (y < -60.0) {
                unlock(BEDROCK);
            }

            if (SessionStats.speedNow() > 20.0 && !mc.player.isPassenger()) {
                unlock(SPEED);
            }

            if (SessionStats.distance() >= 10000.0) {
                unlock(GLOBETROTTER);
            }

            if (SessionStats.seconds() >= 7200L) {
                unlock(MARATHON);
            }

            if (SessionStats.kills() >= 50) {
                unlock(HUNTER);
            }

            if (SessionStats.broken() >= 500) {
                unlock(MINER);
            }

            if (SessionStats.placed() >= 500) {
                unlock(BUILDER);
            }

            if (mc.player.tickCount % 200 == 0 && LocalTime.now().getHour() < 4) {
                unlock(NIGHT_OWL);
            }
        }
    }

    public record Achievement(String id, String title, String description, char icon) {
    }
}
