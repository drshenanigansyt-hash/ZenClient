package fr.allan.zenclient.util;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.module.Module;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Crash safety: every call into a module (tick, HUD, ESP collect, world drawing, switching on/off) goes through here, so
 * one broken module switches itself off with a message instead of taking the whole game down.
 */
public final class Safe {
    private static final Logger LOG = LoggerFactory.getLogger("ZenClient");
    private static final Map<String, Long> lastTold = new HashMap<>();
    /** How many times each module failed this session (shown in /zen status). */
    public static final Map<String, Integer> FAILURES = new HashMap<>();

    private Safe() {
    }

    public static void run(Module m, String where, Runnable r) {
        try {
            r.run();
        } catch (OutOfMemoryError e) {
            throw e;
        } catch (Throwable t) {
            fail(m, where, t);
        }
    }

    /** HUD drawing: also undoes any HudLayout move the module left open when it failed. */
    public static void hud(Module m, GuiGraphics g, Runnable r) {
        int depth = HudLayout.depth();
        try {
            r.run();
        } catch (OutOfMemoryError e) {
            throw e;
        } catch (Throwable t) {
            HudLayout.unwind(g, depth);
            fail(m, "HUD", t);
        }
    }

    public static void fail(Module m, String where, Throwable t) {
        FAILURES.merge(m.name, 1, Integer::sum);
        LOG.error("[ZenClient] {} failed ({}) and was switched off", m.name, where, t);
        m.crashOff();
        try {
            Config.save();
        } catch (Throwable ignored) {
        }
        long now = System.currentTimeMillis();
        Long last = lastTold.get(m.name);
        if (last == null || now - last > 3000L) {
            lastTold.put(m.name, now);
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                String why = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
                if (why.length() > 90) {
                    why = why.substring(0, 90) + "...";
                }
                mc.player.displayClientMessage(Component.literal("§c[ZenClient] §f" + Lang.f("%s hit an error and was switched off (%s). Details are in the game log.", Lang.t(m.name), why)), false);
            }
        }
    }
}
