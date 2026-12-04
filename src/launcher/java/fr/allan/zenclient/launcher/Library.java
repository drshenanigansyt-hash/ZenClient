package fr.allan.zenclient.launcher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * What the launcher knows from the disk: ZenClient builds in the builds folder, Dawn's profiles and their mods, and the
 * game's logs. Installing a build swaps the ZenClient jar in a profile's mods folder; nothing here talks to Dawn itself.
 */
final class Library {
    private static final Pattern HEADING = Pattern.compile("(?m)^#\\s*V(\\d+)\\s*$");
    private static final Pattern FILE_RELEASE = Pattern.compile("(?i)zenclient-V(\\d+)");
    private static final long MAX_ICON = 200_000L;
    /** FILE_ATTRIBUTE_OFFLINE and FILE_ATTRIBUTE_RECALL_ON_DATA_ACCESS: a OneDrive file that is only in the cloud. */
    private static final int CLOUD_ONLY = 0x1000 | 0x400000;

    /** A jar's fabric.mod.json, plus the release and top changelog section for ZenClient builds. */
    record Jar(String id, String name, String version, String description, JsonElement minecraft, int release,
               List<String> notesEn, List<String> notesFr, String icon) {
    }

    record Build(Path file, Jar jar, long size, long modified, boolean cloud) {
        int release() {
            return this.jar.release();
        }
    }

    record Profile(String id, String name, String minecraft, String loader, Path dir) {
        Path game() {
            return this.dir.resolve(".minecraft");
        }

        Path mods() {
            return this.game().resolve("mods");
        }

        /** ZenClient's own config folder in this profile. */
        Path config() {
            return this.game().resolve("config").resolve("zenclient");
        }
    }

    record Mod(Path file, Jar jar, boolean enabled, boolean managed, long size) {
        boolean zenclient() {
            return "zenclient".equals(this.jar.id());
        }
    }

    /** Moving a jar failed because a program has it open, which for a mod means the game is running. */
    static final class InUseException extends IOException {
        InUseException(String message) {
            super(message);
        }
    }

    private record Cached(long size, long modified, Jar jar) {
    }

    private final Map<Path, Cached> cache = new HashMap<>();

    // ---- jars ----

    /** Reads a jar once per size and date; null if it is not a Fabric mod. Cloud-only files are not read (that would download them). */
    synchronized Jar inspect(Path file) {
        try {
            long size = Files.size(file);
            long modified = Files.getLastModifiedTime(file).toMillis();
            Cached c = this.cache.get(file);
            if (c != null && c.size == size && c.modified == modified) {
                return c.jar;
            }
            Jar jar = read(file);
            this.cache.put(file, new Cached(size, modified, jar));
            return jar;
        } catch (IOException e) {
            return null;
        }
    }

    private static Jar read(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry meta = zip.getEntry("fabric.mod.json");
            if (meta == null) {
                return null;
            }
            JsonObject json = JsonParser.parseString(text(zip, meta)).getAsJsonObject();
            String id = str(json, "id");
            String name = str(json, "name");
            JsonElement minecraft = json.has("depends") && json.get("depends").isJsonObject() ? json.getAsJsonObject("depends").get("minecraft") : null;
            int release = 0;
            List<String> en = List.of();
            List<String> fr = List.of();
            if (id.equals("zenclient")) {
                ZipEntry log = zip.getEntry("assets/zenclient/changelog_en.txt");
                if (log != null) {
                    String t = text(zip, log);
                    release = release(t);
                    en = notes(t);
                }
                ZipEntry logFr = zip.getEntry("assets/zenclient/changelog_fr.txt");
                if (logFr != null) {
                    fr = notes(text(zip, logFr));
                }
                if (release == 0) {
                    release = fileRelease(file);
                }
            }
            return new Jar(id, name.isEmpty() ? id : name, str(json, "version"), str(json, "description"), minecraft, release, en, fr, icon(zip, json.get("icon")));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String text(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static String str(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    static int release(String changelog) {
        Matcher m = HEADING.matcher(changelog);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static int fileRelease(Path file) {
        Matcher m = FILE_RELEASE.matcher(file.getFileName().toString());
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** The bullet lines of the first "# V<n>" section. */
    static List<String> notes(String changelog) {
        List<String> out = new ArrayList<>();
        boolean in = false;
        for (String line : changelog.split("\r?\n")) {
            if (HEADING.matcher(line).matches()) {
                if (in) {
                    break;
                }
                in = true;
            } else if (in && !line.isBlank()) {
                out.add(line.replaceFirst("^\\s*[-*]\\s*", "").trim());
            }
        }
        return out;
    }

    /** The mod's icon as a data: URL (the page's CSP allows those), the size closest to 64 px when there are several. */
    private static String icon(ZipFile zip, JsonElement icon) throws IOException {
        String path = null;
        if (icon != null && icon.isJsonPrimitive()) {
            path = icon.getAsString();
        } else if (icon != null && icon.isJsonObject()) {
            int best = Integer.MAX_VALUE;
            for (Map.Entry<String, JsonElement> e : icon.getAsJsonObject().entrySet()) {
                try {
                    int d = Math.abs(Integer.parseInt(e.getKey()) - 64);
                    if (d < best && e.getValue().isJsonPrimitive()) {
                        best = d;
                        path = e.getValue().getAsString();
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (path == null) {
            return null;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        String type = lower.endsWith(".png") ? "image/png" : lower.endsWith(".jpg") || lower.endsWith(".jpeg") ? "image/jpeg" : lower.endsWith(".gif") ? "image/gif" : null;
        ZipEntry entry = zip.getEntry(path.startsWith("/") ? path.substring(1) : path);
        if (type == null || entry == null || entry.getSize() > MAX_ICON) {
            return null;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] bytes = in.readNBytes((int)MAX_ICON + 1);
            return bytes.length > MAX_ICON ? null : "data:" + type + ";base64," + Base64.getEncoder().encodeToString(bytes);
        }
    }

    static boolean cloudOnly(Path file) {
        try {
            Object a = Files.getAttribute(file, "dos:attributes");
            return a instanceof Integer i && (i & CLOUD_ONLY) != 0;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    // ---- Minecraft versions ----

    /** Whether a fabric.mod.json "minecraft" dependency accepts this version. No dependency, or an unknown version, counts as yes. */
    static boolean accepts(JsonElement wanted, String minecraft) {
        if (wanted == null || minecraft == null || minecraft.isEmpty()) {
            return true;
        }
        if (wanted.isJsonArray()) {
            for (JsonElement e : wanted.getAsJsonArray()) {
                if (accepts(e, minecraft)) {
                    return true;
                }
            }
            return false;
        }
        if (!wanted.isJsonPrimitive()) {
            return true;
        }
        for (String part : wanted.getAsString().trim().split("\\s+")) {
            if (!acceptsOne(part, minecraft)) {
                return false;
            }
        }
        return true;
    }

    private static boolean acceptsOne(String spec, String mc) {
        if (spec.isEmpty() || spec.equals("*")) {
            return true;
        }
        if (spec.startsWith(">=")) {
            return compare(mc, spec.substring(2)) >= 0;
        }
        if (spec.startsWith("<=")) {
            return compare(mc, spec.substring(2)) <= 0;
        }
        if (spec.startsWith(">")) {
            return compare(mc, spec.substring(1)) > 0;
        }
        if (spec.startsWith("<")) {
            return compare(mc, spec.substring(1)) < 0;
        }
        if (spec.startsWith("=")) {
            return compare(mc, spec.substring(1)) == 0;
        }
        if (spec.startsWith("~")) {
            String v = spec.substring(1);
            return compare(mc, v) >= 0 && part(mc, 0) == part(v, 0) && part(mc, 1) == part(v, 1);
        }
        if (spec.startsWith("^")) {
            String v = spec.substring(1);
            return compare(mc, v) >= 0 && part(mc, 0) == part(v, 0);
        }
        if (spec.endsWith(".x") || spec.endsWith(".X") || spec.endsWith(".*")) {
            return mc.startsWith(spec.substring(0, spec.length() - 1));
        }
        return compare(mc, spec) == 0;
    }

    static int compare(String a, String b) {
        String[] x = a.split("[.\\-+]");
        String[] y = b.split("[.\\-+]");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int c = Integer.compare(number(x, i), number(y, i));
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    private static int part(String v, int i) {
        return number(v.split("[.\\-+]"), i);
    }

    private static int number(String[] parts, int i) {
        try {
            return i < parts.length ? Integer.parseInt(parts[i]) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ---- builds ----

    /** ZenClient jars in the folder, newest release first. */
    List<Build> builds(Path folder) {
        List<Build> out = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.jar")) {
            for (Path f : files) {
                if (!f.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("zenclient")) {
                    continue;
                }
                try {
                    long size = Files.size(f);
                    long modified = Files.getLastModifiedTime(f).toMillis();
                    if (cloudOnly(f)) {
                        int release = fileRelease(f);
                        if (release > 0) {
                            out.add(new Build(f, new Jar("zenclient", "ZenClient", "", "", null, release, List.of(), List.of(), null), size, modified, true));
                        }
                        continue;
                    }
                    Jar jar = this.inspect(f);
                    if (jar != null && jar.id().equals("zenclient") && jar.release() > 0) {
                        out.add(new Build(f, jar, size, modified, false));
                    }
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparingInt(Build::release).reversed().thenComparing(Comparator.comparingLong(Build::modified).reversed()));
        return out;
    }

    /** Names, sizes and dates of the jars in a folder, so the page only reloads a list when it changed. */
    static String stamp(Path folder) {
        long h = 17;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path f : files) {
                String n = f.getFileName().toString();
                if (n.endsWith(".jar") || n.endsWith(".disabled")) {
                    h += n.hashCode() * 31L + Files.size(f) * 7L + Files.getLastModifiedTime(f).toMillis();
                }
            }
        } catch (IOException ignored) {
        }
        return Long.toHexString(h);
    }

    // ---- Dawn profiles ----

    static List<Profile> profiles(Path dawn) {
        List<Profile> out = new ArrayList<>();
        try (DirectoryStream<Path> dirs = Files.newDirectoryStream(dawn.resolve("profiles"))) {
            for (Path d : dirs) {
                Path f = d.resolve("profile.json");
                if (!Files.isRegularFile(f)) {
                    continue;
                }
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                    JsonObject p = root.has("profile") && root.get("profile").isJsonObject() ? root.getAsJsonObject("profile") : root;
                    JsonObject loader = p.has("loader") && p.get("loader").isJsonObject() ? p.getAsJsonObject("loader") : null;
                    String id = str(p, "id").isEmpty() ? d.getFileName().toString() : str(p, "id");
                    String name = str(p, "name").isEmpty() ? id : str(p, "name");
                    out.add(new Profile(id, name, str(p, "minecraftVersion"), (str(loader, "kind") + " " + str(loader, "version")).trim(), d));
                } catch (IOException | RuntimeException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparing(p -> p.name().toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Mods Dawn put there itself (its own client mod): they are shown but not switched off. */
    private static Set<String> managed(Profile p) {
        Set<String> out = new HashSet<>();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(p.dir().resolve("dawn-managed-client-mods.json"))).getAsJsonObject();
            JsonArray mods = root.getAsJsonArray("mods");
            for (JsonElement e : mods) {
                if (e.isJsonObject()) {
                    out.add(str(e.getAsJsonObject(), "fileName"));
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return out;
    }

    List<Mod> mods(Profile p) {
        List<Mod> out = new ArrayList<>();
        Set<String> managed = managed(p);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(p.mods())) {
            for (Path f : files) {
                String n = f.getFileName().toString();
                boolean enabled = n.endsWith(".jar");
                if (!enabled && !n.endsWith(".jar.disabled") || !Files.isRegularFile(f)) {
                    continue;
                }
                Jar jar = this.inspect(f);
                if (jar == null) {
                    String base = n.substring(0, n.indexOf(".jar"));
                    jar = new Jar("", base, "", "", null, 0, List.of(), List.of(), null);
                }
                try {
                    out.add(new Mod(f, jar, enabled, managed.contains(n), Files.size(f)));
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparing((Mod m) -> !m.zenclient()).thenComparing(m -> m.jar().name().toLowerCase(Locale.ROOT)));
        return out;
    }

    // ---- installing ----

    /**
     * Puts the build in the profile's mods folder. Every other ZenClient jar there moves to config/zenclient/update/backup
     * first (where the game's own updater keeps them too); if one can't move, the game has it open and nothing changes.
     * Returns false when exactly this build was already the one installed.
     */
    synchronized boolean install(Build b, Profile p) throws IOException {
        Path mods = p.mods();
        Files.createDirectories(mods);
        Path target = mods.resolve(b.file().getFileName().toString());
        List<Mod> zen = this.mods(p).stream().filter(Mod::zenclient).toList();
        if (zen.size() == 1 && zen.get(0).enabled() && zen.get(0).file().equals(target) && zen.get(0).size() == b.size()) {
            return false;
        }
        Path backup = p.config().resolve("update").resolve("backup");
        Files.createDirectories(backup);
        List<Path[]> moved = new ArrayList<>();
        try {
            for (Mod m : zen) {
                Path to = backup.resolve(m.file().getFileName().toString());
                Files.move(m.file(), to, StandardCopyOption.REPLACE_EXISTING);
                moved.add(new Path[]{m.file(), to});
            }
        } catch (FileSystemException e) {
            undo(moved);
            throw new InUseException(e.getFile() == null ? String.valueOf(e.getMessage()) : Path.of(e.getFile()).getFileName().toString());
        }
        Path part = mods.resolve(target.getFileName() + ".part");
        try {
            Files.copy(b.file(), part, StandardCopyOption.REPLACE_EXISTING);
            if (Files.size(part) != Files.size(b.file())) {
                throw new IOException("the copy of " + b.file().getFileName() + " is incomplete");
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            undo(moved);
            throw e;
        }
        // the game's updater swaps a staged jar in when the game closes, which would undo this choice
        Path pending = p.config().resolve("update").resolve("pending");
        if (Files.isDirectory(pending)) {
            try (DirectoryStream<Path> staged = Files.newDirectoryStream(pending, "*.jar")) {
                for (Path s : staged) {
                    Files.deleteIfExists(s);
                }
            }
        }
        return true;
    }

    private static void undo(List<Path[]> moved) {
        for (Path[] m : moved) {
            try {
                Files.move(m[1], m[0], StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
        }
    }

    /** Switches a mod on or off the way Dawn does it, by adding or removing ".disabled". */
    void setEnabled(Mod m, boolean on) throws IOException {
        if (m.enabled() == on) {
            return;
        }
        String n = m.file().getFileName().toString();
        Path to = m.file().resolveSibling(on ? n.substring(0, n.length() - ".disabled".length()) : n + ".disabled");
        try {
            Files.move(m.file(), to);
        } catch (FileSystemException e) {
            if (Files.exists(to)) {
                throw new IOException(to.getFileName() + " already exists");
            }
            throw new InUseException(n);
        }
    }

    // ---- logs ----

    /** The end of a text file (the game keeps latest.log open, but lets others read it). */
    static String tail(Path file, int max) throws IOException {
        try (SeekableByteChannel ch = Files.newByteChannel(file)) {
            long size = ch.size();
            long from = Math.max(0L, size - max);
            ch.position(from);
            ByteBuffer buf = ByteBuffer.allocate((int)(size - from));
            while (buf.hasRemaining() && ch.read(buf) > 0) {
            }
            String s = new String(buf.array(), 0, buf.position(), StandardCharsets.UTF_8);
            if (from > 0L) {
                int nl = s.indexOf('\n');
                s = nl >= 0 ? s.substring(nl + 1) : s;
            }
            return s;
        }
    }

    record Crash(Path file, long time, String title) {
    }

    static List<Crash> crashes(Profile p) {
        List<Crash> out = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(p.game().resolve("crash-reports"), "*.txt")) {
            for (Path f : files) {
                try {
                    out.add(new Crash(f, Files.getLastModifiedTime(f).toMillis(), crashTitle(f)));
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparingLong(Crash::time).reversed());
        return out.size() > 40 ? out.subList(0, 40) : out;
    }

    /** "Description: ..." and the exception line under it. */
    private static String crashTitle(Path f) throws IOException {
        String head;
        try (InputStream in = Files.newInputStream(f)) {
            head = new String(in.readNBytes(8192), StandardCharsets.UTF_8);
        }
        String[] lines = head.split("\r?\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("Description:")) {
                String d = lines[i].substring("Description:".length()).trim();
                for (int j = i + 1; j < lines.length; j++) {
                    if (!lines[j].isBlank()) {
                        return d + " · " + lines[j].trim();
                    }
                }
                return d;
            }
        }
        return "";
    }
}
