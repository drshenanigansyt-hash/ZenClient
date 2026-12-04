package fr.allan.zenclient.agent;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Command line side of the injector (needs a JDK, for the attach API):
 * {@code java -cp "ZenClient Agent.jar" fr.allan.zenclient.agent.Attach list}
 * prints one "pid TAB name" line for every running Minecraft client, and
 * {@code ... Attach inject <pid> <zenclient jar>} loads ZenClient into that game.
 */
public final class Attach {
    private Attach() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length >= 1 && args[0].equals("list")) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (VirtualMachineDescriptor d : VirtualMachine.list()) {
                if (isMinecraft(d.displayName()) && seen.add(d.id())) {
                    System.out.println(d.id() + "\t" + d.displayName());
                }
            }

            // Dawn starts the game with -XX:+PerfDisableSharedMem, which hides it from VirtualMachine.list (it can
            // still be attached to by id), so also look at the running processes' command lines. Only the main class is
            // printed: the command line holds the account token.
            ProcessHandle.allProcesses().forEach(h -> {
                String exe = h.info().command().orElse("").toLowerCase();
                if (h.pid() == ProcessHandle.current().pid() || !(exe.endsWith("\\javaw.exe") || exe.endsWith("\\java.exe"))) {
                    return;
                }

                String line = h.info().commandLine().orElse("");
                if (line.isEmpty()) {
                    // The command line is not readable from here: ask the JVM itself (attaching by id works without the perf data)
                    try {
                        VirtualMachine vm = VirtualMachine.attach(String.valueOf(h.pid()));
                        try {
                            line = vm.getSystemProperties().getProperty("sun.java.command", "");
                        } finally {
                            vm.detach();
                        }
                    } catch (Exception | LinkageError ignored) {
                    }
                }

                String name = mainClass(line);
                if (name != null && seen.add(String.valueOf(h.pid()))) {
                    System.out.println(h.pid() + "\t" + name);
                }
            });
        } else if (args.length == 2 && args[0].equals("status")) {
            // ok = ZenClient injected and running, detached = taken out again, empty = never injected
            VirtualMachine vm = VirtualMachine.attach(args[1]);
            try {
                System.out.println("state=" + vm.getSystemProperties().getProperty("zenclient.late.state", ""));
            } finally {
                vm.detach();
            }
        } else if (args.length == 2 && args[0].equals("reattach")) {
            Path agent = Path.of(Attach.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            VirtualMachine vm = VirtualMachine.attach(args[1]);
            String state;
            try {
                vm.loadAgent(agent.toString(), "reattach");
                state = vm.getSystemProperties().getProperty("zenclient.late.state", "");
            } finally {
                vm.detach();
            }

            System.out.println(state.equals("ok") ? "reattached" : state.isEmpty() ? "error: no answer from the game" : state);
            System.exit(state.equals("ok") ? 0 : 4);
        } else if (args.length == 2 && args[0].equals("detach")) {
            Path agent = Path.of(Attach.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            VirtualMachine vm = VirtualMachine.attach(args[1]);
            String state;
            try {
                vm.loadAgent(agent.toString(), "detach");
                state = vm.getSystemProperties().getProperty("zenclient.late.state", "");
            } finally {
                vm.detach();
            }

            System.out.println(state.equals("detached") ? "detached" : state.isEmpty() ? "error: no answer from the game" : state);
            System.exit(state.equals("detached") ? 0 : 4);
        } else if (args.length == 3 && args[0].equals("inject")) {
            Path agent = Path.of(Attach.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(agent) || !new File(args[2]).isFile()) {
                System.err.println("missing jar: " + agent + " or " + args[2]);
                System.exit(2);
            }

            VirtualMachine vm = VirtualMachine.attach(args[1]);
            String state = "";
            try {
                vm.loadAgent(agent.toString(), Path.of(args[2]).toAbsolutePath().toString());
                // The agent leaves what it did in a system property of the game
                // One line each time it changes, for the launcher's progress screen
                String last = "";
                for (int i = 0; i < 400; i++) {
                    var p = vm.getSystemProperties();
                    state = p.getProperty("zenclient.late.state", "");
                    String line = "step=" + p.getProperty("zenclient.late.step", "") + " done=" + p.getProperty("zenclient.late.done", "0") + " total="
                        + p.getProperty("zenclient.late.total", "0") + " mixins=" + p.getProperty("zenclient.late.mixins", "0");
                    if (!line.equals(last)) {
                        System.out.println(line);
                        System.out.flush();
                        last = line;
                    }

                    if (!state.isEmpty() && !state.equals("loading")) {
                        System.out.println("failed=" + p.getProperty("zenclient.late.failed", ""));
                        break;
                    }

                    Thread.sleep(150L);
                }
            } finally {
                vm.detach();
            }

            if (state.equals("ok")) {
                System.out.println("injected");
            } else {
                System.out.println(state.isEmpty() || state.equals("loading") ? "error: no answer from the game" : state);
                System.exit(state.startsWith("present") ? 0 : 4);
            }
        } else {
            System.err.println("usage: Attach list | status <pid> | detach <pid> | inject <pid> <zenclient.jar>");
            System.exit(1);
        }
    }

    private static String mainClass(String commandLine) {
        for (String main : new String[]{"net.fabricmc.loader.impl.launch.knot.KnotClient", "net.fabricmc.devlaunchinjector.Main", "net.minecraft.client.main.Main"}) {
            if (commandLine.contains(main)) {
                return main;
            }
        }

        return null;
    }

    // The Fabric client's main class is KnotClient; the dev game and Dawn's launches both run it
    private static boolean isMinecraft(String name) {
        return name.contains("net.fabricmc.loader.impl.launch.knot.KnotClient")
            || name.contains("net.fabricmc.devlaunchinjector.Main")
            || name.contains("net.minecraft.client.main.Main");
    }

}
