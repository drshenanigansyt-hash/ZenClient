package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

public class Notifications extends Module {
    private static final int MAX_STORED = 64;
    private static final int BATCH_LIMIT = 3;
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "Play a sound with each notification", true));
    private final Setting.Choice<Notifications.Tone> tone = this.add(new Setting.Choice<>("Sound type", "Which sound to play", Notifications.Tone.PLING));
    private final Setting.Number duration = this.add(new Setting.Number("Duration", "Seconds a notification stays on screen", 5.0, 0.5, 300.0).curved(2.0));
    private final Setting.Number shown = this.add(new Setting.Number("Max shown", "Notifications visible at the same time", 4.0, 1.0, 40.0));
    private final Setting.Choice<Notifications.Corner> corner = this.add(
        new Setting.Choice<>("Position", "Where notifications appear", Notifications.Corner.BOTTOM_RIGHT)
    );
    private final Setting.Bool chat = this.add(new Setting.Bool("Also in chat", "Also write each notification in your chat (only you see it)", false));
    private final Map<EspModule, Setting.Bool> enabledFor = new HashMap<>();
    private final Map<EspModule, Setting.Text> messageFor = new HashMap<>();
    private final Map<EspModule, Set<Object>> known = new HashMap<>();
    private final Set<EspModule> primed = new HashSet<>();
    private final Map<EspModule, Long> lastChecked = new HashMap<>();
    private final List<Notifications.Entry> entries = new ArrayList<>();

    public Notifications(EspModule... esps) {
        super("Notifications", "Pop-ups when an ESP module finds something new.", Category.HUD);

        for (EspModule esp : esps) {
            this.enabledFor.put(esp, this.add(new Setting.Bool("Notify: " + esp.name, "Notify when " + esp.name + " finds something new", true)));
            this.messageFor
                .put(esp, this.add(new Setting.Text("Message: " + esp.name, "Placeholders: {name} {x} {y} {z} {distance} {type}", defaultMessage(esp))));
        }
    }

    private static String defaultMessage(EspModule esp) {
        return switch (esp.name) {
            case "Player ESP" -> "{name} is {distance}m away";
            case "Storage ESP" -> "{name} found at {x} {y} {z} ({distance}m)";
            case "Stash Finder" -> "Stash found: {name} at {x} {z}";
            default -> "{name} found at {x} {y} {z} ({distance}m)";
        };
    }

    @Override
    public void onReload() {
        this.known.clear();
        this.lastChecked.clear();
        this.primed.clear();
        this.entries.clear();
    }

    @Override
    public void onTick() {
        this.known.keySet().removeIf(esp -> !esp.isActive());
        this.primed.removeIf(esp -> !esp.isActive());
        long now = System.currentTimeMillis();
        this.entries.removeIf(e -> now - e.createdAt > (Double)this.duration.get() * 1000.0 + 400.0);
    }

    public void onTargets(EspModule esp, List<EspModule.Target> targets, Vec3 cameraPos) {
        if (this.isActive() && this.enabledFor.containsKey(esp)) {
            long now = MC.level == null ? 0L : MC.level.getGameTime();
            long interval = Math.min(100L, 5L * Math.max(1, targets.size() / 5000));
            Long last = this.lastChecked.get(esp);
            if (last == null || now < last || now - last >= interval) {
                this.lastChecked.put(esp, now);
                Set<Object> seen = this.known.computeIfAbsent(esp, k -> new HashSet<>());
                Set<Object> current = new HashSet<>();
                List<EspModule.Target> fresh = new ArrayList<>();

                for (EspModule.Target t : targets) {
                    if (t.key() != null) {
                        current.add(t.key());
                        if (seen.add(t.key())) {
                            fresh.add(t);
                        }
                    }
                }

                seen.retainAll(current);
                if (!this.primed.add(esp) && (Boolean)this.enabledFor.get(esp).get() && !fresh.isEmpty()) {
                    if (fresh.size() > 3) {
                        this.push(esp.name, Lang.f("%d new targets found", fresh.size()), fresh.get(0).color());
                    } else {
                        for (EspModule.Target t : fresh) {
                            this.push(esp.name, format(Lang.t((String)this.messageFor.get(esp).get()), esp, t, cameraPos), t.color());
                        }
                    }
                }
            }
        }
    }

    private static String format(String template, EspModule esp, EspModule.Target t, Vec3 cameraPos) {
        Vec3 c = t.box().getCenter();
        return template.replace("{name}", t.label() == null ? esp.name : t.label())
            .replace("{type}", esp.name)
            .replace("{x}", String.valueOf((int)Math.floor(c.x)))
            .replace("{y}", String.valueOf((int)Math.floor(c.y)))
            .replace("{z}", String.valueOf((int)Math.floor(c.z)))
            .replace("{distance}", String.valueOf(Math.round(c.distanceTo(cameraPos))));
    }

    public void push(String title, String text, int color) {
        if (Ghost.shouldSilenceNotifs()) return;
        if (this.isActive()) {
            this.entries.add(new Notifications.Entry(title, text, color, System.currentTimeMillis()));

            while (this.entries.size() > 64) {
                this.entries.remove(0);
            }

            Minecraft mc = Minecraft.getInstance();
            if ((Boolean)this.sound.get()) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(this.tone.get().sound, 1.2F));
            }

            if ((Boolean)this.chat.get() && mc.player != null) {
                mc.player.displayClientMessage(Component.literal("[" + title + "] " + text), false);
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (Ghost.shouldSilenceNotifs()) return;
        if (this.isActive() && !this.entries.isEmpty() && !MC.options.hideGui) {
            Font font = MC.font;
            Theme t = ThemeManager.current();
            long now = System.currentTimeMillis();
            int max = ((Double)this.shown.get()).intValue();
            int from = Math.max(0, this.entries.size() - max);
            boolean right = this.corner.get() == Notifications.Corner.TOP_RIGHT || this.corner.get() == Notifications.Corner.BOTTOM_RIGHT;
            boolean bottom = this.corner.get() == Notifications.Corner.BOTTOM_RIGHT || this.corner.get() == Notifications.Corner.BOTTOM_LEFT;
            int h = 28;
            int areaW = 200;
            int areaH = max * (h + 4);
            int areaX = right ? g.guiWidth() - areaW - 6 : 6;
            int base = g.guiHeight() - 32 - (right && Modules.keystrokes.isActive() ? 60 : 0);
            int areaY = bottom ? base - areaH : 40;
            HudLayout.push(g, "Notifications", areaX, areaY, areaW, areaH);
            float target = bottom ? base - h : 40.0F;
            long life = (long)((Double)this.duration.get() * 1000.0);

            for (int i = this.entries.size() - 1; i >= from; i--) {
                Notifications.Entry e = this.entries.get(i);
                long age = now - e.createdAt;
                float slide = Math.min(1.0F, (float)age / 250.0F);
                slide = 1.0F - (1.0F - slide) * (1.0F - slide) * (1.0F - slide);
                float fadeOut = age > life ? Math.max(0.0F, 1.0F - (float)(age - life) / 400.0F) : 1.0F;
                e.shownY = Float.isNaN(e.shownY) ? target : e.shownY + (target - e.shownY) * 0.25F;
                int y = Math.round(e.shownY);
                Component title = HudText.of(Lang.t(e.title));
                Component text = HudText.of(e.text);
                int w = Math.max(font.width(title) + 30, font.width(text) + 30);
                int offset = (int)((1.0F - slide) * (w + 10));
                int x = right ? g.guiWidth() - w - 6 + offset : 6 - offset;
                int alpha = (int)(238.0F * fadeOut);
                int color = e.color | 0xFF000000;
                Draw.bordered(g, x, y, x + w, y + h, alpha << 24 | 1052696, Draw.fade(t.border, fadeOut));
                int ix = x + 12;
                int iy = y + 11;

                for (int d = 0; d <= 6; d++) {
                    g.fill(ix - d, iy - 6 + d, ix + d + 1, iy - 5 + d, Draw.fade(color, fadeOut * 0.85F));
                    g.fill(ix - d, iy + 6 - d, ix + d + 1, iy + 7 - d, Draw.fade(color, fadeOut * 0.85F));
                }

                String letter = e.title.isEmpty() ? "!" : e.title.substring(0, 1).toUpperCase();
                g.drawString(font, letter, ix - font.width(letter) / 2 + 1, iy - 3, Draw.fade(-16448502, fadeOut), false);
                g.drawString(font, title, x + 24, y + 4, Draw.fade(t.accent | 0xFF000000, fadeOut));
                g.drawString(font, text, x + 24, y + 15, Draw.fade(-1, fadeOut));
                float left = Math.max(0.0F, 1.0F - (float)age / (float)life);
                g.fill(x + 1, y + h - 2, x + 1 + Math.round((w - 2) * left), y + h - 1, Draw.fade(color, fadeOut * 0.9F));
                target += bottom ? -(h + 4) : h + 4;
            }

            HudLayout.pop(g);
        }
    }

    public int pending() {
        return this.entries.size();
    }

    public enum Corner {
        TOP_RIGHT("Top right"),
        TOP_LEFT("Top left"),
        BOTTOM_RIGHT("Bottom right"),
        BOTTOM_LEFT("Bottom left");

        private final String label;

        Corner(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    private static final class Entry {
        final String title;
        final String text;
        final int color;
        final long createdAt;
        float shownY = Float.NaN;

        Entry(String title, String text, int color, long createdAt) {
            this.title = title;
            this.text = text;
            this.color = color;
            this.createdAt = createdAt;
        }
    }

    public enum Tone {
        PLING("Pling", SoundEvents.NOTE_BLOCK_PLING.value()),
        BELL("Bell", SoundEvents.NOTE_BLOCK_BELL.value()),
        XP("XP orb", SoundEvents.EXPERIENCE_ORB_PICKUP),
        CHIME("Chime", SoundEvents.AMETHYST_BLOCK_CHIME),
        VILLAGER("Villager", SoundEvents.VILLAGER_YES);

        private final String label;
        private final SoundEvent sound;

        Tone(String label, SoundEvent sound) {
            this.label = label;
            this.sound = sound;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
