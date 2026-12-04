package fr.allan.zenclient.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Modrinth's public API (api.modrinth.com/v2, no account needed): search Fabric mods for the profile's Minecraft version,
 * install one with the mods it requires, and find newer versions of installed mods by their file hashes. Downloads only
 * come from Modrinth's CDN and must match the hash Modrinth lists, and a mod whose id is already installed is never added
 * a second time (Fabric refuses to start with two).
 */
final class Modrinth {
    private static final String API = "https://api.modrinth.com/v2";
    private static final String CDN = "https://cdn.modrinth.com/";
    private static final Set<String> SORTS = Set.of("relevance", "downloads", "follows", "newest", "updated");

    /** What Browse can install: Modrinth's project type, the loaders its versions are tagged with, the folder and the file kind. */
    enum Kind {
        MOD("mod", new String[]{"fabric"}, "mods", ".jar"),
        RESOURCEPACK("resourcepack", new String[]{"minecraft"}, "resourcepacks", ".zip"),
        // shader packs run with Iris, which also reads OptiFine-style packs
        SHADER("shader", new String[]{"iris", "optifine"}, "shaderpacks", ".zip");

        final String type;
        final String[] loaders;
        final String folder;
        final String extension;

        Kind(String type, String[] loaders, String folder, String extension) {
            this.type = type;
            this.loaders = loaders;
            this.folder = folder;
            this.extension = extension;
        }

        static Kind of(String type) {
            for (Kind k : values()) {
                if (k.type.equals(type)) {
                    return k;
                }
            }
            return MOD;
        }

        Path dir(Library.Profile p) {
            return p.game().resolve(this.folder);
        }
    }
    private static final long STATUS_MS = 5 * 60_000L;

    /** Modrinth has no version of this project for the profile's Minecraft and Fabric. */
    static final class NoVersionException extends IOException {
        NoVersionException(String project) {
            super(project);
        }
    }

    private final HttpClient http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
    private final Library library;
    private final Map<String, String> hashes = new HashMap<>();
    private String statusKey;
    private long statusTime;
    private JsonObject status;

    Modrinth(Library library) {
        this.library = library;
    }

    // ---- HTTP ----

    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).header("User-Agent", "ZenClientLauncher/" + Launcher.VERSION);
    }

    private JsonElement get(String path) throws IOException {
        return this.send(request(API + path).GET().build());
    }

    private JsonElement post(String path, JsonElement body) throws IOException {
        return this.send(request(API + path).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
    }

    /** The answer as JSON, or null for 404. */
    private JsonElement send(HttpRequest r) throws IOException {
        try {
            HttpResponse<String> res = this.http.send(r, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 404) {
                return null;
            }
            if (res.statusCode() != 200) {
                throw new IOException("Modrinth answered " + res.statusCode());
            }
            return JsonParser.parseString(res.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static JsonArray array(String... values) {
        JsonArray a = new JsonArray();
        for (String v : values) {
            a.add(v);
        }
        return a;
    }

    // ---- search ----

    JsonObject search(String query, String sort, int offset, String minecraft, Kind kind) throws IOException {
        JsonArray facets = new JsonArray();
        if (kind == Kind.MOD) {
            facets.add(array("categories:fabric"));
        } else if (kind == Kind.SHADER) {
            facets.add(array("categories:iris", "categories:optifine"));
        }
        facets.add(array("project_type:" + kind.type));
        if (!minecraft.isEmpty()) {
            facets.add(array("versions:" + minecraft));
        }
        String path = "/search?limit=24&offset=" + Math.max(0, offset)
            + "&index=" + (SORTS.contains(sort) ? sort : "relevance")
            + "&facets=" + enc(facets.toString())
            + (query.isBlank() ? "" : "&query=" + enc(query.trim()));
        JsonObject res = this.get(path).getAsJsonObject();
        JsonObject out = new JsonObject();
        out.add("total", res.get("total_hits"));
        JsonArray hits = new JsonArray();
        for (JsonElement e : res.getAsJsonArray("hits")) {
            JsonObject h = e.getAsJsonObject();
            JsonObject o = new JsonObject();
            for (String k : List.of("project_id", "slug", "title", "description", "author", "downloads", "follows", "date_modified")) {
                if (h.has(k) && !h.get(k).isJsonNull()) {
                    o.add(k, h.get(k));
                }
            }
            String icon = Library.str(h, "icon_url");
            if (icon.startsWith(CDN)) {
                o.addProperty("icon", icon);
            }
            hits.add(o);
        }
        out.add("hits", hits);
        return out;
    }

    // ---- what is installed ----

    /** SHA-1 of a jar, remembered per size and date. */
    private synchronized String sha1(Path file) {
        try {
            String key = file + "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis();
            String h = this.hashes.get(key);
            if (h == null) {
                h = digest(file, "SHA-1");
                this.hashes.put(key, h);
            }
            return h;
        } catch (IOException e) {
            return null;
        }
    }

    private static String digest(Path file, String algorithm) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) {
                md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /**
     * For every mod in the profile that came from Modrinth (matched by its file's hash): its project, its version, and a
     * newer version for this Minecraft and Fabric when there is one. Asked again after 5 minutes, when the mods change, or when forced.
     */
    synchronized JsonObject status(Library.Profile p, boolean force) throws IOException {
        Map<String, Library.Mod> byHash = new LinkedHashMap<>();
        for (Library.Mod m : this.library.mods(p)) {
            String h = m.managed() || m.zenclient() ? null : this.sha1(m.file());
            if (h != null) {
                byHash.put(h, m);
            }
        }
        // resource packs and shader packs only count for "installed" in Browse; updates are for mods
        List<String> packs = new ArrayList<>();
        for (Kind kind : new Kind[]{Kind.RESOURCEPACK, Kind.SHADER}) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(kind.dir(p), "*.zip")) {
                for (Path f : files) {
                    String h = this.sha1(f);
                    if (h != null) {
                        packs.add(h);
                    }
                }
            } catch (IOException ignored) {
            }
        }
        String key = p.minecraft() + "|" + String.join(",", byHash.keySet()) + "|" + String.join(",", packs);
        if (!force && key.equals(this.statusKey) && this.status != null && System.currentTimeMillis() - this.statusTime < STATUS_MS) {
            return this.status;
        }
        JsonArray list = new JsonArray();
        byHash.keySet().forEach(list::add);
        JsonArray all = list.deepCopy();
        packs.forEach(all::add);
        JsonObject files = new JsonObject();
        JsonArray projects = new JsonArray();
        JsonElement known = null;
        if (!all.isEmpty()) {
            JsonObject lookup = new JsonObject();
            lookup.add("hashes", all);
            lookup.addProperty("algorithm", "sha1");
            known = this.post("/version_files", lookup);
            if (known != null) {
                for (String h : packs) {
                    if (known.getAsJsonObject().has(h)) {
                        projects.add(Library.str(known.getAsJsonObject().getAsJsonObject(h), "project_id"));
                    }
                }
            }
        }
        if (!list.isEmpty()) {
            JsonObject body = new JsonObject();
            body.add("hashes", list);
            body.addProperty("algorithm", "sha1");
            JsonElement current = known;
            body.add("loaders", array("fabric"));
            if (!p.minecraft().isEmpty()) {
                body.add("game_versions", array(p.minecraft()));
            }
            JsonElement latest = this.post("/version_files/update", body);
            Map<String, JsonObject> info = this.projects(current);
            for (Map.Entry<String, Library.Mod> e : byHash.entrySet()) {
                JsonObject cur = current != null && current.getAsJsonObject().has(e.getKey()) ? current.getAsJsonObject().getAsJsonObject(e.getKey()) : null;
                if (cur == null) {
                    continue;
                }
                String project = Library.str(cur, "project_id");
                JsonObject o = new JsonObject();
                o.addProperty("project", project);
                o.addProperty("version", Library.str(cur, "version_number"));
                JsonObject pr = info.get(project);
                if (pr != null) {
                    o.addProperty("slug", Library.str(pr, "slug"));
                    o.addProperty("title", Library.str(pr, "title"));
                }
                JsonObject next = latest != null && latest.getAsJsonObject().has(e.getKey()) ? latest.getAsJsonObject().getAsJsonObject(e.getKey()) : null;
                if (next != null && !isRelease(next) && isRelease(cur)) {
                    // on a release, only offer a newer release, not a beta
                    JsonObject release = this.best(project, p.minecraft());
                    next = release != null && isRelease(release) ? release : null;
                }
                if (next != null && !Library.str(next, "id").equals(Library.str(cur, "id")) && newer(next, cur)) {
                    o.addProperty("latest", Library.str(next, "version_number"));
                    o.addProperty("latestId", Library.str(next, "id"));
                    o.addProperty("latestType", Library.str(next, "version_type"));
                }
                files.add(e.getValue().file().getFileName().toString(), o);
                projects.add(project);
            }
        }
        JsonObject out = new JsonObject();
        out.add("files", files);
        out.add("projects", projects);
        this.status = out;
        this.statusKey = key;
        this.statusTime = System.currentTimeMillis();
        return out;
    }

    private static boolean isRelease(JsonObject version) {
        return Library.str(version, "version_type").equals("release");
    }

    /** Only offer an update that was published after the installed version (never a step back). */
    private static boolean newer(JsonObject next, JsonObject current) {
        return Library.str(next, "date_published").compareTo(Library.str(current, "date_published")) > 0;
    }

    /** Slug and title of each project the versions belong to. */
    private Map<String, JsonObject> projects(JsonElement versions) throws IOException {
        Map<String, JsonObject> out = new HashMap<>();
        if (versions == null || versions.getAsJsonObject().isEmpty()) {
            return out;
        }
        Set<String> ids = new HashSet<>();
        for (Map.Entry<String, JsonElement> e : versions.getAsJsonObject().entrySet()) {
            ids.add(Library.str(e.getValue().getAsJsonObject(), "project_id"));
        }
        JsonArray idList = new JsonArray();
        ids.forEach(idList::add);
        JsonElement res = this.get("/projects?ids=" + enc(idList.toString()));
        if (res != null) {
            for (JsonElement e : res.getAsJsonArray()) {
                out.put(Library.str(e.getAsJsonObject(), "id"), e.getAsJsonObject());
            }
        }
        return out;
    }

    private Set<String> installedProjects(Library.Profile p) throws IOException {
        Set<String> out = new HashSet<>();
        for (JsonElement e : this.status(p, false).getAsJsonArray("projects")) {
            out.add(e.getAsString());
        }
        return out;
    }

    // ---- installing ----

    /** The newest release of the project for this profile (a beta only when there is no release), or null. */
    private JsonObject best(String project, String minecraft) throws IOException {
        return this.best(project, minecraft, Kind.MOD);
    }

    private JsonObject best(String project, String minecraft, Kind kind) throws IOException {
        String path = "/project/" + enc(project) + "/version?loaders=" + enc(array(kind.loaders).toString())
            + (minecraft.isEmpty() ? "" : "&game_versions=" + enc(array(minecraft).toString()));
        JsonElement res = this.get(path);
        if (res == null || !res.isJsonArray() || res.getAsJsonArray().isEmpty()) {
            return null;
        }
        for (JsonElement e : res.getAsJsonArray()) {
            if (Library.str(e.getAsJsonObject(), "version_type").equals("release")) {
                return e.getAsJsonObject();
            }
        }
        return res.getAsJsonArray().get(0).getAsJsonObject();
    }

    /**
     * Installs the project's newest version for the profile and the mods it requires that aren't there yet.
     * Returns the names of the mods added (empty when it was already installed).
     */
    synchronized List<String> install(String project, Library.Profile p, Kind kind) throws IOException {
        if (kind != Kind.MOD) {
            return this.installPack(project, p, kind);
        }
        Set<String> have = this.installedProjects(p);
        Set<String> ids = new HashSet<>();
        for (Library.Mod m : this.library.mods(p)) {
            if (!m.jar().id().isEmpty()) {
                ids.add(m.jar().id());
            }
        }
        JsonObject first = this.best(project, p.minecraft());
        if (first == null) {
            throw new NoVersionException(project);
        }
        List<String> added = new ArrayList<>();
        Deque<JsonObject> todo = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        todo.add(first);
        while (!todo.isEmpty() && seen.size() < 30) {
            JsonObject version = todo.poll();
            String pid = Library.str(version, "project_id");
            if (!seen.add(pid) || have.contains(pid)) {
                continue;
            }
            Fetched f = this.fetch(version, p.mods(), ".jar");
            if (f == null) {
                continue;
            }
            Library.Jar jar = this.library.inspect(f.part());
            if (jar != null && ids.contains(jar.id())) {
                // already there under another file name (not from Modrinth, or another version)
                Files.deleteIfExists(f.part());
                continue;
            }
            Files.move(f.part(), f.target());
            if (jar != null) {
                ids.add(jar.id());
            }
            added.add(jar != null ? jar.name() : f.target().getFileName().toString());
            if (!version.has("dependencies") || !version.get("dependencies").isJsonArray()) {
                continue;
            }
            for (JsonElement d : version.getAsJsonArray("dependencies")) {
                JsonObject dep = d.getAsJsonObject();
                if (!Library.str(dep, "dependency_type").equals("required")) {
                    continue;
                }
                String depProject = Library.str(dep, "project_id");
                if (!depProject.isEmpty() && (have.contains(depProject) || seen.contains(depProject))) {
                    continue;
                }
                String depVersion = Library.str(dep, "version_id");
                JsonElement v = !depVersion.isEmpty() ? this.get("/version/" + enc(depVersion)) : depProject.isEmpty() ? null : this.best(depProject, p.minecraft());
                if (v != null && v.isJsonObject()) {
                    todo.add(v.getAsJsonObject());
                }
            }
        }
        this.statusKey = null;
        return added;
    }

    /** A resource pack or shader pack: the newest version's file into resourcepacks/ or shaderpacks/ (packs need nothing else). */
    private List<String> installPack(String project, Library.Profile p, Kind kind) throws IOException {
        JsonObject version = this.best(project, p.minecraft(), kind);
        if (version == null) {
            throw new NoVersionException(project);
        }
        if (this.installedProjects(p).contains(Library.str(version, "project_id"))) {
            return List.of();
        }
        Path dir = kind.dir(p);
        Files.createDirectories(dir);
        Fetched f = this.fetch(version, dir, kind.extension);
        if (f == null) {
            return List.of();
        }
        Files.move(f.part(), f.target());
        this.statusKey = null;
        return List.of(f.target().getFileName().toString());
    }

    /** Replaces an installed mod with its newer Modrinth version; the old jar goes to config/zenclient/launcher/mod-backup. */
    synchronized String update(Library.Mod m, Library.Profile p) throws IOException {
        JsonObject entry = this.status(p, false).getAsJsonObject("files").getAsJsonObject(m.file().getFileName().toString());
        String latestId = entry == null ? "" : Library.str(entry, "latestId");
        if (latestId.isEmpty()) {
            return null;
        }
        JsonElement version = this.get("/version/" + enc(latestId));
        if (version == null || !version.isJsonObject()) {
            throw new NoVersionException(latestId);
        }
        Path mods = p.mods();
        Fetched f = this.fetchAnyName(version.getAsJsonObject(), mods, ".jar");
        Path backup = p.config().resolve("launcher").resolve("mod-backup");
        Files.createDirectories(backup);
        try {
            Files.move(m.file(), backup.resolve(m.file().getFileName().toString()), StandardCopyOption.REPLACE_EXISTING);
        } catch (FileSystemException e) {
            Files.deleteIfExists(f.part());
            throw new Library.InUseException(m.jar().name());
        }
        Path target = m.enabled() ? f.target() : f.target().resolveSibling(f.target().getFileName() + ".disabled");
        Files.move(f.part(), target, StandardCopyOption.REPLACE_EXISTING);
        this.statusKey = null;
        return Library.str(version.getAsJsonObject(), "version_number");
    }

    private record Fetched(Path part, Path target) {
    }

    /** Downloads the version's main file next to where it goes, or null when a file of that name is already there. */
    private Fetched fetch(JsonObject version, Path dir, String extension) throws IOException {
        JsonObject file = primary(version);
        String name = fileName(file, extension);
        Path target = dir.resolve(name);
        if (Files.exists(target) || Files.exists(dir.resolve(name + ".disabled"))) {
            return null;
        }
        return new Fetched(this.download(file, dir.resolve(name + ".part")), target);
    }

    private Fetched fetchAnyName(JsonObject version, Path dir, String extension) throws IOException {
        JsonObject file = primary(version);
        String name = fileName(file, extension);
        return new Fetched(this.download(file, dir.resolve(name + ".part")), dir.resolve(name));
    }

    private static JsonObject primary(JsonObject version) throws IOException {
        JsonArray files = version.has("files") && version.get("files").isJsonArray() ? version.getAsJsonArray("files") : new JsonArray();
        JsonObject pick = null;
        for (JsonElement e : files) {
            JsonObject f = e.getAsJsonObject();
            if (pick == null || f.has("primary") && f.get("primary").getAsBoolean()) {
                pick = f;
            }
        }
        if (pick == null) {
            throw new IOException("that version has no file");
        }
        return pick;
    }

    /** The file name Modrinth gives, kept to plain characters so it can only land in its own folder. */
    private static String fileName(JsonObject file, String extension) throws IOException {
        String name = Library.str(file, "filename").replaceAll("[^\\w.+\\-]", "_");
        if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(extension) || name.startsWith(".")) {
            throw new IOException("not a " + extension + " file: " + name);
        }
        return name;
    }

    private Path download(JsonObject file, Path part) throws IOException {
        String url = Library.str(file, "url");
        if (!url.startsWith(CDN)) {
            throw new IOException("unexpected download address");
        }
        try {
            HttpResponse<Path> res = this.http.send(request(url).GET().build(), HttpResponse.BodyHandlers.ofFile(part));
            if (res.statusCode() != 200) {
                throw new IOException("download answered " + res.statusCode());
            }
            JsonObject hashes = file.has("hashes") && file.get("hashes").isJsonObject() ? file.getAsJsonObject("hashes") : new JsonObject();
            String sha512 = Library.str(hashes, "sha512");
            String sha1 = Library.str(hashes, "sha1");
            boolean ok = !sha512.isEmpty() ? digest(part, "SHA-512").equalsIgnoreCase(sha512) : !sha1.isEmpty() && digest(part, "SHA-1").equalsIgnoreCase(sha1);
            if (!ok) {
                throw new IOException("the download does not match Modrinth's hash");
            }
            return part;
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        } catch (InterruptedException e) {
            Files.deleteIfExists(part);
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
    }
}
