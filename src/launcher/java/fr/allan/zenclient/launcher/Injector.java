package fr.allan.zenclient.launcher;

import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.nio.file.StandardCopyOption;
import java.util.HexFormat;
import java.security.NoSuchAlgorithmException;
import java.security.MessageDigest;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads ZenClient into a Minecraft that is already running. The work is done by {@code ZenClient Agent.jar} (next to the
 * builds), which needs a JDK for the JVM attach API: the launcher's own Java may be a JRE, so it looks for one.
 */
final class Injector {
    record Target(long pid, String name) {
    }

    private static final String ATTACH = "fr.allan.zenclient.agent.Attach";
    private static final Pattern JAVA_BASE = Pattern.compile("java\\.base@(\\d+)");
    private final Path folder;
    private volatile Path java;
    private volatile List<Target> cached = List.of();
    private volatile long cachedAt;

    Injector(Path folder) {
        this.folder = folder;
    }

    Path agent() {
        Path p = this.folder.resolve("ZenClient Agent.jar");
        return Files.isRegularFile(p) ? p : bundledAgent();
    }

    // ---- what the launcher carries inside it (bundled/ in its jar), unpacked once into %LOCALAPPDATA%\ZenClient Launcher

    private static volatile Path unpackedAgent;
    private static volatile Path unpackedJava;

    private static Path cache() {
        String base = System.getenv("LOCALAPPDATA");
        return Path.of(base == null ? System.getProperty("java.io.tmpdir") : base, "ZenClient Launcher");
    }

    /** Hash of a bundled file, so a newer launcher unpacks its own copy next to an older one. Null if not bundled. */
    private static String hash(String resource) throws IOException {
        try (InputStream in = Injector.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) > 0; ) {
                md.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(md.digest()).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** ZenClient Agent.jar from inside the launcher, when the folder has none. */
    private static synchronized Path bundledAgent() {
        if (unpackedAgent != null && Files.isRegularFile(unpackedAgent)) {
            return unpackedAgent;
        }
        try {
            String h = hash("/bundled/agent.jar");
            if (h == null) {
                return null;
            }
            Path out = cache().resolve("agent-" + h + ".jar");
            if (!Files.isRegularFile(out)) {
                Files.createDirectories(out.getParent());
                Path temp = Files.createTempFile(out.getParent(), "agent", ".tmp");
                try (InputStream in = Injector.class.getResourceAsStream("/bundled/agent.jar")) {
                    Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(temp, out, StandardCopyOption.REPLACE_EXISTING);
            }
            unpackedAgent = out;
            return out;
        } catch (IOException e) {
            return null;
        }
    }

    /** The trimmed Java with the attach tools from inside the launcher, unpacked on first use. Null if it has none. */
    private static synchronized Path bundledJava() {
        if (unpackedJava != null && Files.isRegularFile(unpackedJava)) {
            return unpackedJava;
        }
        try {
            String h = hash("/bundled/attach-java.zip");
            if (h == null) {
                return null;
            }
            Path dir = cache().resolve("java-" + h);
            Path exe = dir.resolve("bin").resolve("java.exe");
            if (!Files.isRegularFile(exe)) {
                Path temp = cache().resolve("java-" + h + ".part");
                deleteTree(temp);
                Files.createDirectories(temp);
                try (ZipInputStream zip = new ZipInputStream(Injector.class.getResourceAsStream("/bundled/attach-java.zip"))) {
                    for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                        Path target = temp.resolve(e.getName()).normalize();
                        if (!target.startsWith(temp)) {
                            continue;
                        }
                        if (e.isDirectory()) {
                            Files.createDirectories(target);
                        } else {
                            Files.createDirectories(target.getParent());
                            Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
                deleteTree(dir);
                Files.move(temp, dir);
            }
            unpackedJava = Files.isRegularFile(exe) ? exe : null;
            return unpackedJava;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void deleteTree(Path p) throws IOException {
        if (Files.exists(p)) {
            try (var walk = Files.walk(p)) {
                for (Path q : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(q);
                }
            }
        }
    }

    /** A Java that can attach to other JVMs (a JDK), or null. */
    Path java() {
        Path found = this.java;
        if (found == null) {
            for (Path candidate : candidates()) {
                if (candidate == null) {
                    candidate = bundledJava();
                    if (candidate == null) {
                        continue;
                    }
                }
                if (canAttach(candidate)) {
                    found = candidate;
                    this.java = found;
                    break;
                }
            }
        }

        return found;
    }

    private static List<Path> candidates() {
        List<Path> list = new ArrayList<>();
        ProcessHandle.current().info().command().ifPresent(c -> list.add(Path.of(c)));
        String home = System.getenv("JAVA_HOME");
        if (home != null && !home.isBlank()) {
            list.add(Path.of(home, "bin", "java.exe"));
        }

        for (String env : new String[]{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
            String base = System.getenv(env);
            if (base == null) {
                continue;
            }

            for (String vendor : new String[]{"Eclipse Adoptium", "Java", "Microsoft", "Zulu", "Amazon Corretto", "BellSoft", "Semeru", "OpenJDK", "Programs\\Eclipse Adoptium"}) {
                Path dir = Path.of(base, vendor);
                if (Files.isDirectory(dir)) {
                    try (DirectoryStream<Path> kids = Files.newDirectoryStream(dir)) {
                        List<Path> jdks = new ArrayList<>();
                        for (Path kid : kids) {
                            jdks.add(kid.resolve("bin").resolve("java.exe"));
                        }

                        // newest first (the folder names carry the version)
                        jdks.sort(Comparator.comparing((Path p) -> p.getParent().getParent().getFileName().toString()).reversed());
                        list.addAll(jdks);
                    } catch (IOException ignored) {
                    }
                }
            }
        }

        list.add(Path.of("java"));
        // last: the Java the launcher carries (unpacked only when nothing on the PC can attach)
        list.add(null);
        return list;
    }

    private static boolean canAttach(Path java) {
        try {
            if (!java.toString().equals("java") && !Files.isRegularFile(java)) {
                return false;
            }

            // The agent is compiled for Java 21: an older JDK (a JDK 17 left on the PC) would find no game and say nothing
            String modules = run(List.of(java.toString(), "--list-modules"), 20);
            return modules.contains("jdk.attach") && feature(modules) >= 21;
        } catch (IOException | InterruptedException e) {
            return false;
        }
    }

    /** The major Java version from a {@code --list-modules} listing ("java.base@21.0.5"), or 0. */
    private static int feature(String modules) {
        Matcher m = JAVA_BASE.matcher(modules);
        return m.find() ? number(m.group(1)) : 0;
    }

    private static String run(List<String> command, int seconds) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        byte[] out = p.getInputStream().readAllBytes();
        if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("timed out: " + String.join(" ", command));
        }

        return new String(out, StandardCharsets.UTF_8);
    }

    /** The Minecraft clients running now. Kept for 1.5 s so a polling page does not start a JVM per request. */
    synchronized List<Target> targets() {
        Path agent = this.agent();
        Path java = this.java();
        if (agent == null || java == null) {
            return List.of();
        }

        if (System.currentTimeMillis() - this.cachedAt < 1500L) {
            return this.cached;
        }

        List<Target> list = new ArrayList<>();
        try {
            for (String line : run(List.of(java.toString(), "-cp", agent.toString(), ATTACH, "list"), 20).split("\\R")) {
                String[] part = line.split("\t", 2);
                if (part.length == 2 && part[0].matches("\\d+")) {
                    list.add(new Target(Long.parseLong(part[0]), part[1].trim()));
                }
            }
        } catch (IOException | InterruptedException ignored) {
        }

        this.cached = list;
        this.cachedAt = System.currentTimeMillis();
        return list;
    }

    /** The injection now or last: state is idle, running, ok or error; step is loading, hooks, starting or done. */
    record Job(String state, long pid, String step, int done, int total, int mixins, String message, String failed) {
    }

    // What this launcher did to each game: injected, or detached again (after which the game must restart to inject)
    private final java.util.Map<Long, String> states = new java.util.concurrent.ConcurrentHashMap<>();

    String stateOf(long pid) {
        return this.states.getOrDefault(pid, "");
    }

    /** Puts ZenClient back into a game it was detached from (same game, no restart). Returns why not, or null. */
    synchronized String reattach(long pid) {
        Path agent = this.agent();
        Path java = this.java();
        if (agent == null || java == null) {
            return "The injector is not available";
        }

        if (!this.stateOf(pid).equals("detached") || this.targets().stream().noneMatch(t -> t.pid() == pid)) {
            return "ZenClient was not detached from that game by this launcher";
        }

        try {
            String out = run(List.of(java.toString(), "-cp", agent.toString(), ATTACH, "reattach", String.valueOf(pid)), 60).trim();
            if (out.endsWith("reattached")) {
                this.states.put(pid, "injected");
                return null;
            }

            String[] lines = out.split("\\R");
            return lines[lines.length - 1];
        } catch (IOException | InterruptedException e) {
            return e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    /** Takes ZenClient out of a game this launcher injected: modules off, hooks removed. Returns why not, or null. */
    synchronized String detach(long pid) {
        Path agent = this.agent();
        Path java = this.java();
        if (agent == null || java == null) {
            return "The injector is not available";
        }

        if (!this.stateOf(pid).equals("injected") || this.targets().stream().noneMatch(t -> t.pid() == pid)) {
            return "ZenClient was not injected into that game by this launcher";
        }

        try {
            String out = run(List.of(java.toString(), "-cp", agent.toString(), ATTACH, "detach", String.valueOf(pid)), 60).trim();
            if (out.endsWith("detached")) {
                this.states.put(pid, "detached");
                return null;
            }

            String[] lines = out.split("\\R");
            return lines[lines.length - 1];
        } catch (IOException | InterruptedException e) {
            return e.getMessage() == null ? e.toString() : e.getMessage();
        }
    }

    private volatile Job job = new Job("idle", 0, "", 0, 0, 0, "", "");

    Job job() {
        return this.job;
    }

    /** Starts injecting in the background (the page watches {@link #job}); returns why not, or null when it started. */
    synchronized String start(long pid, Path build) {
        Path agent = this.agent();
        Path java = this.java();
        if (agent == null) {
            return "ZenClient Agent.jar is missing from the ZenClient folder";
        }

        if (java == null) {
            return "Needs a Java 21+ JDK (with the attach tools): install one such as Eclipse Temurin 21";
        }

        if (this.job.state().equals("running")) {
            return "An injection is already running";
        }

        // Only a game this launcher listed, never any other process
        if (this.targets().stream().noneMatch(t -> t.pid() == pid)) {
            return "That Minecraft is not running any more";
        }

        this.job = new Job("running", pid, "", 0, 0, 0, "", "");
        Thread thread = new Thread(() -> this.run(pid, build, agent, java), "ZenClient inject");
        thread.setDaemon(true);
        thread.start();
        return null;
    }

    private void run(long pid, Path build, Path agent, Path java) {
        String text = "";
        String failed = "";
        try {
            Process p = new ProcessBuilder(java.toString(), "-cp", agent.toString(), ATTACH, "inject", String.valueOf(pid), build.toString()).redirectErrorStream(true).start();
            Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(90_000L);
                    p.destroyForcibly();
                } catch (InterruptedException ignored) {
                }
            }, "ZenClient inject watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
            try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("step=")) {
                        String step = "";
                        int done = 0;
                        int total = 0;
                        int mixins = 0;
                        for (String part : line.split(" ")) {
                            String[] kv = part.split("=", 2);
                            if (kv.length == 2) {
                                switch (kv[0]) {
                                    case "step" -> step = kv[1];
                                    case "done" -> done = number(kv[1]);
                                    case "total" -> total = number(kv[1]);
                                    case "mixins" -> mixins = number(kv[1]);
                                    default -> {
                                    }
                                }
                            }
                        }

                        this.job = new Job("running", pid, step, done, total, mixins, "", "");
                    } else if (line.startsWith("failed=")) {
                        failed = line.substring(7);
                    } else if (!line.isEmpty()) {
                        text = line;
                    }
                }
            }

            p.waitFor(10, TimeUnit.SECONDS);
            watchdog.interrupt();
        } catch (IOException | InterruptedException e) {
            text = e.getMessage() == null ? e.toString() : e.getMessage();
        }

        this.cachedAt = 0L;
        Job last = this.job;
        boolean ok = text.equals("injected") || text.startsWith("present");
        if (text.equals("injected")) {
            this.states.put(pid, "injected");
        }

        this.job = new Job(ok ? "ok" : "error", pid, ok ? "done" : last.step(), last.done(), last.total(), last.mixins(), text.isEmpty() ? "no answer from the game" : text, failed);
    }

    private static int number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
