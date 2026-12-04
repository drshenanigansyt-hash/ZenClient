package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public class ModuleList extends Module {
    private static final int ROW = 13;
    private final Setting.Bool background = this.add(new Setting.Bool("Background", "Draw a dark backdrop behind the names", true));
    private final Setting.Bool rainbow = this.add(new Setting.Bool("Rainbow", "Colour the names with a slowly moving rainbow", false));
    private final Setting.Bool animations = this.add(new Setting.Bool("Animations", "Names slide in and out when modules switch on and off", true));
    private final Map<Module, Float> slide = new HashMap<>();
    private final Map<Module, Float> rowY = new HashMap<>();
    private long lastFrame;

    public ModuleList() {
        super("Module List", "Shows the enabled modules on screen.", Category.HUD);
    }

    private static Component label(Module m) {
        String name = Lang.t(m.name);
        return HudText.of(m.info().isEmpty() ? name : name + " [" + m.info() + "]");
    }

    public void render(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && !MC.options.hideGui && (MC.screen == null || HudLayout.editing)) {
            long now = System.currentTimeMillis();
            float dt = this.lastFrame == 0L ? 1.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1000.0F);
            this.lastFrame = now;
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (Module m : Modules.ALL) {
                if (m != this && m.showInList()) {
                    float target = m.isActive() ? 1.0F : 0.0F;
                    float v = this.slide.getOrDefault(m, 0.0F);
                    v = this.animations.get() ? Mth.approach(v, target, dt * 5.0F) : target;
                    if (v <= 0.0F) {
                        this.slide.remove(m);
                        this.rowY.remove(m);
                    } else {
                        this.slide.put(m, v);
                    }
                }
            }

            List<Module> shown = new ArrayList<>(this.slide.keySet());
            shown.sort((a, b) -> Integer.compare(font.width(label(b)), font.width(label(a))));
            int right = g.guiWidth() - 4;
            int widest = shown.isEmpty() ? 60 : font.width(label(shown.get(0))) + 10;
            HudLayout.push(g, "Module List", right - widest, 4, widest + 4, Math.max(13, shown.size() * 13));
            float y = 4.0F;
            int index = 0;

            for (Module m : shown) {
                float v = this.slide.get(m);
                float eased = 1.0F - (1.0F - v) * (1.0F - v) * (1.0F - v);
                float current = this.rowY.getOrDefault(m, y);
                current = this.animations.get() ? current + (y - current) * Math.min(1.0F, dt * 12.0F) : y;
                this.rowY.put(m, current);
                Component label = label(m);
                int w = font.width(label);
                int offset = Math.round((1.0F - eased) * (w + 12));
                int top = Math.round(current);
                int color = this.rainbow.get() ? Mth.hsvToArgb(((float)now / 4000.0F + index * 0.06F) % 1.0F, 0.55F, 1.0F, 255) : t.accent | 0xFF000000;
                int alpha = Math.round(255.0F * eased);
                if ((Boolean)this.background.get()) {
                    Draw.round(g, right - w - 8 + offset, top, right + offset, top + 12, Draw.fade(-1728053248, eased));
                }

                g.fill(right + offset, top + 1, right + 2 + offset, top + 11, color);
                g.drawString(font, label, right - w - 4 + offset, top + 2, alpha << 24 | color & 16777215);
                y += 13.0F * eased;
                index++;
            }

            HudLayout.pop(g);
        }
    }
}
