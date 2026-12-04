package fr.allan.zenclient.agent;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/**
 * Tries the late injector without a game: {@code java -cp "ZenClient Agent.jar" fr.allan.zenclient.agent.DryRun <game jar> <zenclient jar>}
 * weaves every hook of the ZenClient jar into the classes of the game jar and reports the hooks that found nothing to
 * hook, classes that could not be rewritten and rewritten methods whose stack or locals do not add up. Use the game jar
 * with the same names as the ZenClient jar (intermediary for a release jar, Mojang names for a dev jar).
 */
public final class DryRun {
    private DryRun() {
    }

    public static void main(String[] args) throws Exception {
        URLClassLoader game = new URLClassLoader(new URL[]{Path.of(args[0]).toUri().toURL()}, null);
        LateAgent agent = new LateAgent(game);
        agent.readMixins(args[1], "zenclient.mixins.json", "client");
        agent.readMixins(args[1], "zenclient.late.json", "mixins");
        int problems = 0;
        int woven = 0;
        for (var entry : agent.byTarget.entrySet()) {
            URL url = game.getResource(entry.getKey() + ".class");
            if (url == null) {
                System.out.println("MISSING CLASS " + entry.getKey());
                problems++;
                continue;
            }

            byte[] bytes;
            try (var in = url.openStream()) {
                bytes = in.readAllBytes();
            }

            try {
                byte[] out = agent.weaver.weave(bytes, entry.getValue());
                if (out == null) {
                    continue;
                }

                woven++;
                ClassNode cn = new ClassNode();
                new ClassReader(out).accept(cn, 0);
                for (MethodNode mn : cn.methods) {
                    if (mn.instructions.size() > 0) {
                        try {
                            new Analyzer<>(new BasicVerifier()).analyze(cn.name, mn);
                        } catch (Exception e) {
                            System.out.println("BAD CODE " + cn.name + "." + mn.name + mn.desc + ": " + e.getMessage());
                            problems++;
                        }
                    }
                }
            } catch (Throwable t) {
                System.out.println("WEAVE FAILED " + entry.getKey() + ": " + t);
                problems++;
            }
        }

        // The mixin classes as HandlerRewriter turns them into static handlers (with the @Inject guards)
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(args[1])) {
            for (String name : agent.mixinClasses) {
                byte[] out = HandlerRewriter.rewrite(jar.getInputStream(jar.getEntry(name + ".class")).readAllBytes(), agent.hierarchy, System.out::println);
                ClassNode cn = new ClassNode();
                new ClassReader(out).accept(cn, 0);
                for (MethodNode mn : cn.methods) {
                    if (mn.instructions.size() > 0) {
                        try {
                            new Analyzer<>(new BasicVerifier()).analyze(cn.name, mn);
                        } catch (Exception e) {
                            System.out.println("BAD HANDLER " + cn.name + "." + mn.name + mn.desc + ": " + e.getMessage());
                            problems++;
                        }
                    }
                }
            }
        }

        for (List<Hook> hooks : agent.byTarget.values()) {
            for (Hook h : hooks) {
                if (!agent.weaver.applied.containsKey(h)) {
                    System.out.println((h.require ? "NOT APPLIED " : "not applied (optional) ") + h);
                    if (h.require) {
                        problems++;
                    }
                }
            }
        }

        // The mixin classes themselves, as Knot would load them
        try (JarFile jar = new JarFile(args[1])) {
            for (String mixin : agent.mixinClasses) {
                try (var in = jar.getInputStream(jar.getEntry(mixin + ".class"))) {
                    byte[] out = HandlerRewriter.rewrite(in.readAllBytes(), agent.hierarchy, s -> System.out.println("  note: " + s));
                    ClassNode cn = new ClassNode();
                    new ClassReader(out).accept(cn, 0);
                    for (MethodNode mn : cn.methods) {
                        if (mn.instructions.size() > 0) {
                            try {
                                new Analyzer<>(new BasicVerifier()).analyze(cn.name, mn);
                            } catch (Exception e) {
                                System.out.println("BAD HANDLER " + cn.name + "." + mn.name + mn.desc + ": " + e.getMessage());
                                problems++;
                            }
                        }
                    }
                } catch (Throwable t) {
                    System.out.println("REWRITE FAILED " + mixin + ": " + t);
                    problems++;
                }
            }
        }

        System.out.println(woven + " classes woven, " + agent.mixinClasses.size() + " mixin classes rewritten, " + problems + " problems");
        Files.deleteIfExists(Path.of("dryrun.tmp"));
        System.exit(problems == 0 ? 0 : 1);
    }
}
