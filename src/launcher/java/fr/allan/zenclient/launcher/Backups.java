package fr.allan.zenclient.launcher;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Backups of ZenClient's own data in a profile (config/zenclient: settings, waypoints, stashes and their snapshots, Seed
 * Diff finds, Sus Chunks, Flipper history and prices...) as zips in the "backups" folder next to the builds, which
 * OneDrive also copies to your other computers. Jar backups, the Flipper's menus.txt log and live-session files are left
 * out. Restoring writes the files back over the current ones and leaves files the backup doesn't have alone.
 */
final class Backups {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final Pattern NAME = Pattern.compile("zenclient-data-[\\w\\-]+\\.zip");
    private static final String INFO = "backup.json";
    private static final int KEEP = 10;

    /** manual: never removed; auto: made on Play; undo: made just before a restore. The last 10 of each of the last two are kept. */
    enum Kind {
        MANUAL(""), AUTO("-auto"), UNDO("-undo");

        final String suffix;

        Kind(String suffix) {
            this.suffix = suffix;
        }
    }

    private final Path folder;

    Backups(Path folder) {
        this.folder = folder;
    }

    Path folder() {
        return this.folder;
    }

    /** What a backup leaves out: what can be rebuilt, a debug log, and files that only matter while the game runs. */
    static boolean skip(String relative) {
        String r = relative.replace('\\', '/');
        return r.startsWith("update/") || r.startsWith("launcher/") || r.equals("companion.json") || r.equals("running.json")
            || r.startsWith("flipper/menus") || r.endsWith(".tmp") || r.equals(INFO);
    }

    synchronized Path create(Library.Profile p, int release, Kind kind) throws IOException {
        Path source = p.config();
        if (!Files.isDirectory(source)) {
            throw new NoSuchFileException(source.toString());
        }
        Files.createDirectories(this.folder);
        String name = "zenclient-data-" + LocalDateTime.now().format(STAMP) + kind.suffix + ".zip";
        Path target = this.folder.resolve(name);
        Path part = this.folder.resolve(name + ".part");
        int count = 0;
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(part))) {
            List<Path> files;
            try (Stream<Path> walk = Files.walk(source)) {
                files = walk.filter(Files::isRegularFile).toList();
            }
            for (Path f : files) {
                String relative = source.relativize(f).toString().replace('\\', '/');
                if (skip(relative)) {
                    continue;
                }
                byte[] bytes;
                try {
                    bytes = Files.readAllBytes(f);
                } catch (IOException e) {
                    // held open by the game right now: left out of this backup
                    continue;
                }
                zip.putNextEntry(new ZipEntry(relative));
                zip.write(bytes);
                zip.closeEntry();
                count++;
            }
            JsonObject info = new JsonObject();
            info.addProperty("created", LocalDateTime.now().withNano(0).toString());
            info.addProperty("profile", p.name());
            info.addProperty("computer", String.valueOf(System.getenv("COMPUTERNAME")));
            info.addProperty("release", release);
            info.addProperty("files", count);
            zip.putNextEntry(new ZipEntry(INFO));
            zip.write(info.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        if (kind != Kind.MANUAL) {
            this.prune(kind);
        }
        return target;
    }

    private void prune(Kind kind) {
        List<Path> mine = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(this.folder, "zenclient-data-*" + kind.suffix + ".zip")) {
            files.forEach(mine::add);
        } catch (IOException e) {
            return;
        }
        // the names start with the date, so name order is age order
        mine.sort(Comparator.comparing((Path f) -> f.getFileName().toString()).reversed());
        for (int i = KEEP; i < mine.size(); i++) {
            try {
                Files.deleteIfExists(mine.get(i));
            } catch (IOException ignored) {
            }
        }
    }

    /** The backups, newest first, each with what its backup.json says (profile, computer, ZenClient release, file count). */
    List<JsonObject> list() {
        List<JsonObject> out = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(this.folder, "zenclient-data-*.zip")) {
            for (Path f : files) {
                String name = f.getFileName().toString();
                if (!NAME.matcher(name).matches()) {
                    continue;
                }
                JsonObject o = new JsonObject();
                o.addProperty("file", name);
                o.addProperty("kind", name.endsWith("-auto.zip") ? "auto" : name.endsWith("-undo.zip") ? "undo" : "manual");
                try {
                    o.addProperty("size", Files.size(f));
                    o.addProperty("time", Files.getLastModifiedTime(f).toMillis());
                    try (ZipFile zip = new ZipFile(f.toFile())) {
                        ZipEntry info = zip.getEntry(INFO);
                        if (info != null) {
                            try (InputStream in = zip.getInputStream(info)) {
                                o.add("info", JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                            }
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    o.addProperty("broken", true);
                }
                out.add(o);
            }
        } catch (IOException ignored) {
        }
        out.sort(Comparator.comparing((JsonObject o) -> o.get("file").getAsString()).reversed());
        return out;
    }

    /** Writes the backup's files over the profile's ZenClient data; returns how many. Only plain names are accepted. */
    synchronized int restore(String name, Library.Profile p) throws IOException {
        if (!NAME.matcher(name).matches()) {
            throw new NoSuchFileException(name);
        }
        Path file = this.folder.resolve(name);
        if (!Files.isRegularFile(file)) {
            throw new NoSuchFileException(name);
        }
        Path target = p.config().toAbsolutePath().normalize();
        Files.createDirectories(target);
        int count = 0;
        try (ZipFile zip = new ZipFile(file.toFile())) {
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                if (e.isDirectory() || skip(e.getName())) {
                    continue;
                }
                Path out = target.resolve(e.getName()).normalize();
                if (!out.startsWith(target) || out.equals(target)) {
                    // a name that would land outside ZenClient's folder
                    continue;
                }
                Files.createDirectories(out.getParent());
                Path part = out.resolveSibling(out.getFileName() + ".restore");
                try (InputStream in = zip.getInputStream(e)) {
                    Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(part, out, StandardCopyOption.REPLACE_EXISTING);
                count++;
            }
        }
        return count;
    }
}
