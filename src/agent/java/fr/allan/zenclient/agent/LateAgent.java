package fr.allan.zenclient.agent;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.ProtectionDomain;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Loads ZenClient into a Minecraft that is already running (Fabric). Attached with the JDK attach API, it
 * <ol>
 * <li>adds the ZenClient jar to Fabric's class loader,</li>
 * <li>reads the jar's compiled mixins and puts each of their injections into the game's already loaded classes with
 * {@link Weaver} (real mixins cannot be used: they add members, and a loaded class cannot get any),</li>
 * <li>starts ZenClient on the game's main thread.</li>
 * </ol>
 */
public final class LateAgent implements ClassFileTransformer {
    private static boolean attached;
    private static boolean detached;
    private static LateAgent current;
    private static Instrumentation instrumentation;
    private static ClassLoader gameLoader;
    private static Path logFile;
    private final ClassLoader knot;
    final Hierarchy hierarchy;
    final Weaver weaver;
    final Map<String, List<Hook>> byTarget = new HashMap<>();
    final Set<String> mixinClasses = new HashSet<>();
    // Off until ZenClient has started: a hook that runs before its modules exist would crash the game
    private volatile boolean weaving;

    LateAgent(ClassLoader knot) {
        this.knot = knot;
        this.hierarchy = new Hierarchy(knot);
        this.weaver = new Weaver(this.hierarchy, LateAgent::log);
    }

    public static synchronized void agentmain(String args, Instrumentation inst) {
        try {
            logFile = Path.of(System.getProperty("user.dir"), "logs", "zenclient-late.log");
            if ("detach".equals(args)) {
                detach();
                return;
            }

            if ("reattach".equals(args)) {
                reattach();
                return;
            }

            System.setProperty(STATE, "loading");
            start(args, inst);
        } catch (Throwable t) {
            log("ZenClient could not be loaded", t);
            if (attached) {
                // ZenClient is half started in this game now (some of it registered, its tick loop maybe not)
                failure = String.valueOf(root(t));
            }
            System.setProperty(STATE, "error: " + root(t) + " (full report: logs\\zenclient-late.log in the game folder)");
        }
    }

    /** Why the injection into this game failed after it had started changing it, or null. */
    private static String failure;

    /** The real failure under the reflection / future wrappers (InvocationTargetException says nothing by itself). */
    private static Throwable root(Throwable t) {
        while ((t instanceof java.lang.reflect.InvocationTargetException || t instanceof java.util.concurrent.ExecutionException
            || t instanceof ExceptionInInitializerError) && t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }

    /**
     * What the game lacks for this ZenClient jar (its fabric.mod.json: the Minecraft version, Fabric API), or null. Checked
     * before anything is changed: a game without Fabric API, or another Minecraft version, fails deep inside ZenClient's start.
     */
    private static String missing(String jarPath) {
        try {
            String meta;
            try (JarFile jar = new JarFile(jarPath)) {
                meta = new String(jar.getInputStream(jar.getEntry("fabric.mod.json")).readAllBytes(), StandardCharsets.UTF_8);
            }
            Class<?> loader = Class.forName("net.fabricmc.loader.api.FabricLoader", true, ClassLoader.getSystemClassLoader());
            Object instance = loader.getMethod("getInstance").invoke(null);
            java.lang.reflect.Method mod = loader.getMethod("getModContainer", String.class);
            Matcher depends = Pattern.compile("\"depends\"\\s*:\\s*\\{([^}]*)\\}").matcher(meta);
            String deps = depends.find() ? depends.group(1) : "";
            if (deps.contains("\"fabric-api\"") && !((java.util.Optional<?>)mod.invoke(instance, "fabric-api")).isPresent()) {
                return "this game has no Fabric API: put fabric-api (for its Minecraft version) in the game's mods folder, restart the game, then inject";
            }
            Matcher mc = Pattern.compile("\"minecraft\"\\s*:\\s*\"[~^>=]*([0-9][0-9.]*)\"").matcher(deps);
            java.util.Optional<?> game = (java.util.Optional<?>)mod.invoke(instance, "minecraft");
            if (mc.find() && game.isPresent()) {
                // through the public API interfaces: the implementation classes are not all public
                ClassLoader system = ClassLoader.getSystemClassLoader();
                Object metadata = Class.forName("net.fabricmc.loader.api.ModContainer", true, system).getMethod("getMetadata").invoke(game.get());
                Object version = Class.forName("net.fabricmc.loader.api.metadata.ModMetadata", true, system).getMethod("getVersion").invoke(metadata);
                String have = String.valueOf(Class.forName("net.fabricmc.loader.api.Version", true, system).getMethod("getFriendlyString").invoke(version));
                if (!have.equals(mc.group(1))) {
                    return "this ZenClient is for Minecraft " + mc.group(1) + ", but this game is Minecraft " + have;
                }
            }
        } catch (Throwable t) {
            // the check itself could not run: go on, and a real problem shows when ZenClient starts
            log("Could not check the game's mods", t);
        }
        return null;
    }

    /** What happened, for whoever attached us to read (Attach reads it from the game's system properties). */
    static final String STATE = "zenclient.late.state";

    /** Progress for whoever attached us (the launcher shows it): step is loading, hooks, starting or done. */
    private static void step(String step) {
        System.setProperty("zenclient.late.step", step);
    }

    private void count() {
        System.setProperty("zenclient.late.done", String.valueOf(this.weaver.applied.size()));
    }

    static void log(String text) {
        String line = "[" + LocalTime.now().withNano(0) + "] " + text;
        System.err.println("[ZenClient Late] " + text);
        try {
            if (logFile != null) {
                Files.createDirectories(logFile.getParent());
                Files.writeString(logFile, line + System.lineSeparator(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
        } catch (IOException ignored) {
        }
    }

    static void log(String text, Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        log(text + "\n" + w);
    }

    /**
     * Takes ZenClient out of the running game: modules off and ticking stopped ({@code LateBoot.detach}), then the
     * transformer is removed and every hooked class is retransformed, which gives back the game's original code.
     * ZenClient's classes stay loaded (a JVM cannot unload them), idle.
     */
    private static synchronized void detach() throws Exception {
        if (!attached || current == null) {
            System.setProperty(STATE, "error: ZenClient is not injected in this game");
            return;
        }

        if (detached) {
            System.setProperty(STATE, "detached");
            return;
        }

        System.setProperty(STATE, "detaching");
        Class.forName("fr.allan.zenclient.late.LateBoot", true, gameLoader).getMethod("detach").invoke(null);
        instrumentation.removeTransformer(current);
        int done = 0;
        for (Class<?> c : instrumentation.getAllLoadedClasses()) {
            if (c.getClassLoader() == gameLoader && current.byTarget.containsKey(c.getName().replace('.', '/')) && instrumentation.isModifiableClass(c)) {
                try {
                    instrumentation.retransformClasses(c);
                    done++;
                } catch (Throwable t) {
                    log("Could not restore " + c.getName(), t);
                }
            }
        }

        detached = true;
        log("Detached: " + done + " classes back to the game's own code");
        System.setProperty(STATE, "detached");
    }

    /**
     * Puts ZenClient back after a detach, in the same game: its classes never left, so the transformer goes back on,
     * the hooked classes are retransformed again, and ZenClient ticks, saves and handles keys again (modules stay off
     * until switched on).
     */
    private static synchronized void reattach() throws Exception {
        if (!attached || current == null) {
            System.setProperty(STATE, "error: ZenClient is not injected in this game");
            return;
        }

        if (!detached) {
            System.setProperty(STATE, "ok");
            return;
        }

        instrumentation.addTransformer(current, true);
        current.weaving = true;
        int done = 0;
        for (Class<?> c : instrumentation.getAllLoadedClasses()) {
            if (c.getClassLoader() == gameLoader && current.byTarget.containsKey(c.getName().replace('.', '/')) && instrumentation.isModifiableClass(c)) {
                try {
                    instrumentation.retransformClasses(c);
                    done++;
                } catch (Throwable t) {
                    log("Could not hook " + c.getName() + " again", t);
                }
            }
        }

        Class.forName("fr.allan.zenclient.late.LateBoot", true, gameLoader).getMethod("reattach").invoke(null);
        detached = false;
        log("Re-attached: " + done + " classes hooked again");
        System.setProperty(STATE, "ok");
    }

    /** "ItemEntityRendererMixin.lieFlat" for the report of hooks that did not go in. */
    private static String hookName(Hook h) {
        String mixin = h.mixin.substring(h.mixin.lastIndexOf('/') + 1);
        return mixin + "." + h.handlerName.replace("zenclient$", "");
    }

    private static void start(String jarPath, Instrumentation inst) throws Exception {
        if (detached) {
            System.setProperty(STATE, "present: ZenClient was detached from this game: use Re-attach (or /zen reattach) to put it back");
            return;
        }

        if (failure != null) {
            // not "present": the launcher would show that as a success, and the menu key would do nothing
            System.setProperty(STATE, "error: the last injection into this game failed (" + failure + "): close Minecraft, start it again, then inject");
            return;
        }

        if (attached) {
            log("ZenClient is already loaded in this game");
            System.setProperty(STATE, "present: ZenClient was already injected into this game");
            return;
        }

        if (jarPath == null || !Files.isRegularFile(Path.of(jarPath))) {
            throw new IllegalArgumentException("ZenClient jar not found: " + jarPath);
        }

        ClassLoader knot = null;
        for (Class<?> c : inst.getAllLoadedClasses()) {
            String n = c.getName();
            if (n.equals("net.minecraft.client.Minecraft") || n.equals("net.minecraft.class_310")) {
                knot = c.getClassLoader();
                break;
            }
        }

        if (knot == null) {
            throw new IllegalStateException("This is not a Fabric Minecraft client");
        }

        if (modInstalled()) {
            log("ZenClient is already installed in this game's mods folder: nothing to inject");
            System.setProperty(STATE, "present: ZenClient is already installed in this game's mods folder");
            return;
        }

        String missing = missing(jarPath);
        if (missing != null) {
            log("Not injected: " + missing);
            System.setProperty(STATE, "error: " + missing);
            return;
        }

        attached = true;
        step("loading");
        // A copy, so the game does not keep the original open (OneDrive and the builds could not replace it)
        Path copy = Files.createTempFile("zenclient-late-", ".jar");
        Files.copy(Path.of(jarPath), copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        copy.toFile().deleteOnExit();
        jarPath = copy.toString();
        System.setProperty("zenclient.late.jar", jarPath);
        log("Loading " + jarPath);
        Class<?> base = Class.forName("net.fabricmc.loader.impl.launch.FabricLauncherBase", true, ClassLoader.getSystemClassLoader());
        Object launcher = base.getMethod("getLauncher").invoke(null);
        base.getMethod("addToClassPath", Path.class, String[].class).invoke(launcher, Path.of(jarPath), new String[0]);
        LateAgent agent = new LateAgent(knot);
        current = agent;
        instrumentation = inst;
        gameLoader = knot;
        agent.readMixins(jarPath, "zenclient.mixins.json", "client");
        agent.readMixins(jarPath, "zenclient.late.json", "mixins");
        System.setProperty("zenclient.late.mixins", String.valueOf(agent.mixinClasses.size()));
        int total = 0;
        for (List<Hook> hooks : agent.byTarget.values()) {
            total += hooks.size();
        }

        System.setProperty("zenclient.late.total", String.valueOf(total));
        step("hooks");
        // The transformer first only rewrites the mixin classes as they load; ZenClient starts (modules, settings,
        // config) on the game's thread, and only then are the game's classes hooked
        inst.addTransformer(agent, true);
        Class<?> boot = Class.forName("fr.allan.zenclient.late.LateBoot", true, knot);
        boot.getMethod("init").invoke(null);
        agent.weaving = true;

        int done = 0;
        int failed = 0;
        for (Class<?> c : inst.getAllLoadedClasses()) {
            if (c.getClassLoader() == knot && agent.byTarget.containsKey(c.getName().replace('.', '/')) && inst.isModifiableClass(c)) {
                try {
                    inst.retransformClasses(c);
                    done++;
                    agent.count();
                } catch (Throwable t) {
                    failed++;
                    log("Could not change " + c.getName(), t);
                }
            }
        }

        log("Changed " + done + " loaded classes (" + failed + " failed), " + (agent.byTarget.size() - done) + " more are changed as the game loads them");
        // Load the classes that were not loaded yet now, so a hook that does not verify shows up here and not as a crash later
        for (String target : agent.byTarget.keySet()) {
            try {
                Class.forName(target.replace('/', '.'), true, knot);
            } catch (Throwable t) {
                log("Could not load " + target, t);
            }
        }

        List<String> notApplied = new ArrayList<>();
        for (List<Hook> hooks : agent.byTarget.values()) {
            for (Hook h : hooks) {
                if (h.require && !agent.weaver.applied.containsKey(h)) {
                    log("NOT APPLIED: " + h);
                    String name = hookName(h);
                    if (!notApplied.contains(name)) {
                        notApplied.add(name);
                    }
                }
            }
        }

        // for the launcher and /zen status: which hooks did not go in (usually another mod changed that code)
        System.setProperty("zenclient.late.failed", String.join(";", notApplied));

        agent.count();
        step("starting");
        // /zen detach and /zen reattach in the game call back in here
        boot.getMethod("control", Runnable.class, Runnable.class).invoke(null, (Runnable)() -> {
            try {
                detach();
            } catch (Exception e) {
                log("Detach from the game failed", e);
            }
        }, (Runnable)() -> {
            try {
                reattach();
            } catch (Exception e) {
                log("Re-attach from the game failed", e);
            }
        });
        boot.getMethod("start").invoke(null);
        step("done");
        System.setProperty(STATE, "ok");
    }

    // Fabric knows a mod from the mods folder by its id; the injected jar is never registered as one
    private static boolean modInstalled() {
        try {
            Class<?> loader = Class.forName("net.fabricmc.loader.api.FabricLoader", true, ClassLoader.getSystemClassLoader());
            Object instance = loader.getMethod("getInstance").invoke(null);
            return ((java.util.Optional<?>)loader.getMethod("getModContainer", String.class).invoke(instance, "zenclient")).isPresent();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    void readMixins(String jarPath, String configName, String key) throws IOException {
        try (JarFile jar = new JarFile(jarPath)) {
            String config = new String(jar.getInputStream(jar.getEntry(configName)).readAllBytes(), StandardCharsets.UTF_8);
            Matcher pkg = Pattern.compile("\"package\"\\s*:\\s*\"([^\"]+)\"").matcher(config);
            String pack = pkg.find() ? pkg.group(1).replace('.', '/') : "";
            Matcher client = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(config);
            if (!client.find()) {
                throw new IOException(configName + " has no \"" + key + "\" list");
            }

            Matcher names = Pattern.compile("\"([^\"]+)\"").matcher(client.group(1));
            while (names.find()) {
                String name = pack + "/" + names.group(1).replace('.', '/');
                try (InputStream in = jar.getInputStream(jar.getEntry(name + ".class"))) {
                    MixinReader.Mixin mixin = MixinReader.read(in.readAllBytes());
                    if (mixin != null && !mixin.isInterface()) {
                        this.mixinClasses.add(mixin.name());
                        for (Hook h : mixin.hooks()) {
                            for (String target : h.targets) {
                                this.byTarget.computeIfAbsent(target, k -> new ArrayList<>()).add(h);
                            }
                        }
                    }
                }
            }
        }

        int hooks = 0;
        for (List<Hook> list : this.byTarget.values()) {
            hooks += list.size();
        }

        log("Read " + this.mixinClasses.size() + " mixins so far, " + hooks + " hooks on " + this.byTarget.size() + " classes (" + configName + ")");
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
        if (name == null || loader != this.knot) {
            return null;
        }

        try {
            if (this.mixinClasses.contains(name)) {
                return HandlerRewriter.rewrite(bytes, this.hierarchy, LateAgent::log);
            }

            List<Hook> hooks = this.byTarget.get(name);
            if (hooks != null && this.weaving) {
                byte[] woven = this.weaver.weave(bytes, hooks);
                if (woven != null) {
                    this.count();
                    log("Hooked " + name.substring(name.lastIndexOf('/') + 1) + " (" + hooks.size() + ")");
                }

                return woven;
            }
        } catch (Throwable t) {
            log("Left " + name + " unchanged", t);
        }

        return null;
    }
}
