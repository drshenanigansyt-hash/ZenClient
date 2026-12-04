package fr.allan.zenclient.module.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.network.chat.Component;

/**
 * Keeps settings the same on several PCs through a shared folder (by default ZenClient\sync in OneDrive): Push copies
 * config.json and the profiles there, Pull takes them back. With Auto, the game pulls newer settings when it starts and
 * pushes its own when it closes. sync.json in the folder says when and from which PC the last push came.
 */
public class ConfigSync extends Module {
    private static final Pattern VAR = Pattern.compile("%([^%]+)%");
    private final Setting.Text folder = this.add(
        new Setting.Text("Sync folder", "A folder both PCs see, like one in OneDrive (%OneDrive% and other %VARIABLES% work)", "%OneDrive%\\ZenClient\\sync")
    );
    private final Setting.Bool auto = this.add(
        new Setting.Bool("Auto", "Take newer settings from the folder when the game starts, and put yours there when it closes", true)
    );
    private final Setting.Action push = this.add(new Setting.Action("Push now", "Put this PC's settings in the sync folder", () -> this.push(true)));
    private final Setting.Action pull = this.add(new Setting.Action("Pull now", "Take the settings from the sync folder", () -> this.pull(true)));
    private boolean started;

    public ConfigSync() {
        super(
            "Config Sync",
            "Same modules and settings on all your PCs, through a shared folder such as OneDrive: pulled when the game starts, pushed when it closes.",
            Category.UTILITY
        );
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (this.isActive() && this.auto.get()) {
                this.push(false);
            }
        });
    }

    private Path folder() {
        Matcher m = VAR.matcher(this.folder.get().trim());
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            String v = System.getenv(m.group(1));
            m.appendReplacement(b, Matcher.quoteReplacement(v == null ? m.group(0) : v));
        }
        m.appendTail(b);
        return Path.of(b.toString());
    }

    private static String pc() {
        String name = System.getenv("COMPUTERNAME");
        return name == null ? "this PC" : name;
    }

    private static Path stateFile() {
        return Config.directory().resolve("sync-state.json");
    }

    /** When this PC last pushed or pulled, so it only pulls something newer. */
    private static long lastSync() {
        try {
            return JsonParser.parseString(Files.readString(stateFile())).getAsJsonObject().get("time").getAsLong();
        } catch (IOException | RuntimeException e) {
            return 0L;
        }
    }

    private static void setLastSync(long time) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("time", time);
            Files.writeString(stateFile(), o.toString());
        } catch (IOException ignored) {
        }
    }

    public String lastSyncText() {
        long t = lastSync();
        return t == 0L ? Lang.t("never") : DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(t));
    }

    private void say(String text, boolean chat) {
        if (chat && MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Config Sync] " + text), false);
        }
    }

    private static void copy(Path from, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Path temp = to.resolveSibling(to.getFileName() + ".tmp");
        Files.copy(from, temp, StandardCopyOption.REPLACE_EXISTING);
        Files.move(temp, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void copyProfiles(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from)) {
            return;
        }
        try (Stream<Path> files = Files.list(from)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().startsWith("_")).toList()) {
                copy(f, to.resolve(f.getFileName().toString()));
            }
        }
    }

    /** AH prices: each server's file goes over only when it is newer than the one there. */
    private static void copyNewer(Path from, Path to) throws IOException {
        if (!Files.isDirectory(from)) {
            return;
        }
        try (Stream<Path> files = Files.list(from)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                Path target = to.resolve(f.getFileName().toString());
                if (!Files.exists(target) || Files.getLastModifiedTime(f).compareTo(Files.getLastModifiedTime(target)) > 0) {
                    copy(f, target);
                }
            }
        }
    }

    private void push(boolean chat) {
        Path dir = this.folder();
        try {
            Config.save();
            long now = System.currentTimeMillis();
            copy(Config.directory().resolve("config.json"), dir.resolve("config.json"));
            copyProfiles(Config.directory().resolve("profiles"), dir.resolve("profiles"));
            fr.allan.zenclient.util.PriceBook.save();
            copyNewer(Config.directory().resolve("prices"), dir.resolve("prices"));
            JsonObject meta = new JsonObject();
            meta.addProperty("time", now);
            meta.addProperty("pc", pc());
            Files.writeString(dir.resolve("sync.json"), meta.toString());
            setLastSync(now);
            this.say(Lang.f("Settings pushed to %s", dir), chat);
        } catch (IOException | RuntimeException e) {
            this.say(Lang.f("Could not push to %s: %s", dir, e.getMessage()), true);
        }
    }

    private void pull(boolean force) {
        Path dir = this.folder();
        try {
            if (!Files.isRegularFile(dir.resolve("sync.json")) || !Files.isRegularFile(dir.resolve("config.json"))) {
                this.say(Lang.f("Nothing to pull yet in %s: push from your other PC first", dir), force);
                return;
            }
            JsonObject meta = JsonParser.parseString(Files.readString(dir.resolve("sync.json"))).getAsJsonObject();
            long time = meta.get("time").getAsLong();
            String from = meta.has("pc") ? meta.get("pc").getAsString() : "?";
            if (!force && (time <= lastSync() || from.equals(pc()))) {
                return;
            }
            copy(dir.resolve("config.json"), Config.directory().resolve("config.json"));
            copyProfiles(dir.resolve("profiles"), Config.directory().resolve("profiles"));
            copyNewer(dir.resolve("prices"), Config.directory().resolve("prices"));
            Config.load();
            setLastSync(time);
            this.say(Lang.f("Took the settings pushed from %s", from), true);
        } catch (IOException | RuntimeException e) {
            this.say(Lang.f("Could not pull from %s: %s", dir, e.getMessage()), true);
        }
    }

    @Override
    public void onTick() {
        // once per game, after everything is loaded: take newer settings from the other PC
        if (!this.started) {
            this.started = true;
            if (this.auto.get()) {
                this.pull(false);
            }
        }
    }

    @Override
    public String info() {
        return this.lastSyncText();
    }
}
