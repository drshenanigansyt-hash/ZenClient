package fr.allan.zenclient.late;

import com.mojang.logging.LogUtils;
import fr.allan.zenclient.ZenClient;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

/** Called by the late injector (see {@code agent/LateAgent}) once ZenClient's classes and hooks are in the running game. */
public final class LateBoot {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile boolean late;
    private static volatile boolean detached;
    private static volatile Runnable detachControl;
    private static volatile Runnable reattachControl;

    private LateBoot() {
    }

    /** True when ZenClient was injected into a running game instead of being loaded by Fabric at start-up. */
    public static boolean isLate() {
        return late;
    }

    /** True once the injector took ZenClient out again: nothing of it runs, and nothing it did is saved. */
    public static boolean isDetached() {
        return detached;
    }

    /**
     * Turns every module off and stops ZenClient's own ticking, key handling and saving (the agent then removes the
     * hooks). The classes stay loaded; there is no way to unload them from a running JVM.
     */
    public static void detach() {
        detached = true;
        Minecraft.getInstance().execute(() -> {
            wasOn.clear();
            for (fr.allan.zenclient.module.Module m : fr.allan.zenclient.module.Modules.ALL) {
                try {
                    if (m.isActive()) {
                        wasOn.add(m);
                    }
                    m.setActive(false);
                } catch (Throwable t) {
                    LOGGER.error("[ZenClient] could not switch off " + m.name, t);
                }
            }

            LOGGER.info("[ZenClient] detached from the running game");
        });
    }

    /**
     * Starts ZenClient on the game's main thread and waits for it, before any hook is put in: the hooks use the modules,
     * so they must exist first.
     */
    public static void init() throws Exception {
        late = true;
        java.util.concurrent.CompletableFuture<Void> done = new java.util.concurrent.CompletableFuture<>();
        Minecraft.getInstance().execute(() -> {
            try {
                ZenClient.lateStart();
                done.complete(null);
            } catch (Throwable t) {
                LOGGER.error("[ZenClient] could not start after injection", t);
                done.completeExceptionally(t);
            }
        });
        done.get(60L, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** One line in chat (or once a world is joined) saying what went in. */
    private static void announce() {
        Minecraft mc = Minecraft.getInstance();
        String failed = System.getProperty("zenclient.late.failed", "");
        String text = fr.allan.zenclient.util.Lang.f(
            "ZenClient V%d injected: %s of %s hooks",
            fr.allan.zenclient.util.Updater.currentRelease(),
            System.getProperty("zenclient.late.done", "?"),
            System.getProperty("zenclient.late.total", "?")
        ) + (failed.isEmpty() ? "" : " (" + fr.allan.zenclient.util.Lang.f("not applied: %s", failed.replace(";", ", ")) + ")");
        if (mc.player != null) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("[ZenClient] " + text), false);
        } else {
            pendingAnnounce = text;
        }
    }

    // said once the player is in a world, when injected on the title screen
    public static volatile String pendingAnnounce;

    /** Called once the hooks are in. */
    /** Set by the agent: how the game itself can detach and re-attach (the /zen commands). */
    public static void control(Runnable detach, Runnable reattach) {
        detachControl = detach;
        reattachControl = reattach;
    }

    /** /zen detach: false when ZenClient was not injected (installed in mods, nothing to take out). */
    public static boolean requestDetach() {
        Runnable r = detachControl;
        if (r == null || detached) {
            return false;
        }
        r.run();
        return true;
    }

    /** /zen reattach: false when there is nothing to put back. */
    public static boolean requestReattach() {
        Runnable r = reattachControl;
        if (r == null || !detached) {
            return false;
        }
        r.run();
        return true;
    }

    // What was on when ZenClient was detached. Re-attaching puts exactly these back: leaving them off was saved to
    // config.json at the next save, which also switched off Interface and with it every animation outside the menu.
    private static final java.util.List<fr.allan.zenclient.module.Module> wasOn = new java.util.ArrayList<>();

    /** The agent put the hooks back: ZenClient ticks, saves and reads keys again, with the modules that were on. */
    public static void reattach() {
        Minecraft.getInstance().execute(() -> {
            detached = false;
            for (fr.allan.zenclient.module.Module m : wasOn) {
                try {
                    m.setActive(true);
                } catch (Throwable t) {
                    LOGGER.error("[ZenClient] could not switch " + m.name + " back on", t);
                }
            }
            LOGGER.info("[ZenClient] re-attached to the running game, {} modules back on", wasOn.size());
            wasOn.clear();
        });
    }

    public static void start() {
        Minecraft.getInstance().execute(() -> {
            LOGGER.info("[ZenClient] injected into the running game");
            announce();
            // ZenClient's sounds, fonts and translations arrive with a resource reload (LatePackHook adds them)
            Minecraft.getInstance().reloadResourcePacks();
        });
    }
}
