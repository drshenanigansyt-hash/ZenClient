package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.Interface;
import fr.allan.zenclient.util.Lang;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.MonthDay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class TitleArt {
    private static final String[] TIPS = new String[]{
        "Right Shift opens the ZenClient menu",
        "Click the number of a slider to type an exact value",
        "Hold C to zoom, hold Left Alt to look around",
        "The ALL OFF button switches every module off at once",
        "Block Search and X-Ray share the same list of blocks",
        "Chest Memory remembers what the containers you open hold",
        "Press B to drop a waypoint where you stand",
        "Easy place: point at a projected block and right-click",
        "A stick selects the area to save as a schematic",
        "Info HUD shows the server's TPS when Lag Meter is on",
        "Themes can be edited with the EDIT button of the menu",
        "End reloads every module without leaving the world"
    };

    private TitleArt() {
    }

    private static TitleArt.Season season() {
        if (Modules.interfaceModule != null && Modules.interfaceModule.seasons()) {
            MonthDay today = MonthDay.from(LocalDate.now());
            if (!today.isBefore(MonthDay.of(12, 10)) || today.isBefore(MonthDay.of(1, 7))) {
                return TitleArt.Season.WINTER;
            } else if (!today.isBefore(MonthDay.of(10, 20)) && today.isBefore(MonthDay.of(11, 3))) {
                return TitleArt.Season.HALLOWEEN;
            } else {
                return !today.isBefore(MonthDay.of(6, 21)) && today.isBefore(MonthDay.of(9, 1)) ? TitleArt.Season.SUMMER : TitleArt.Season.NONE;
            }
        } else {
            return TitleArt.Season.NONE;
        }
    }

    private static float random(int seed) {
        int x = seed * 73244475;
        x = (x >>> 16 ^ x) * 73244475;
        x = x >>> 16 ^ x;
        return (x & 65535) / 65535.0F;
    }

    private static void line(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        int steps = Math.max(1, Math.abs(y2 - y1));

        for (int i = 0; i < steps; i++) {
            int x = x1 + (x2 - x1) * i / steps;
            int y = y1 + (y2 - y1) * i / steps;
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    public static void drawBackground(GuiGraphics g, int w, int h) {
        Interface.MenuBackground background = Modules.interfaceModule.menuBackground();
        if (background != Interface.MenuBackground.SCREENSHOTS || !ScreenshotBackground.draw(g, w, h)) {
            long now = System.currentTimeMillis();
            if (background != Interface.MenuBackground.SYNTHWAVE) {
                CyberBackground.draw(g, w, h, 1.0F, 1.0F);
                drawSeason(g, w, h, now);
            } else {
                Theme t = ThemeManager.current();
                int horizon = (int)(h * 0.58);
                Draw.gradientV(g, 0, 0, w, horizon, -16382962, Draw.lerp(-15594970, t.accent2 | 0xFF000000, 0.35F));

                for (int i = 0; i < 90; i++) {
                    int x = (int)(random(i * 3 + 1) * w);
                    int y = (int)(random(i * 3 + 2) * horizon * 0.8);
                    float twinkle = 0.35F + 0.65F * (0.5F + 0.5F * (float)Math.sin(now / 600.0 + i * 1.7));
                    g.fill(x, y, x + 1, y + 1, Draw.fade(-1, twinkle * 0.8F));
                }

                int r = (int)(h * 0.2);
                int cx = w / 2;
                int cy = horizon - r / 3;

                for (int dy = -r; dy <= r; dy++) {
                    int y = cy + dy;
                    if (y >= horizon) {
                        break;
                    }

                    if (dy > 0) {
                        int stripe = 4 + dy / 6;
                        if (dy % stripe < Math.max(1, dy / 10)) {
                            continue;
                        }
                    }

                    int half = (int)Math.sqrt((double)r * r - (double)dy * dy);
                    int color = Draw.lerp(-11684, t.accent2 | 0xFF000000, (dy + r) / (2.0F * r));
                    g.fill(cx - half, y, cx + half, y + 1, color);
                }

                Draw.gradientV(g, 0, horizon, w, h, -16054506, -16448502);
                g.fill(0, horizon, w, horizon + 1, t.accent | 0xFF000000);
                g.fill(0, horizon + 1, w, horizon + 3, Draw.fade(t.accent | 0xFF000000, 0.35F));
                int floor = h - horizon;
                float scroll = (float)(now % 1000L) / 1000.0F;

                for (int k = 1; k < 30; k++) {
                    float z = k - scroll;
                    if (!(z < 0.2F)) {
                        int y = horizon + (int)(floor * 0.6F / z);
                        if (y < h) {
                            float fade = Math.min(1.0F, (float)(y - horizon) / floor * 2.5F);
                            g.fill(0, y, w, y + 1, Draw.fade(t.accent2 | 0xFF000000, 0.15F + 0.6F * fade));
                        }
                    }
                }

                for (int k = -14; k <= 14; k++) {
                    int bottomX = cx + k * w / 9;
                    int topX = cx + k * w / 90;
                    line(g, topX, horizon, bottomX, h, Draw.fade(t.accent2 | 0xFF000000, 0.55F));
                }

                drawSeason(g, w, h, now);
            }
        }
    }

    private static void drawSeason(GuiGraphics g, int w, int h, long now) {
        TitleArt.Season season = season();
        if (season != TitleArt.Season.NONE) {
            double seconds = now / 1000.0;

            for (int i = 0; i < 70; i++) {
                float a = random(i * 7 + 11);
                float b = random(i * 7 + 12);
                float speed = 0.3F + random(i * 7 + 13) * 0.7F;
                switch (season) {
                    case WINTER: {
                        int x = (int)((a * w + Math.sin(seconds * speed + i) * 12.0) % w);
                        int y = (int)((b * h + seconds * speed * 40.0) % h);
                        int size = 1 + (int)(random(i * 7 + 14) * 2.0F);
                        g.fill(x, y, x + size, y + size, -570425345);
                        break;
                    }
                    case HALLOWEEN: {
                        int x = (int)((a * w + Math.sin(seconds * 1.3 + i) * 6.0) % w);
                        int y = h - (int)((b * h + seconds * speed * 30.0) % h);
                        int color = i % 3 == 0 ? -5088001 : -30162;
                        float flicker = 0.4F + 0.6F * (0.5F + 0.5F * (float)Math.sin(seconds * 6.0 + i));
                        g.fill(x, y, x + 2, y + 2, Draw.fade(color, flicker));
                        break;
                    }
                    case SUMMER: {
                        int x = (int)(a * w + Math.sin(seconds * speed + i * 2) * 30.0);
                        int y = (int)(b * h + Math.cos(seconds * speed * 0.8 + i) * 20.0);
                        float blink = Math.max(0.0F, (float)Math.sin(seconds * 2.0 + i * 1.3));
                        g.fill(x, y, x + 2, y + 2, Draw.fade(-3462, blink));
                    }
                }
            }
        }
    }

    private static String greeting() {
        int hour = LocalTime.now().getHour();
        String name = Minecraft.getInstance().getUser().getName();
        String format = hour < 5 ? "Good night, %s" : (hour < 12 ? "Good morning, %s" : (hour < 18 ? "Good afternoon, %s" : "Good evening, %s"));
        return Lang.f(format, name);
    }

    public static void drawLogo(GuiGraphics g, int w, float alpha) {
        if (fr.allan.zenclient.module.modules.Ghost.shouldSilenceTitleArt()) return;
        long now = System.currentTimeMillis();
        int cell = Math.max(2, Math.min(5, w / 95));
        int y = 26;
        LogoFx.draw(g, w / 2, y, cell, alpha);
        Font font = Minecraft.getInstance().font;
        int lineY = y + 7 * cell + 8;
        if (Modules.interfaceModule == null || Modules.interfaceModule.welcome()) {
            String hello = greeting();
            g.drawString(font, hello, (w - font.width(hello)) / 2, lineY, Draw.fade(-1, alpha));
            lineY += 11;
        }

        if (Modules.interfaceModule == null || Modules.interfaceModule.tips()) {
            String tip = Lang.t(TIPS[(int)(now / 8000L % TIPS.length)]);
            g.drawString(font, tip, (w - font.width(tip)) / 2, lineY, Draw.fade(ThemeManager.current().textDim | 0xFF000000, alpha));
        }
    }

    public static String[] tips() {
        return (String[])TIPS.clone();
    }

    private enum Season {
        NONE,
        WINTER,
        HALLOWEEN,
        SUMMER;
    }
}
