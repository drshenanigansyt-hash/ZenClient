package fr.allan.zenclient.gui;

import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.ZenSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.components.toasts.Toast.Visibility;

public class AchievementToast implements Toast {
    private static final long SHOWN_MS = 5000L;
    private final Achievements.Achievement achievement;
    private Visibility visibility = Visibility.SHOW;
    private boolean chimed;

    public AchievementToast(Achievements.Achievement achievement) {
        this.achievement = achievement;
    }

    @Override
    public Visibility getWantedVisibility() {
        return this.visibility;
    }

    @Override
    public void update(ToastManager manager, long visibleFor) {
        if (!this.chimed) {
            this.chimed = true;
            ZenSounds.play(ZenSounds.TOGGLE_ON, 0.7F);
        }

        this.visibility = visibleFor < 5000L ? Visibility.SHOW : Visibility.HIDE;
    }

    @Override
    public void render(GuiGraphics g, Font font, long visibleFor) {
        Theme t = ThemeManager.current();
        int w = this.width();
        int h = this.height();
        g.fill(0, 0, w, h, -267383272);
        Draw.gradientH(g, 0, 0, w, 1, t.accent | 0xFF000000, t.accent2 | 0xFF000000);
        Draw.gradientH(g, 0, h - 1, w, h, t.accent2 | 0xFF000000, t.accent | 0xFF000000);
        g.fill(0, 0, 1, h, t.accent | 0xFF000000);
        g.fill(w - 1, 0, w, h, t.accent2 | 0xFF000000);
        int cx = 16;
        int cy = 16;
        float pulse = 0.75F + 0.25F * (float)Math.sin(visibleFor / 160.0);

        for (int d = 0; d <= 9; d++) {
            int c = Draw.fade(Draw.lerp(t.accent | 0xFF000000, t.accent2 | 0xFF000000, d / 9.0F), pulse);
            g.fill(cx - d, cy - 9 + d, cx + d + 1, cy - 8 + d, c);
            g.fill(cx - d, cy + 9 - d, cx + d + 1, cy + 10 - d, c);
        }

        String letter = String.valueOf(this.achievement.icon());
        g.drawString(font, letter, cx - font.width(letter) / 2 + 1, cy - 3, -16448502, false);
        g.drawString(font, Lang.t("Achievement unlocked!"), 30, 7, t.accent2 | 0xFF000000);
        g.drawString(font, Lang.t(this.achievement.title()), 30, 18, -1);
    }
}
