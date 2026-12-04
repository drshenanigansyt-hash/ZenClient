package fr.allan.zenclient.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Modules;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

public final class Updater {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Pattern RELEASE = Pattern.compile("(?m)^#\\s*V(\\d+)\\s*$");
    private static final String CHANGELOG = "assets/zenclient/changelog_en.txt";
    private static final long FIRST_CHECK_MS = 8000L;
    private static final long CHECK_EVERY_MS = 120000L;
    private static final Object LOCK = new Object();
    private static boolean started;
    private static boolean hookRegistered;
    private static int announced;
    private static volatile int readyRelease;
    static Path runningOverride;
    static Path updateDirOverride;
    static List<Path> foldersOverride;
    static Integer releaseOverride;
    static Predicate<String> minecraftMatcher;

    private Updater() {
    }

    public static void start() {
        if (!started) {
            started = true;
            Thread thread = new Thread(() -> {
                try {
                    Thread.sleep(8000L);

                    while (true) {
                        if (enabled()) {
                            check(false);
                        }

                        Thread.sleep(120000L);
                    }
                } catch (InterruptedException var1x) {
                }
            }, "ZenClient Updater");
            thread.setDaemon(true);
            thread.start();
            Path staged = stagedJar();
            if (staged != null) {
                Updater.Candidate c = inspect(staged);
                if (c != null && c.release() > currentRelease()) {
                    readyRelease = c.release();
                    registerSwap();
                } else {
                    try {
                        Files.deleteIfExists(staged);
                    } catch (IOException var4) {
                    }
                }
            }
        }
    }

    public static int readyRelease() {
        return readyRelease;
    }

    private static boolean enabled() {
        return Modules.interfaceModule != null && Modules.interfaceModule.autoUpdate();
    }

    public static int currentRelease() {
        if (releaseOverride != null) {
            return releaseOverride;
        }

        try (InputStream in = Updater.class.getResourceAsStream("/assets/zenclient/changelog_en.txt")) {
            return in != null ? release(new String(in.readAllBytes(), StandardCharsets.UTF_8)) : 0;
        } catch (IOException var5) {
            return 0;
        }
    }

    private static int release(String changelog) {
        Matcher m = RELEASE.matcher(changelog);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static Path runningJar() {
        if (runningOverride != null) {
            return runningOverride;
        }

        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer("zenclient");
        if (container.isEmpty()) {
            return null;
        }

        for (Path p : container.get().getOrigin().getPaths()) {
            if (p.toString().toLowerCase(Locale.ROOT).endsWith(".jar") && Files.isRegularFile(p)) {
                return p;
            }
        }

        return null;
    }

    private static Path updateDir() {
        return updateDirOverride != null ? updateDirOverride : Config.directory().resolve("update");
    }

    private static Path stagedJar() {
        Path pending = updateDir().resolve("pending");
        if (!Files.isDirectory(pending)) {
            return null;
        }

        try {
            DirectoryStream<Path> stream = Files.newDirectoryStream(pending, "*.jar");

            try {
                Iterator var3 = stream.iterator();
                return var3.hasNext() ? (Path)var3.next() : null;
            } finally {
                if (stream != null) {
                    stream.close();
                }
            }
        } catch (IOException var7) {
            return null;
        }
    }

    private static List<Path> folders() {
        if (foldersOverride != null) {
            return foldersOverride;
        }

        List<Path> out = new ArrayList<>();
        String setting = Modules.interfaceModule == null ? "" : Modules.interfaceModule.updateFolder();

        for (String part : setting.split(";")) {
            String s = expand(part.trim());
            if (!s.isEmpty()) {
                try {
                    out.add(Paths.get(s));
                } catch (RuntimeException var8) {
                }
            }
        }

        return out;
    }

    private static String expand(String text) {
        Matcher m = Pattern.compile("%([A-Za-z0-9_]+)%").matcher(text);
        StringBuilder sb = new StringBuilder();

        while (m.find()) {
            String value = System.getenv(m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(value == null ? m.group() : value));
        }

        m.appendTail(sb);
        return sb.toString();
    }

    private static Updater.Candidate inspect(Path jar) {
        try {
            long size = Files.size(jar);
            if (size >= 100000L && size <= 209715200L) {
                ZipFile zip = new ZipFile(jar.toFile());

                Updater.Candidate var17;
                try {
                    ZipEntry meta = zip.getEntry("fabric.mod.json");
                    ZipEntry log = zip.getEntry("assets/zenclient/changelog_en.txt");
                    if (meta == null || log == null) {
                        return null;
                    }

                    JsonObject json;
                    try (InputStream in = zip.getInputStream(meta)) {
                        json = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                    }

                    if (!"zenclient".equals(json.has("id") ? json.get("id").getAsString() : "")) {
                        return null;
                    }

                    if (!sameMinecraft(json)) {
                        LOGGER.info("[ZenClient] Update: {} is built for another Minecraft version, skipped", jar.getFileName());
                        return null;
                    }

                    int release;
                    try (InputStream in = zip.getInputStream(log)) {
                        release = release(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }

                    var17 = release <= 0 ? null : new Updater.Candidate(jar, release);
                } finally {
                    zip.close();
                }

                return var17;
            } else {
                return null;
            }
        } catch (IOException | RuntimeException var16) {
            return null;
        }
    }

    private static boolean sameMinecraft(JsonObject candidate) {
        if (minecraftMatcher != null) {
            JsonElement raw = candidate.has("depends") ? candidate.getAsJsonObject("depends").get("minecraft") : null;
            return raw != null && raw.isJsonPrimitive() && minecraftMatcher.test(raw.getAsString());
        }

        Optional<ModContainer> minecraft = FabricLoader.getInstance().getModContainer("minecraft");
        if (!minecraft.isEmpty() && candidate.has("depends")) {
            JsonElement wanted = candidate.getAsJsonObject("depends").get("minecraft");
            if (wanted == null) {
                return false;
            }

            Version running = minecraft.get().getMetadata().getVersion();
            List<JsonElement> options = new ArrayList<>();
            if (wanted.isJsonArray()) {
                wanted.getAsJsonArray().forEach(options::add);
            } else {
                options.add(wanted);
            }

            for (JsonElement option : options) {
                try {
                    if (option.isJsonPrimitive() && VersionPredicate.parse(option.getAsString()).test(running)) {
                        return true;
                    }
                } catch (Exception var8) {
                }
            }

            return false;
        } else {
            return false;
        }
    }

    private static Updater.Candidate findNewer(Path running) {
        int current = currentRelease();
        Updater.Candidate best = null;

        for (Path folder : folders()) {
            if (Files.isDirectory(folder)) {
                try {
                    DirectoryStream<Path> stream = Files.newDirectoryStream(folder, "*.jar");

                    try {
                        for (Path jar : stream) {
                            if (jar.getFileName().toString().toLowerCase(Locale.ROOT).contains("zenclient") && !samePath(jar, running)) {
                                Updater.Candidate c = inspect(jar);
                                if (c != null && c.release() > current && (best == null || c.release() > best.release())) {
                                    best = c;
                                }
                            }
                        }
                    } finally {
                        if (stream != null) {
                            stream.close();
                        }
                    }
                } catch (IOException var13) {
                }
            }
        }

        return best;
    }

    private static boolean samePath(Path a, Path b) {
        try {
            return Files.isSameFile(a, b);
        } catch (IOException var3) {
            return false;
        }
    }

    public static void checkAsync() {
        Thread thread = new Thread(() -> check(true), "ZenClient Update Check");
        thread.setDaemon(true);
        thread.start();
    }

    public static void check(boolean manual) {
        synchronized (LOCK) {
            try {
                Path running = runningJar();
                if (running == null) {
                    if (manual) {
                        tell("The running ZenClient is not a jar (development run), so it cannot update itself");
                    }

                    return;
                }

                if (!isWindows()) {
                    if (manual) {
                        tell("Updating itself is only set up for Windows");
                    }

                    return;
                }

                Updater.Candidate pending = null;
                Path staged = stagedJar();
                if (staged != null) {
                    pending = inspect(staged);
                }

                Updater.Candidate found = findNewer(running);
                if (found != null && (pending == null || found.release() > pending.release())) {
                    pending = stage(found);
                }

                if (pending != null && pending.release() > currentRelease()) {
                    readyRelease = pending.release();
                    registerSwap();
                    if (announced != pending.release()) {
                        announced = pending.release();
                        tell(Lang.f("ZenClient V%d is ready. It installs when you close the game", pending.release()));
                    } else if (manual) {
                        tell(Lang.f("ZenClient V%d is ready. It installs when you close the game", pending.release()));
                    }
                } else if (manual) {
                    boolean any = false;

                    for (Path f : folders()) {
                        any |= Files.isDirectory(f);
                    }

                    tell(
                        any
                            ? Lang.f("ZenClient is up to date (V%d)", currentRelease())
                            : Lang.f("The update folder does not exist: %s", folders().isEmpty() ? "-" : folders().get(0).toString())
                    );
                }
            } catch (IOException | RuntimeException var8) {
                LOGGER.warn("[ZenClient] Update check failed", var8);
                if (manual) {
                    tell(Lang.f("Update check failed: %s", String.valueOf(var8.getMessage())));
                }
            }
        }
    }

    private static Updater.Candidate stage(Updater.Candidate c) throws IOException {
        Path pending = updateDir().resolve("pending");
        Files.createDirectories(pending);

        try (DirectoryStream<Path> old = Files.newDirectoryStream(pending)) {
            for (Path p : old) {
                Files.deleteIfExists(p);
            }
        }

        Path target = pending.resolve(c.jar().getFileName().toString());
        Path temp = pending.resolve(c.jar().getFileName() + ".part");
        Files.copy(c.jar(), temp, StandardCopyOption.REPLACE_EXISTING);
        if (Files.size(temp) != Files.size(c.jar())) {
            Files.deleteIfExists(temp);
            throw new IOException("the copy is not the same size as " + c.jar().getFileName());
        } else {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            Updater.Candidate staged = inspect(target);
            if (staged == null) {
                Files.deleteIfExists(target);
                throw new IOException("the staged copy of " + c.jar().getFileName() + " is not a valid ZenClient jar");
            } else {
                LOGGER.info(
                    "[ZenClient] Update: staged {} (V{}), it replaces the running V{} when the game closes",
                    new Object[]{target.getFileName(), staged.release(), currentRelease()}
                );
                return staged;
            }
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static void registerSwap() {
        if (!hookRegistered) {
            hookRegistered = true;
            Runtime.getRuntime().addShutdownHook(new Thread(Updater::spawnSwap, "ZenClient Update Swap"));
        }
    }

    private static void spawnSwap() {
        try {
            Path staged = stagedJar();
            Path running = runningJar();
            if (staged == null || running == null || !isWindows()) {
                return;
            }

            Updater.Candidate c = inspect(staged);
            if (c == null || c.release() <= currentRelease()) {
                return;
            }

            Path dir = updateDir();
            Path backup = dir.resolve("backup");
            Files.createDirectories(backup);
            Path dest = running.toAbsolutePath().getParent().resolve(staged.getFileName().toString());
            Path script = dir.resolve("swap.cmd");
            String pid = String.valueOf(ProcessHandle.current().pid());
            String text = swapScript(
                pid, running.toAbsolutePath(), staged.toAbsolutePath(), dest, backup.toAbsolutePath().resolve(running.getFileName().toString())
            );
            Files.writeString(script, text, StandardCharsets.UTF_8);
            ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "start", "\"ZenClientUpdater\"", "/min", "cmd.exe", "/c", ".\\swap.cmd");
            pb.directory(dir.toFile());
            pb.start();
        } catch (IOException | RuntimeException var10) {
        }
    }

    static String swapScript(String pid, Path old, Path neu, Path dest, Path backup) {
        return String.join(
            "\r\n",
            "@echo off",
            "set \"PID=" + pid + "\"",
            "set \"OLD=" + old + "\"",
            "set \"NEW=" + neu + "\"",
            "set \"DEST=" + dest + "\"",
            "set \"BAK=" + backup + "\"",
            "set /a N=0",
            ":wait",
            "tasklist /FI \"PID eq %PID%\" /NH 2>nul | find \" %PID% \" >nul",
            "if errorlevel 1 goto swap",
            "set /a N+=1",
            "if %N% GTR 600 exit /b 1",
            "timeout /t 1 /nobreak >nul",
            "goto wait",
            ":swap",
            "set /a T=0",
            ":again",
            "if not exist \"%NEW%\" exit /b 1",
            "move /y \"%OLD%\" \"%BAK%\" >nul 2>nul",
            "if not exist \"%OLD%\" goto place",
            "set /a T+=1",
            "if %T% GTR 60 exit /b 1",
            "timeout /t 1 /nobreak >nul",
            "goto again",
            ":place",
            "move /y \"%NEW%\" \"%DEST%\" >nul 2>nul",
            "if exist \"%DEST%\" exit /b 0",
            "move /y \"%BAK%\" \"%OLD%\" >nul 2>nul",
            "exit /b 1",
            ""
        );
    }

    private static void tell(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            mc.execute(() -> {
                if (Modules.notifications != null && Modules.notifications.isActive()) {
                    Modules.notifications.push("ZenClient", text, ThemeManager.current().accent | 0xFF000000);
                } else if (mc.player != null) {
                    mc.player.displayClientMessage(Component.literal("[ZenClient] " + text), false);
                }
            });
        }

        LOGGER.info("[ZenClient] Update: {}", text);
    }

    private record Candidate(Path jar, int release) {
    }
}
