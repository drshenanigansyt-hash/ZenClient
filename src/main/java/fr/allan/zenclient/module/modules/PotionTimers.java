package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffectInstance;

/** Your active effects with level and time left, shortest first; red under the warning time. */
public class PotionTimers extends Module {
    private final Setting.Number warn = this.add(new Setting.Number("Warn under", "Seconds left at which an effect turns red", 10.0, 0.0, 60.0));

    public PotionTimers() {
        super("Potion Timers", "Your potion effects with their level and time left, the shortest first.", Category.HUD);
    }

    private static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui) {
            return;
        }
        List<MobEffectInstance> effects = new ArrayList<>(MC.player.getActiveEffects());
        if (effects.isEmpty()) {
            return;
        }
        effects.sort(Comparator.comparingInt(e -> e.isInfiniteDuration() ? Integer.MAX_VALUE : e.getDuration()));
        List<String[]> rows = new ArrayList<>();
        boolean low = false;
        for (MobEffectInstance e : effects) {
            String name = e.getEffect().value().getDisplayName().getString() + (e.getAmplifier() > 0 ? " " + roman(e.getAmplifier() + 1) : "");
            String left = e.isInfiniteDuration() ? "∞" : HudPanel.time(e.getDuration() * 50L);
            if (!e.isInfiniteDuration() && e.getDuration() / 20.0 <= this.warn.get()) {
                low = true;
            }
            rows.add(new String[]{name, left});
        }
        HudPanel.draw(g, "Potion Timers", g.guiWidth() - 150, 60, Lang.t("Effects"), rows, low ? 0xFFE04848 : 0xFF5CE07A);
    }
}
