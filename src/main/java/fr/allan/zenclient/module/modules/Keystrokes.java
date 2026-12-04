package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class Keystrokes extends Module {
    private static final int KEY = 20;
    private static final int GAP = 2;
    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private final Map<String, Float> glow = new HashMap<>();
    private long lastFrame;

    public Keystrokes() {
        super("Keystrokes", "Shows the keys you press and your clicks per second.", Category.HUD);
    }

    public void leftClick() {
        this.leftClicks.addLast(System.currentTimeMillis());
    }

    public void rightClick() {
        this.rightClicks.addLast(System.currentTimeMillis());
    }

    public int leftCps() {
        return cps(this.leftClicks, System.currentTimeMillis());
    }

    private static int cps(Deque<Long> clicks, long now) {
        while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000L) {
            clicks.pollFirst();
        }

        return clicks.size();
    }

    private void key(GuiGraphics g, Theme t, String id, Component label, boolean down, int x, int y, int w, int h, float dt) {
        float v = this.glow.getOrDefault(id, 0.0F);
        v = down ? 1.0F : Math.max(0.0F, v - dt * 5.0F);
        this.glow.put(id, v);
        Draw.bordered(g, x, y, x + w, y + h, Draw.lerp(-1609560040, t.accent | 0xFF000000, v * 0.85F), Draw.lerp(t.border | 0xFF000000, -1, v));
        int tw = MC.font.width(label);
        g.drawString(MC.font, label, x + (w - tw) / 2, y + (h - 8) / 2, v > 0.5F ? -16448502 : t.headerText);
    }

    private static Component name(KeyMapping key) {
        String text = key.getTranslatedKeyMessage().getString().toUpperCase();
        return HudText.of(text.length() > 3 ? text.substring(0, 3) : text);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && !MC.options.hideGui) {
            long now = System.currentTimeMillis();
            float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1000.0F);
            this.lastFrame = now;
            Theme t = ThemeManager.current();
            int width = 64;
            int height = 78;
            int x = g.guiWidth() / 2 + 91 + 10;
            int y = g.guiHeight() - height - 2;
            HudLayout.push(g, "Keystrokes", x, y, width, height);
            Options o = MC.options;
            this.key(g, t, "up", name(o.keyUp), o.keyUp.isDown(), x + 20 + 2, y, 20, 20, dt);
            this.key(g, t, "left", name(o.keyLeft), o.keyLeft.isDown(), x, y + 20 + 2, 20, 20, dt);
            this.key(g, t, "down", name(o.keyDown), o.keyDown.isDown(), x + 20 + 2, y + 20 + 2, 20, 20, dt);
            this.key(g, t, "right", name(o.keyRight), o.keyRight.isDown(), x + 44, y + 20 + 2, 20, 20, dt);
            int half = (width - 2) / 2;
            int row = y + 44;
            int var10004 = cps(this.leftClicks, now);
            this.key(g, t, "lmb", HudText.of(var10004 + " CPS"), o.keyAttack.isDown(), x, row, half, 20, dt);
            var10004 = cps(this.rightClicks, now);
            this.key(g, t, "rmb", HudText.of(var10004 + " CPS"), o.keyUse.isDown(), x + half + 2, row, half, 20, dt);
            this.key(g, t, "jump", HudText.of("___"), o.keyJump.isDown(), x, row + 20 + 2, width, 12, dt);
            HudLayout.pop(g);
        }
    }
}
