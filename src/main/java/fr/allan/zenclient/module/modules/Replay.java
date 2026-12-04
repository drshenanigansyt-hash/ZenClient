package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Replay extends Module implements WorldDrawable {
    private final Setting.Number length = this.add(new Setting.Number("Length", "How many seconds are kept", 30.0, 5.0, 120.0));
    private final Setting.Action play = this.add(new Setting.Action("Play", "Watch a ghost of you go through the last seconds again", this::play));
    private final Setting.Action stop = this.add(new Setting.Action("Stop", "Stop the replay", this::stop));
    private final Deque<Replay.Frame> recorded = new ArrayDeque<>();
    private List<Replay.Frame> playing;
    private int index;

    public Replay() {
        super("Replay", "Keeps your last seconds; Play shows a ghost of you going through them again.", Category.CAMERA);
    }

    @Override
    public void onDisable() {
        this.recorded.clear();
        this.playing = null;
    }

    @Override
    public String info() {
        return this.playing != null ? Lang.t("playing") : "";
    }

    public void play() {
        if (this.isActive() && this.recorded.size() >= 20) {
            this.playing = new ArrayList<>(this.recorded);
            this.index = 0;
            Achievements.unlock(Achievements.REWIND);
        }
    }

    public void stop() {
        this.playing = null;
    }

    public boolean playing() {
        return this.playing != null;
    }

    @Override
    public void onTick() {
        if (MC.player != null) {
            if (this.playing != null) {
                this.index++;
                if (this.index >= this.playing.size() - 1) {
                    this.playing = null;
                }
            } else {
                this.recorded.addLast(new Replay.Frame(MC.player.position(), MC.player.getYRot(), MC.player.getXRot(), MC.player.isCrouching()));

                while (this.recorded.size() > this.length.get() * 20.0) {
                    this.recorded.pollFirst();
                }
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        List<Replay.Frame> frames = this.playing;
        if (frames != null && this.index < frames.size() - 1) {
            Theme t = ThemeManager.current();
            float partial = MC.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Replay.Frame a = frames.get(this.index);
            Replay.Frame b = frames.get(this.index + 1);
            Vec3 pos = a.pos().lerp(b.pos(), partial);
            float yaw = Mth.rotLerp(partial, a.yaw(), b.yaw());
            float pitch = Mth.lerp(partial, a.pitch(), b.pitch());
            double height = a.crouching() ? 1.5 : 1.8;
            int body = t.accent2 | 0xFF000000;
            drawer.box(new AABB(pos.x - 0.3, pos.y, pos.z - 0.3, pos.x + 0.3, pos.y + height, pos.z + 0.3), body);
            double eye = pos.y + height - 0.18;
            drawer.box(new AABB(pos.x - 0.25, eye - 0.25, pos.z - 0.25, pos.x + 0.25, eye + 0.25, pos.z + 0.25), EspRenderer.alpha(body, 0.6F));
            Vec3 look = Vec3.directionFromRotation(pitch, yaw);
            drawer.line(pos.x, eye, pos.z, pos.x + look.x * 1.2, eye + look.y * 1.2, pos.z + look.z * 1.2, t.accent | 0xFF000000);
            int from = Math.max(1, this.index - 60);

            for (int i = from; i <= this.index; i++) {
                Vec3 p = frames.get(i - 1).pos();
                Vec3 q = frames.get(i).pos();
                float along = (float)(i - from) / Math.max(1, this.index - from);
                drawer.line(p.x, p.y + 0.05, p.z, q.x, q.y + 0.05, q.z, EspRenderer.alpha(t.accent | 0xFF000000, along * 0.8F));
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        List<Replay.Frame> frames = this.playing;
        if (this.isActive() && frames != null && !MC.options.hideGui) {
            Theme t = ThemeManager.current();
            int w = 160;
            int x = (g.guiWidth() - w) / 2;
            int y = 64;
            float done = (float)this.index / Math.max(1, frames.size() - 1);
            g.fill(x, y, x + w, y + 14, -1072689128);
            g.fill(x, y + 12, x + w, y + 14, 1610612736);
            g.fill(x, y + 12, x + Math.round(w * done), y + 14, t.accent2 | 0xFF000000);
            boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
            g.fill(x + 4, y + 3, x + 9, y + 8, blink ? -53200 : 1627336752);
            Component text = HudText.of(Lang.f("REPLAY %.1f / %.1f s", this.index / 20.0F, (frames.size() - 1) / 20.0F));
            g.drawString(MC.font, text, x + 13, y + 2, Draw.fade(t.headerText | 0xFF000000, 1.0F));
        }
    }

    private record Frame(Vec3 pos, float yaw, float pitch, boolean crouching) {
    }
}
