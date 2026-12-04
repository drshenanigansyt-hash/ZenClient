package fr.allan.zenclient.util;

import fr.allan.zenclient.config.Config;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes config/zenclient/running.json (process id and release) while the game is open, so the ZenClient Launcher knows
 * not to swap the jar under a running game and can show which version is loaded. Removed when the game closes.
 */
public final class RunningMarker {
    private RunningMarker() {
    }

    public static void write() {
        Path file = Config.directory().resolve("running.json");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"pid\":" + ProcessHandle.current().pid() + ",\"release\":" + Updater.currentRelease() + "}");
        } catch (IOException e) {
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
            }
        }, "ZenClient running marker"));
    }
}
