package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.NativeImage;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.mixin.OverlayTextureAccessor;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset.ResourceTexture;
import net.minecraft.core.ClientAsset.Texture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

public class Cosmetics extends Module {
    private static final Texture CAPE = new ResourceTexture(
        Identifier.fromNamespaceAndPath("zenclient", "cape/zen"), Identifier.fromNamespaceAndPath("zenclient", "textures/cape/zen.png")
    );
    private static final int VANILLA_HIT = -1291911168;
    private final Setting.Bool trail = this.add(new Setting.Bool("Trail", "A glowing line behind you as you move", true));
    private final Setting.Number trailLength = this.add(new Setting.Number("Trail length", "How long the trail is (steps)", 40.0, 10.0, 200.0));
    private final Setting.Bool aura = this.add(new Setting.Bool("Aura", "Turning rings around your feet (seen in third person)", true));
    private final Setting.Bool halo = this.add(new Setting.Bool("Halo", "A glowing ring over your head (seen in third person)", true));
    private final Setting.Bool cape = this.add(new Setting.Bool("Cape", "A ZenClient cape on your back (only you see it)", true));
    private final Setting.Bool rainbow = this.add(new Setting.Bool("Rainbow", "Colour the trail, the aura and the halo with a moving rainbow", false));
    private final Setting.Bool hitColour = this.add(new Setting.Bool("Hit colour", "Change the colour creatures flash when they are hit", false));
    private final Setting.Color hitColourValue = this.add(new Setting.Color("Hit flash colour", "", -8626945));
    private final Deque<Vec3> points = new ArrayDeque<>();
    private int appliedHit = -1291911168;

    public Cosmetics() {
        super("Cosmetics", "A trail, an aura, a halo and a cape that only you see, and your own hit colour.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    @Override
    public void onDisable() {
        this.points.clear();
        this.applyHitColour(-1291911168);
    }

    @Override
    public void onTick() {
        this.applyHitColour(this.hitColour.get() ? -1308622848 | (Integer)this.hitColourValue.get() & 16777215 : -1291911168);
        if (MC.player != null && (Boolean)this.trail.get()) {
            Vec3 here = MC.player.position().add(0.0, 0.15, 0.0);
            if (this.points.isEmpty() || this.points.peekLast().distanceToSqr(here) > 0.0025) {
                this.points.addLast(here);
            } else if (!this.points.isEmpty()) {
                this.points.pollFirst();
            }

            while (this.points.size() > ((Double)this.trailLength.get()).intValue()) {
                this.points.pollFirst();
            }

            if (!this.points.isEmpty() && this.points.peekLast().distanceToSqr(here) > 100.0) {
                this.points.clear();
            }
        } else {
            this.points.clear();
        }
    }

    private void applyHitColour(int argb) {
        if (argb != this.appliedHit && MC.gameRenderer != null) {
            DynamicTexture texture = fr.allan.zenclient.late.Access.of(OverlayTextureAccessor.class, MC.gameRenderer.overlayTexture()).zenclient$texture();
            NativeImage pixels = texture.getPixels();
            if (pixels != null) {
                for (int y = 0; y < 8; y++) {
                    for (int x = 0; x < 16; x++) {
                        pixels.setPixel(x, y, argb);
                    }
                }

                texture.upload();
                this.appliedHit = argb;
            }
        }
    }

    public boolean wearsCape() {
        return this.isActive() && (Boolean)this.cape.get();
    }

    public PlayerSkin withCape(PlayerSkin skin) {
        return new PlayerSkin(skin.body(), CAPE, skin.elytra() != null ? skin.elytra() : CAPE, skin.model(), skin.secure());
    }

    private int colour(float along, long now, Theme t) {
        return this.rainbow.get()
            ? Mth.hsvToArgb(((float)now / 3000.0F + along) % 1.0F, 0.6F, 1.0F, 255)
            : Draw.lerp(t.accent2 | 0xFF000000, t.accent | 0xFF000000, along);
    }

    private void ring(EspRenderer.Drawer drawer, Vec3 c, double radius, int segments, double turn, int skipEvery, long now, Theme t, float alpha) {
        for (int i = 0; i < segments; i++) {
            if (skipEvery <= 0 || i % skipEvery != 0) {
                double a1 = turn + i * Math.PI * 2.0 / segments;
                double a2 = turn + (i + 1) * Math.PI * 2.0 / segments;
                int color = EspRenderer.alpha(this.colour((float)i / segments, now, t), alpha);
                drawer.line(c.x + Math.cos(a1) * radius, c.y, c.z + Math.sin(a1) * radius, c.x + Math.cos(a2) * radius, c.y, c.z + Math.sin(a2) * radius, color);
            }
        }
    }

    public void draw(EspRenderer.Drawer drawer, float tickDelta) {
        if (MC.player != null) {
            Theme t = ThemeManager.current();
            long now = System.currentTimeMillis();
            Vec3 feet = MC.player.getPosition(tickDelta);
            if ((Boolean)this.trail.get() && this.points.size() > 1) {
                Vec3 previous = null;
                int i = 0;
                int n = this.points.size();

                for (Vec3 p : this.points) {
                    if (previous != null) {
                        float along = (float)i / n;
                        drawer.line(previous.x, previous.y, previous.z, p.x, p.y, p.z, EspRenderer.alpha(this.colour(along, now, t), along * 0.9F));
                    }

                    previous = p;
                    i++;
                }

                Vec3 last = feet.add(0.0, 0.15, 0.0);
                drawer.line(previous.x, previous.y, previous.z, last.x, last.y, last.z, EspRenderer.alpha(this.colour(1.0F, now, t), 0.9F));
            }

            boolean seen = !MC.options.getCameraType().isFirstPerson() || Modules.freecam.isActive();
            if (seen) {
                double turn = now / 1000.0;
                if ((Boolean)this.aura.get()) {
                    this.ring(drawer, feet.add(0.0, 0.05, 0.0), 0.75, 32, turn, 4, now, t, 0.9F);
                    this.ring(drawer, feet.add(0.0, 0.35 + 0.1 * Math.sin(turn * 2.0), 0.0), 0.6, 24, -turn * 1.5, 3, now, t, 0.5F);
                }

                if ((Boolean)this.halo.get()) {
                    Vec3 top = feet.add(0.0, MC.player.getBbHeight() + 0.22 + 0.03 * Math.sin(turn * 3.0), 0.0);
                    this.ring(drawer, top, 0.3, 24, turn * 0.5, 0, now, t, 1.0F);
                    this.ring(drawer, top.add(0.0, 0.01, 0.0), 0.34, 24, turn * 0.5, 0, now, t, 0.35F);
                }
            }
        }
    }
}
