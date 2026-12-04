package fr.allan.zenclient.launcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.util.CompanionServer;
import fr.allan.zenclient.util.CompanionServer.Request;
import fr.allan.zenclient.util.CompanionServer.Response;
import java.awt.Desktop;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ZenClient Launcher: a window next to Dawn (Edge or Chrome app mode, served on 127.0.0.1 by CompanionServer) that
 * installs ZenClient builds into a Dawn profile, switches the profile's mods on and off, shows the game's logs and opens
 * Dawn, which still signs in and starts the game. Plain Java 21 with no game classes; "ZenClient Launcher.cmd" next to
 * the jar finds a Java to run it with. It closes itself a few minutes after its window is gone.
 */
public final class Launcher {
    static final String VERSION = "2.1";
    private static final int PORT = 47630;
    /** The compact Quick Play window: the same page, which sees this path and shows only the big Play button. */
    private static final String QUICK = "/quick/";
    private static final long IDLE_MS = 5 * 60_000L;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Path builds;
    private final Path dawn;
    private final Path home;
    private final Library library = new Library();
    private final Modrinth modrinth = new Modrinth(this.library);
    private final Deque<JsonObject> events = new ArrayDeque<>();
    private final HttpClient local = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build();
    private JsonObject settings = new JsonObject();
    private byte[] page;
    private byte[] companionPage;
    private volatile long lastRequest = System.currentTimeMillis();
    /** A build waiting for the game to close, because the game has the old jar open. */
    private Library.Build pending;
    private CompanionServer server;
    private String token;
    private Path dawnExe;
    private long dawnExeChecked;

    private final Backups backups;
    private final Injector injector;

    private Launcher(Path builds, Path dawn, Path home) {
        this.builds = builds;
        this.dawn = dawn;
        this.home = home;
        this.backups = new Backups(builds.resolve("backups"));
        this.injector = new Injector(builds);
    }

    /**
     * Options for testing: --builds DIR --dawn DIR --home DIR --port N --token T --no-window --stay (never closes itself)
     * --dawn-exe FILE (what Play starts instead of Dawn). --quick opens the compact Quick Play window instead of the full one
     * (that is what "ZenClient Quick Play.exe" passes).
     */
    public static void main(String[] args) throws Exception {
        Map<String, String> opt = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                String key = args[i].substring(2);
                boolean hasValue = i + 1 < args.length && !args[i + 1].startsWith("--");
                opt.put(key, hasValue ? args[++i] : "true");
            }
        }
        String appdata = System.getenv("APPDATA");
        Path builds = opt.containsKey("builds") ? Path.of(opt.get("builds")) : ownFolder();
        Path dawn = Path.of(opt.getOrDefault("dawn", appdata + "\\.dawn"));
        Path home = Path.of(opt.getOrDefault("home", appdata + "\\.zenclient-launcher"));
        boolean window = !opt.containsKey("no-window");
        Launcher launcher = new Launcher(builds, dawn, home);
        if (opt.containsKey("dawn-exe")) {
            launcher.dawnExe = Path.of(opt.get("dawn-exe"));
            launcher.dawnExeChecked = Long.MAX_VALUE;
        }
        String page = opt.containsKey("quick") ? QUICK : "/";
        if (!opt.containsKey("token") && launcher.showRunning(window, page)) {
            return;
        }
        launcher.run(Integer.parseInt(opt.getOrDefault("port", String.valueOf(PORT))), opt.get("token"), window, opt.containsKey("stay"), page);
    }

    /** The folder this jar is in: the ZenClient folder in OneDrive, where the builds are. */
    private static Path ownFolder() throws Exception {
        Path self = Path.of(Launcher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return Files.isDirectory(self) ? self : self.getParent();
    }

    /** If a launcher is already open, shows its window (the full one or Quick Play) instead of starting a second one. */
    private boolean showRunning(boolean window, String page) {
        try {
            JsonObject i = JsonParser.parseString(Files.readString(this.home.resolve("instance.json"))).getAsJsonObject();
            long pid = i.get("pid").getAsLong();
            // an older launcher still open is left to close by itself; this one starts on the next free port
            if (pid == ProcessHandle.current().pid() || !alive(pid, "java") || !VERSION.equals(Library.str(i, "version"))) {
                return false;
            }
            int port = i.get("port").getAsInt();
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 500);
            }
            if (window) {
                openWindow("http://127.0.0.1:" + port + page + "#" + i.get("token").getAsString());
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private void run(int port, String fixedToken, boolean window, boolean stay, String page) throws Exception {
        this.loadSettings();
        try (InputStream in = Launcher.class.getResourceAsStream("/zenclient-launcher/index.html")) {
            this.page = in.readAllBytes();
        }
        try (InputStream in = Launcher.class.getResourceAsStream("/assets/zenclient/companion/index.html")) {
            this.companionPage = in.readAllBytes();
        }
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        this.token = fixedToken != null ? fixedToken : HexFormat.of().formatHex(bytes);
        this.server = CompanionServer.start(port, this.token, this::handle, "https://cdn.modrinth.com", true);
        long pid = ProcessHandle.current().pid();
        JsonObject info = new JsonObject();
        info.addProperty("pid", pid);
        info.addProperty("version", VERSION);
        info.addProperty("port", this.server.port());
        info.addProperty("token", this.token);
        Files.createDirectories(this.home);
        Path instance = this.home.resolve("instance.json");
        Files.writeString(instance, info.toString());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                if (JsonParser.parseString(Files.readString(instance)).getAsJsonObject().get("pid").getAsLong() == pid) {
                    Files.deleteIfExists(instance);
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }, "ZenClient Launcher exit"));
        System.out.println("ZenClient Launcher on port " + this.server.port());
        if (window) {
            openWindow(this.url(page));
        }
        while (true) {
            Thread.sleep(2000L);
            this.tick();
            if (!stay && System.currentTimeMillis() - this.lastRequest > IDLE_MS && this.pending == null) {
                break;
            }
        }
        this.server.close();
        System.exit(0);
    }

    private String url(String page) {
        return "http://127.0.0.1:" + this.server.port() + page + "#" + this.token;
    }

    /** Installs the waiting build once the game has let go of the old jar. */
    private synchronized void tick() {
        if (this.pending == null) {
            return;
        }
        Library.Profile p = this.profile();
        if (p == null) {
            this.pending = null;
            return;
        }
        if (this.gameRelease(p) > 0) {
            return;
        }
        try {
            this.library.install(this.pending, p);
            this.event("Installed V" + this.pending.release() + " now that the game is closed", "V" + this.pending.release() + " installÃ©e maintenant que le jeu est fermÃ©");
            this.pending = null;
        } catch (Library.InUseException e) {
            // still closing, or an older ZenClient that says nothing: try again in 2 seconds
        } catch (IOException e) {
            this.event("Could not install V" + this.pending.release() + ": " + e.getMessage(), "Impossible d'installer la V" + this.pending.release() + " : " + e.getMessage());
            this.pending = null;
        }
    }

    // ---- requests ----

    private Response handle(Request r) throws Exception {
        this.lastRequest = System.currentTimeMillis();
        if (r.path().startsWith("/api/companion/")) {
            return this.companionProxy(r);
        }
        JsonObject body = r.method().equals("POST") && !r.body().isBlank() ? JsonParser.parseString(r.body()).getAsJsonObject() : new JsonObject();
        return switch (r.method() + " " + r.path()) {
            case "GET /", "GET /quick", "GET " + QUICK -> Response.html(this.page);
            case "POST /api/window" -> {
                openWindow(this.url("/"));
                yield json(ok("opened"));
            }
            case "GET /companion", "GET /companion/" -> Response.html(this.companionPage);
            case "GET /api/state" -> json(this.state());
            case "GET /api/builds" -> json(this.buildsJson());
            case "GET /api/mods" -> json(this.modsJson());
            case "GET /api/logs" -> json(this.logs());
            case "GET /api/crash" -> this.crash(r.query().getOrDefault("file", ""));
            case "POST /api/install" -> json(this.install(Library.str(body, "file")));
            case "POST /api/cancel" -> json(this.cancel());
            case "POST /api/play" -> json(this.play());
            case "POST /api/quit" -> json(this.quitSoon());
            case "POST /api/mod" -> json(this.toggle(Library.str(body, "file"), body.has("enabled") && body.get("enabled").getAsBoolean()));
            case "POST /api/open" -> json(this.open(Library.str(body, "what")));
            case "POST /api/companion" -> json(this.companion());
            case "POST /api/settings" -> json(this.saveSettings(body));
            case "GET /api/modrinth/search" -> json(this.modrinthSearch(r.query()));
            case "GET /api/modrinth/status" -> json(this.modrinthStatus("1".equals(r.query().get("force"))));
            case "POST /api/modrinth/install" -> json(this.modrinthInstall(Library.str(body, "project"), Modrinth.Kind.of(Library.str(body, "type"))));
            case "GET /api/backups" -> json(this.backupsJson());
            case "POST /api/backup" -> json(this.backupNow());
            case "POST /api/restore" -> json(this.restore(Library.str(body, "file")));
            case "POST /api/modrinth/update" -> json(this.modrinthUpdate(Library.str(body, "file")));
            case "POST /api/link" -> json(this.link(Library.str(body, "slug")));
            case "GET /api/inject" -> json(this.injectState());
            case "POST /api/reattach" -> json(this.reattach(body.has("pid") ? body.get("pid").getAsLong() : -1L));
            case "POST /api/detach" -> json(this.detach(body.has("pid") ? body.get("pid").getAsLong() : -1L));
            case "POST /api/inject" -> json(this.inject(Library.str(body, "file"), body.has("pid") ? body.get("pid").getAsLong() : -1L));
            default -> Response.error(404, "not found");
        };
    }

    private static Response json(JsonElement e) {
        return Response.json(GSON.toJson(e));
    }

    private static JsonObject ok(String result) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", true);
        o.addProperty("result", result);
        return o;
    }

    /** A failure the page explains in the user's language: a code, plus the system's own words when there are some. */
    private static JsonObject fail(String code, String detail) {
        JsonObject o = new JsonObject();
        o.addProperty("ok", false);
        o.addProperty("error", code);
        o.addProperty("detail", detail == null ? "" : detail);
        return o;
    }

    // ---- injecting into a running game ----

    /** What the Inject tab shows: whether it can work, the Minecraft clients running, and the builds to load. */
    private JsonObject injectState() {
        JsonObject o = new JsonObject();
        boolean agent = this.injector.agent() != null;
        boolean java = agent && this.injector.java() != null;
        o.addProperty("agent", agent);
        o.addProperty("java", java);
        JsonArray targets = new JsonArray();
        for (Injector.Target t : this.injector.targets()) {
            JsonObject j = new JsonObject();
            j.addProperty("pid", t.pid());
            j.addProperty("name", t.name());
            j.addProperty("state", this.injector.stateOf(t.pid()));
            targets.add(j);
        }

        o.add("targets", targets);
        JsonArray list = new JsonArray();
        for (Library.Build b : this.library.builds(this.builds)) {
            JsonObject j = new JsonObject();
            j.addProperty("file", b.file().getFileName().toString());
            j.addProperty("release", b.release());
            j.addProperty("cloud", b.cloud());
            list.add(j);
        }

        o.add("builds", list);
        Injector.Job job = this.injector.job();
        JsonObject j = new JsonObject();
        j.addProperty("state", job.state());
        j.addProperty("pid", job.pid());
        j.addProperty("step", job.step());
        j.addProperty("done", job.done());
        j.addProperty("total", job.total());
        j.addProperty("mixins", job.mixins());
        j.addProperty("message", job.message());
        j.addProperty("failed", job.failed());
        o.add("job", j);
        return o;
    }

    private JsonObject reattach(long pid) {
        String problem = this.injector.reattach(pid);
        if (problem != null) {
            return fail("injectFailed", problem);
        }

        this.event("ZenClient re-attached to the running game", "ZenClient rattaché au jeu en cours");
        return ok("reattached");
    }

    private JsonObject detach(long pid) {
        String problem = this.injector.detach(pid);
        if (problem != null) {
            return fail("injectFailed", problem);
        }

        this.event("ZenClient detached from the running game", "ZenClient détaché du jeu en cours");
        return ok("detached");
    }

    private JsonObject inject(String file, long pid) {
        Library.Build build = this.library.builds(this.builds).stream().filter(x -> x.file().getFileName().toString().equals(file)).findFirst().orElse(null);
        if (build == null) {
            return fail("noBuild", file);
        }

        String problem = this.injector.start(pid, build.file());
        if (problem != null) {
            return fail("injectFailed", problem);
        }

        this.event("Injecting V" + build.release() + " into the running game", "Injection de la V" + build.release() + " dans le jeu en cours");
        return ok("started");
    }

    private synchronized JsonObject state() {
        JsonObject o = new JsonObject();
        o.addProperty("version", VERSION);
        o.addProperty("lang", this.lang());
        o.add("settings", this.settings.deepCopy());
        JsonArray warnings = new JsonArray();
        List<Library.Profile> all = Library.profiles(this.dawn);
        Library.Profile p = this.profile(all);
        JsonArray profiles = new JsonArray();
        for (Library.Profile each : all) {
            profiles.add(profileJson(each));
        }
        o.add("profiles", profiles);
        List<Library.Build> builds = this.library.builds(this.builds);
        o.addProperty("buildsFolder", this.builds.toString());
        o.addProperty("buildsStamp", Library.stamp(this.builds));
        o.addProperty("buildCount", builds.size());
        if (builds.isEmpty()) {
            warnings.add("noBuilds");
        }
        Path exe = this.dawnExe();
        JsonObject d = new JsonObject();
        d.addProperty("found", exe != null);
        d.addProperty("running", this.dawnRunning());
        d.addProperty("exe", exe == null ? "" : exe.toString());
        o.add("dawn", d);
        if (exe == null) {
            warnings.add("noDawn");
        }
        if (p == null) {
            warnings.add("noProfile");
        } else {
            JsonObject pj = profileJson(p);
            List<Library.Mod> mods = this.library.mods(p);
            pj.addProperty("dir", p.game().toString());
            pj.addProperty("mods", mods.stream().filter(Library.Mod::enabled).count());
            pj.addProperty("modsTotal", mods.size());
            boolean fabricApi = mods.stream().anyMatch(m -> m.enabled() && m.jar().id().equals("fabric-api"));
            pj.addProperty("fabricApi", fabricApi);
            o.add("profile", pj);
            o.addProperty("modsStamp", Library.stamp(p.mods()));
            List<Library.Mod> zen = mods.stream().filter(m -> m.zenclient() && m.enabled()).toList();
            if (!zen.isEmpty()) {
                JsonObject installed = new JsonObject();
                installed.addProperty("release", zen.get(0).jar().release());
                installed.addProperty("file", zen.get(0).file().getFileName().toString());
                o.add("installed", installed);
            }
            if (zen.size() > 1) {
                warnings.add("manyZen");
            }
            if (!fabricApi) {
                warnings.add("noFabricApi");
            }
            if (!p.loader().toLowerCase(Locale.ROOT).contains("fabric")) {
                warnings.add("notFabric");
            }
            JsonObject game = new JsonObject();
            int running = this.gameRelease(p);
            game.addProperty("running", running > 0);
            game.addProperty("release", running);
            o.add("game", game);
            o.addProperty("companion", this.companionUrl(p) != null);
            for (Library.Build b : builds) {
                if (Library.accepts(b.jar().minecraft(), p.minecraft())) {
                    o.add("newest", buildJson(b, false));
                    break;
                }
            }
        }
        if (this.pending != null) {
            JsonObject pj = new JsonObject();
            pj.addProperty("release", this.pending.release());
            pj.addProperty("file", this.pending.file().getFileName().toString());
            o.add("pending", pj);
        }
        o.add("warnings", warnings);
        JsonArray ev = new JsonArray();
        this.events.forEach(ev::add);
        o.add("events", ev);
        return o;
    }

    private static JsonObject profileJson(Library.Profile p) {
        JsonObject o = new JsonObject();
        o.addProperty("id", p.id());
        o.addProperty("name", p.name());
        o.addProperty("minecraft", p.minecraft());
        o.addProperty("loader", p.loader());
        return o;
    }

    private static JsonObject buildJson(Library.Build b, boolean installed) {
        JsonObject o = new JsonObject();
        o.addProperty("file", b.file().getFileName().toString());
        o.addProperty("release", b.release());
        o.addProperty("size", b.size());
        o.addProperty("modified", b.modified());
        o.addProperty("cloud", b.cloud());
        o.addProperty("installed", installed);
        o.addProperty("minecraft", b.jar().minecraft() == null ? "" : b.jar().minecraft().isJsonPrimitive() ? b.jar().minecraft().getAsString() : b.jar().minecraft().toString());
        o.add("notesEn", GSON.toJsonTree(b.jar().notesEn()));
        o.add("notesFr", GSON.toJsonTree(b.jar().notesFr()));
        return o;
    }

    private synchronized JsonArray buildsJson() {
        Library.Profile p = this.profile();
        List<Library.Mod> zen = p == null ? List.of() : this.library.mods(p).stream().filter(m -> m.zenclient() && m.enabled()).toList();
        JsonArray out = new JsonArray();
        for (Library.Build b : this.library.builds(this.builds)) {
            String name = b.file().getFileName().toString();
            boolean installed = zen.stream().anyMatch(m -> m.file().getFileName().toString().equals(name) && m.size() == b.size());
            JsonObject o = buildJson(b, installed);
            o.addProperty("compatible", p == null || Library.accepts(b.jar().minecraft(), p.minecraft()));
            out.add(o);
        }
        return out;
    }

    private synchronized JsonArray modsJson() {
        JsonArray out = new JsonArray();
        Library.Profile p = this.profile();
        if (p == null) {
            return out;
        }
        for (Library.Mod m : this.library.mods(p)) {
            JsonObject o = new JsonObject();
            o.addProperty("file", m.file().getFileName().toString());
            o.addProperty("id", m.jar().id());
            o.addProperty("name", m.jar().name());
            o.addProperty("version", m.jar().version());
            o.addProperty("description", m.jar().description());
            o.addProperty("enabled", m.enabled());
            o.addProperty("managed", m.managed());
            o.addProperty("zenclient", m.zenclient());
            o.addProperty("size", m.size());
            o.addProperty("compatible", Library.accepts(m.jar().minecraft(), p.minecraft()));
            if (m.jar().icon() != null) {
                o.addProperty("icon", m.jar().icon());
            }
            out.add(o);
        }
        return out;
    }

    private JsonObject logs() {
        JsonObject o = new JsonObject();
        Library.Profile p = this.profile();
        if (p == null) {
            return o;
        }
        try {
            o.addProperty("latest", Library.tail(p.game().resolve("logs").resolve("latest.log"), 400_000));
        } catch (IOException e) {
            o.addProperty("latest", "");
        }
        JsonArray crashes = new JsonArray();
        for (Library.Crash c : Library.crashes(p)) {
            JsonObject j = new JsonObject();
            j.addProperty("file", c.file().getFileName().toString());
            j.addProperty("time", c.time());
            j.addProperty("title", c.title());
            crashes.add(j);
        }
        o.add("crashes", crashes);
        return o;
    }

    private Response crash(String file) throws IOException {
        Library.Profile p = this.profile();
        // only a plain file name from the crash-reports folder
        if (p == null || !file.matches("[\\w.\\-]+\\.txt")) {
            return Response.error(404, "not found");
        }
        Path f = p.game().resolve("crash-reports").resolve(file);
        if (!Files.isRegularFile(f)) {
            return Response.error(404, "not found");
        }
        return new Response(200, "text/plain; charset=utf-8", Library.tail(f, 400_000).getBytes(StandardCharsets.UTF_8));
    }

    private synchronized JsonObject install(String file) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        Library.Build b = this.library.builds(this.builds).stream().filter(x -> x.file().getFileName().toString().equals(file)).findFirst().orElse(null);
        if (b == null) {
            return fail("noBuild", file);
        }
        if (!Library.accepts(b.jar().minecraft(), p.minecraft())) {
            return fail("wrongMinecraft", p.minecraft());
        }
        if (this.gameRelease(p) > 0) {
            return this.queue(b);
        }
        try {
            boolean changed = this.library.install(b, p);
            this.pending = null;
            if (changed) {
                this.event("Installed V" + b.release() + " in " + p.name(), "V" + b.release() + " installÃ©e dans " + p.name());
            }
            return ok(changed ? "installed" : "already");
        } catch (Library.InUseException e) {
            return this.queue(b);
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
    }

    private JsonObject queue(Library.Build b) {
        this.pending = b;
        this.event("V" + b.release() + " installs as soon as the game closes", "La V" + b.release() + " s'installe dÃ¨s que le jeu se ferme");
        return ok("queued");
    }

    private synchronized JsonObject cancel() {
        if (this.pending != null) {
            this.event("Cancelled installing V" + this.pending.release(), "Installation de la V" + this.pending.release() + " annulÃ©e");
            this.pending = null;
        }
        return ok("cancelled");
    }

    private synchronized JsonObject play() {
        Path exe = this.dawnExe();
        if (exe == null) {
            return fail("noDawn", null);
        }
        Library.Profile p = this.profile();
        String backup = "";
        String backupError = "";
        if (this.autoBackup() && p != null && Files.isDirectory(p.config()) && this.gameRelease(p) == 0) {
            try {
                backup = this.backups.create(p, this.installedRelease(p), Backups.Kind.AUTO).getFileName().toString();
            } catch (IOException e) {
                backupError = String.valueOf(e.getMessage());
                this.event("Could not back up before playing: " + e.getMessage(), "Sauvegarde avant de jouer impossible : " + e.getMessage());
            }
        }
        try {
            new ProcessBuilder(exe.toString()).directory(exe.getParent().toFile()).start();
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
        this.event("Opened Dawn", "Dawn ouvert");
        // with the launch animation on, the page asks to close (/api/quit) once the game is up instead
        boolean animated = !this.settings.has("launchFx") || this.settings.get("launchFx").getAsBoolean();
        if (this.settings.has("closeOnPlay") && this.settings.get("closeOnPlay").getAsBoolean() && !animated) {
            this.quitSoon();
        }
        // what the launch sequence on the page shows, step by step
        JsonObject o = ok("opened");
        o.addProperty("backup", backup);
        o.addProperty("backupError", backupError);
        o.addProperty("autoBackup", this.autoBackup());
        return o;
    }

    /** Closes the launcher 1.5 s from now (after the answer has gone out), unless a build is waiting to install. */
    private synchronized JsonObject quitSoon() {
        if (this.pending != null) {
            return ok("waiting");
        }
        Thread quit = new Thread(() -> {
            try {
                Thread.sleep(1500L);
            } catch (InterruptedException ignored) {
            }
            System.exit(0);
        }, "ZenClient Launcher close");
        quit.setDaemon(true);
        quit.start();
        return ok("closing");
    }

    private synchronized JsonObject toggle(String file, boolean enabled) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        Library.Mod m = this.library.mods(p).stream().filter(x -> x.file().getFileName().toString().equals(file)).findFirst().orElse(null);
        if (m == null) {
            return fail("noMod", file);
        }
        if (m.managed()) {
            return fail("managed", m.jar().name());
        }
        try {
            this.library.setEnabled(m, enabled);
        } catch (Library.InUseException e) {
            return fail("inUse", m.jar().name());
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
        this.event((enabled ? "Switched on " : "Switched off ") + m.jar().name(), m.jar().name() + (enabled ? " activÃ©" : " dÃ©sactivÃ©"));
        return ok(enabled ? "on" : "off");
    }

    private JsonObject open(String what) {
        Library.Profile p = this.profile();
        Path dir = switch (what) {
            case "builds" -> this.builds;
            case "mods" -> p == null ? null : p.mods();
            case "game" -> p == null ? null : p.game();
            case "logs" -> p == null ? null : p.game().resolve("logs");
            case "crashes" -> p == null ? null : p.game().resolve("crash-reports");
            case "config" -> p == null ? null : p.config();
            case "resourcepacks" -> p == null ? null : Modrinth.Kind.RESOURCEPACK.dir(p);
            case "shaderpacks" -> p == null ? null : Modrinth.Kind.SHADER.dir(p);
            case "backups" -> this.backups.folder();
            default -> null;
        };
        if (dir != null && (what.endsWith("packs") || what.equals("backups"))) {
            try {
                Files.createDirectories(dir);
            } catch (IOException ignored) {
            }
        }
        if (dir == null || !Files.isDirectory(dir)) {
            return fail("noFolder", what);
        }
        try {
            new ProcessBuilder("explorer.exe", dir.toString()).start();
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
        return ok("opened");
    }

    private JsonObject companion() {
        Library.Profile p = this.profile();
        String url = p == null ? null : this.companionUrl(p);
        if (url == null) {
            return fail("noCompanion", null);
        }
        openWindow(url);
        return ok("opened");
    }

    // ---- Modrinth ----

    private JsonObject modrinthSearch(Map<String, String> q) {
        Library.Profile p = this.profile();
        int offset;
        try {
            offset = Integer.parseInt(q.getOrDefault("offset", "0"));
        } catch (NumberFormatException e) {
            offset = 0;
        }
        try {
            JsonObject o = this.modrinth.search(q.getOrDefault("q", ""), q.getOrDefault("sort", "relevance"), offset, p == null ? "" : p.minecraft(), Modrinth.Kind.of(q.getOrDefault("type", "mod")));
            o.addProperty("ok", true);
            return o;
        } catch (IOException | RuntimeException e) {
            return fail("offline", e.getMessage());
        }
    }

    private JsonObject modrinthStatus(boolean force) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        try {
            JsonObject o = this.modrinth.status(p, force).deepCopy();
            o.addProperty("ok", true);
            return o;
        } catch (IOException | RuntimeException e) {
            return fail("offline", e.getMessage());
        }
    }

    private JsonObject modrinthInstall(String project, Modrinth.Kind kind) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        if (!project.matches("[\\w\\-]{1,64}")) {
            return fail("noMod", project);
        }
        try {
            List<String> added = this.modrinth.install(project, p, kind);
            if (added.isEmpty()) {
                return ok("already");
            }
            String names = String.join(", ", added);
            this.event("Installed " + names + " from Modrinth (" + kind.folder + ")", "AjoutÃ© depuis Modrinth (" + kind.folder + ") : " + names);
            JsonObject o = ok("installed");
            o.add("added", GSON.toJsonTree(added));
            return o;
        } catch (Modrinth.NoVersionException e) {
            return fail("noVersion", p.minecraft());
        } catch (IOException | RuntimeException e) {
            return fail("offline", e.getMessage());
        }
    }

    private JsonObject modrinthUpdate(String file) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        Library.Mod m = this.library.mods(p).stream().filter(x -> x.file().getFileName().toString().equals(file)).findFirst().orElse(null);
        if (m == null) {
            return fail("noMod", file);
        }
        if (m.managed()) {
            return fail("managed", m.jar().name());
        }
        try {
            String version = this.modrinth.update(m, p);
            if (version == null) {
                return ok("already");
            }
            this.event("Updated " + m.jar().name() + " to " + version, m.jar().name() + " mis Ã  jour en " + version);
            return ok("updated");
        } catch (Library.InUseException e) {
            return fail("inUse", m.jar().name());
        } catch (Modrinth.NoVersionException e) {
            return fail("noVersion", p.minecraft());
        } catch (IOException | RuntimeException e) {
            return fail("offline", e.getMessage());
        }
    }

    // ---- backups ----

    private boolean autoBackup() {
        return !this.settings.has("autoBackup") || this.settings.get("autoBackup").getAsBoolean();
    }

    private int installedRelease(Library.Profile p) {
        return this.library.mods(p).stream().filter(m -> m.zenclient() && m.enabled()).mapToInt(m -> m.jar().release()).findFirst().orElse(0);
    }

    private JsonObject backupsJson() {
        JsonObject o = new JsonObject();
        o.addProperty("folder", this.backups.folder().toString());
        o.addProperty("auto", this.autoBackup());
        o.add("list", GSON.toJsonTree(this.backups.list()));
        return o;
    }

    private JsonObject backupNow() {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        try {
            Path made = this.backups.create(p, this.installedRelease(p), Backups.Kind.MANUAL);
            this.event("Backed up ZenClient's data (" + made.getFileName() + ")", "DonnÃ©es de ZenClient sauvegardÃ©es (" + made.getFileName() + ")");
            return ok("saved");
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
    }

    /** Puts a backup's files back; the data as it is now is saved first (an "undo" backup), and the game must be closed. */
    private synchronized JsonObject restore(String file) {
        Library.Profile p = this.profile();
        if (p == null) {
            return fail("noProfile", null);
        }
        if (this.gameRelease(p) > 0) {
            return fail("gameOpen", null);
        }
        try {
            if (Files.isDirectory(p.config())) {
                this.backups.create(p, this.installedRelease(p), Backups.Kind.UNDO);
            }
            int n = this.backups.restore(file, p);
            this.event("Restored " + n + " files from " + file, n + " fichiers restaurÃ©s depuis " + file);
            JsonObject o = ok("restored");
            o.addProperty("files", n);
            return o;
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
    }

    /** Opens a mod's Modrinth page in the normal browser. */
    private JsonObject link(String slug) {
        if (!slug.matches("[\\w\\-]{1,64}")) {
            return fail("noMod", slug);
        }
        openUrl("https://modrinth.com/mod/" + slug);
        return ok("opened");
    }

    // ---- settings ----

    private void loadSettings() {
        try {
            this.settings = JsonParser.parseString(Files.readString(this.home.resolve("settings.json"))).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            this.settings = new JsonObject();
        }
    }

    private synchronized JsonObject saveSettings(JsonObject body) {
        for (String key : List.of("lang", "profile")) {
            if (body.has(key) && body.get(key).isJsonPrimitive()) {
                this.settings.addProperty(key, body.get(key).getAsString());
            }
        }
        for (String key : List.of("closeOnPlay", "autoBackup", "launchFx", "sounds", "autoInject")) {
            if (body.has(key) && body.get(key).isJsonPrimitive()) {
                this.settings.addProperty(key, body.get(key).getAsBoolean());
            }
        }
        try {
            Files.createDirectories(this.home);
            Files.writeString(this.home.resolve("settings.json"), GSON.toJson(this.settings));
        } catch (IOException e) {
            return fail("io", e.getMessage());
        }
        return ok("saved");
    }

    /** The chosen language, else ZenClient's own (from the profile's config), else the computer's. */
    private String lang() {
        String chosen = Library.str(this.settings, "lang");
        if (chosen.equals("en") || chosen.equals("fr")) {
            return chosen;
        }
        // English unless French was picked in Settings
        return "en";
    }

    // ---- Dawn and the game ----

    private Library.Profile profile() {
        return this.profile(Library.profiles(this.dawn));
    }

    /** The profile picked in Settings, else the one with ZenClient in it, else the one Dawn has selected, else the first. */
    private Library.Profile profile(List<Library.Profile> all) {
        String chosen = Library.str(this.settings, "profile");
        for (Library.Profile p : all) {
            if (p.id().equals(chosen)) {
                return p;
            }
        }
        for (Library.Profile p : all) {
            if (this.library.mods(p).stream().anyMatch(Library.Mod::zenclient)) {
                return p;
            }
        }
        try {
            JsonObject state = JsonParser.parseString(Files.readString(this.dawn.resolve("profile-library-state.local.json"))).getAsJsonObject();
            String selected = Library.str(state, "selectedProfileId");
            for (Library.Profile p : all) {
                if (p.id().equals(selected)) {
                    return p;
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return all.isEmpty() ? null : all.get(0);
    }

    /** The release of the ZenClient running in this profile (from the running.json it writes, V90 and later), or 0. */
    private int gameRelease(Library.Profile p) {
        try {
            JsonObject marker = JsonParser.parseString(Files.readString(p.config().resolve("running.json"))).getAsJsonObject();
            if (alive(marker.get("pid").getAsLong(), "java")) {
                return Math.max(1, marker.has("release") ? marker.get("release").getAsInt() : 1);
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return 0;
    }

    /** What the game's Companion wrote in companion.json (port, token, url), or null when the Companion module is off. */
    private static JsonObject companionInfo(Library.Profile p) {
        try {
            JsonObject info = JsonParser.parseString(Files.readString(p.config().resolve("companion.json"))).getAsJsonObject();
            int port = info.get("port").getAsInt();
            return Library.str(info, "url").startsWith("http://127.0.0.1:" + port + "/") && !Library.str(info, "token").isEmpty() ? info : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** The Companion window's address, when the game is running with the Companion module on. */
    private String companionUrl(Library.Profile p) {
        JsonObject info = companionInfo(p);
        if (info == null) {
            return null;
        }
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), info.get("port").getAsInt()), 150);
            return Library.str(info, "url");
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The Companion tab: /api/companion/x goes to the game's own Companion server as /api/x, with the key the game wrote
     * in companion.json (read for every request, so a restarted game is picked up). The page only ever has the launcher's key.
     */
    private Response companionProxy(Request r) {
        String rest = r.path().substring("/api/companion/".length());
        if (!rest.matches("[a-z]{1,20}")) {
            return Response.error(404, "not found");
        }
        Library.Profile p = this.profile();
        JsonObject info = p == null ? null : companionInfo(p);
        if (info == null) {
            return Response.error(503, "the Companion is not running in the game");
        }
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> e : r.query().entrySet()) {
            query.append(query.length() == 0 ? '?' : '&')
                .append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)).append('=')
                .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + info.get("port").getAsInt() + "/api/" + rest + query))
            .timeout(Duration.ofSeconds(5))
            .header("X-Token", Library.str(info, "token"));
        if (r.method().equals("POST")) {
            b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(r.body()));
        } else {
            b.GET();
        }
        try {
            HttpResponse<byte[]> res = this.local.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Response(res.statusCode(), res.headers().firstValue("content-type").orElse("application/json"), res.body());
        } catch (IOException e) {
            return Response.error(503, "the game's Companion did not answer");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.error(503, "interrupted");
        }
    }

    private boolean dawnRunning() {
        try {
            JsonObject instance = JsonParser.parseString(Files.readString(this.dawn.resolve("dawn-launcher-instance.json"))).getAsJsonObject();
            return alive(instance.get("pid").getAsLong(), "dawn");
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Dawn's exe: where its installer puts it, else what its dawn:// link handler names. Looked up again a minute later if missing. */
    private Path dawnExe() {
        long now = System.currentTimeMillis();
        if (this.dawnExe == null && now - this.dawnExeChecked > 60_000L) {
            this.dawnExeChecked = now;
            String local = System.getenv("LOCALAPPDATA");
            Path standard = local == null ? null : Path.of(local, "Dawn", "Dawn (Feather)", "Dawn (Feather).exe");
            this.dawnExe = standard != null && Files.isRegularFile(standard) ? standard : fromRegistry();
        }
        return this.dawnExe;
    }

    private static Path fromRegistry() {
        try {
            Process p = new ProcessBuilder("reg", "query", "HKCU\\Software\\Classes\\dawn\\shell\\open\\command", "/ve").redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), Charset.defaultCharset());
            Matcher m = Pattern.compile("\"([^\"]+\\.exe)\"").matcher(out);
            if (m.find() && Files.isRegularFile(Path.of(m.group(1)))) {
                return Path.of(m.group(1));
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }

    /** Whether the process is running and its program name contains {@code name} (so a reused process id doesn't count). */
    private static boolean alive(long pid, String name) {
        return ProcessHandle.of(pid)
            .filter(ProcessHandle::isAlive)
            .map(h -> h.info().command().map(c -> c.toLowerCase(Locale.ROOT).contains(name)).orElse(true))
            .orElse(false);
    }

    private synchronized void event(String en, String fr) {
        JsonObject e = new JsonObject();
        e.addProperty("time", LocalTime.now().format(CLOCK));
        e.addProperty("en", en);
        e.addProperty("fr", fr);
        this.events.addFirst(e);
        while (this.events.size() > 30) {
            this.events.removeLast();
        }
    }

    /** Opens the page as its own window (Edge or Chrome app mode), or in the default browser if neither is there. */
    static void openWindow(String url) {
        String[] browsers = {
            System.getenv("ProgramFiles(x86)") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Microsoft\\Edge\\Application\\msedge.exe",
            System.getenv("ProgramFiles") + "\\Google\\Chrome\\Application\\chrome.exe",
            System.getenv("LOCALAPPDATA") + "\\Google\\Chrome\\Application\\chrome.exe"
        };
        for (String browser : browsers) {
            if (Files.isRegularFile(Path.of(browser))) {
                try {
                    new ProcessBuilder(browser, "--app=" + url, url.contains(QUICK) ? "--window-size=1000,660" : "--window-size=1200,780").start();
                    return;
                } catch (IOException ignored) {
                }
            }
        }
        openUrl(url);
    }

    /** Opens an address in the default browser. */
    static void openUrl(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
        } catch (IOException | RuntimeException ignored) {
        }
    }
}
