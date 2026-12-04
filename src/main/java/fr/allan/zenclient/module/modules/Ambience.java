package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.LoadingArt;
import fr.allan.zenclient.gui.PixelFont;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

public class Ambience extends Module {
    private final Setting.Bool aurora = this.add(new Setting.Bool("Aurora", "Northern lights in the night sky of the overworld", true));
    private final Setting.Color auroraColour = this.add(new Setting.Color("Aurora colour", "", -10682448));
    private final Setting.Bool dimensionFade = this.add(
        new Setting.Bool("Dimension fade", "Fade in with the name of the dimension when you arrive in one", true)
    );
    private final Setting.Bool killEffect = this.add(new Setting.Bool("Kill effect", "A burst of light and a chime when a creature you hit dies", true));
    private ResourceKey<Level> lastDimension;
    private long arrivedAt;
    private String arrivedName = "";
    private Entity lastTarget;
    private long lastHit;

    public Ambience() {
        super("Ambience", "Northern lights at night, a fade between dimensions and a burst when a creature you hit dies.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    public String arrivedName() {
        return this.arrivedName;
    }

    public void onAttack(Entity target) {
        this.lastTarget = target;
        this.lastHit = System.currentTimeMillis();
    }

    private static String dimensionName(ResourceKey<Level> key) {
        return switch (key.identifier().getPath()) {
            case "overworld" -> "OVERWORLD";
            case "the_nether" -> "THE NETHER";
            case "the_end" -> "THE END";
            default -> key.identifier().getPath().replace('_', ' ').toUpperCase();
        };
    }

    @Override
    public void onTick() {
        ResourceKey<Level> dimension = MC.level == null ? null : MC.level.dimension();
        if (dimension != null && !dimension.equals(this.lastDimension)) {
            this.arrivedAt = System.currentTimeMillis();
            this.arrivedName = dimensionName(dimension);
        }

        this.lastDimension = dimension;
        if (this.lastTarget != null && MC.level != null) {
            boolean var10000;
            if (this.lastTarget instanceof LivingEntity living) {
                var10000 = living.isDeadOrDying();
            } else {
                var10000 = this.lastTarget.isRemoved();
            }

            boolean dead = var10000;
            if (dead && (Boolean)this.killEffect.get()) {
                this.burst(this.lastTarget);
                this.lastTarget = null;
            } else if (System.currentTimeMillis() - this.lastHit > 4000L) {
                this.lastTarget = null;
            }
        }
    }

    private void burst(Entity e) {
        double x = e.getX();
        double y = e.getY() + e.getBbHeight() * 0.5;
        double z = e.getZ();
        RandomSource random = MC.level.getRandom();

        for (int i = 0; i < 40; i++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double up = random.nextDouble() * 0.3 - 0.05;
            double speed = 0.12 + random.nextDouble() * 0.12;
            MC.level.addParticle(ParticleTypes.END_ROD, x, y, z, Math.cos(a) * speed, up, Math.sin(a) * speed);
        }

        for (int i = 0; i < 12; i++) {
            MC.level
                .addParticle(
                    ParticleTypes.SOUL_FIRE_FLAME,
                    x,
                    y,
                    z,
                    (random.nextDouble() - 0.5) * 0.1,
                    0.08 + random.nextDouble() * 0.1,
                    (random.nextDouble() - 0.5) * 0.1
                );
        }

        MC.level.playLocalSound(x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.4F, false);
    }

    private float night(float tickDelta) {
        long t = Math.floorMod(MC.level.getDayTime(), 24000L);
        float f;
        if (t < 12500L || t > 23500L) {
            f = 0.0F;
        } else if (t < 13500L) {
            f = (float)(t - 12500L) / 1000.0F;
        } else if (t > 22500L) {
            f = (float)(23500L - t) / 1000.0F;
        } else {
            f = 1.0F;
        }

        return f * (1.0F - MC.level.getRainLevel(tickDelta));
    }

    public void drawSky(EspRenderer.Drawer drawer, VertexConsumer sheets, float tickDelta) {
        if ((Boolean)this.aurora.get() && MC.level != null && MC.level.dimension() == Level.OVERWORLD) {
            float night = this.night(tickDelta);
            if (!(night <= 0.0F)) {
                Theme theme = ThemeManager.current();
                int base = (Integer)this.auroraColour.get() | 0xFF000000;
                int high = Draw.lerp(base, theme.accent | 0xFF000000, 0.6F);
                float time = ((float)MC.level.getGameTime() + tickDelta) / 20.0F;
                float scale = Mth.clamp(MC.options.getEffectiveRenderDistance() * 16 * 4 / 170.0F, 0.45F, 1.0F);
                int steps = 56;

                for (int curtain = 0; curtain < 3; curtain++) {
                    float phase = curtain * 2.1F;
                    float depth = (-85 - curtain * 14) * scale;

                    for (int i = 0; i < steps; i++) {
                        float u1 = (float)i / steps * 2.0F - 1.0F;
                        float u2 = (float)(i + 1) / steps * 2.0F - 1.0F;
                        float[] a = point(u1, time, phase, depth, scale);
                        float[] b = point(u2, time, phase, depth, scale);
                        float shimmer1 = 0.55F + 0.45F * Mth.sin(u1 * 17.0F + time * 1.7F + phase);
                        float shimmer2 = 0.55F + 0.45F * Mth.sin(u2 * 17.0F + time * 1.7F + phase);
                        float edge1 = 1.0F - u1 * u1;
                        float edge2 = 1.0F - u2 * u2;
                        float strength = 0.32F * night * (1.0F - curtain * 0.22F);
                        int bottom1 = EspRenderer.alpha(base, strength * shimmer1 * edge1);
                        int bottom2 = EspRenderer.alpha(base, strength * shimmer2 * edge2);
                        int top1 = EspRenderer.alpha(high, 0.0F);
                        int top2 = EspRenderer.alpha(high, 0.0F);
                        drawer.relative(sheets, a[0], a[1], a[2], bottom1);
                        drawer.relative(sheets, a[0], a[3], a[2], top1);
                        drawer.relative(sheets, b[0], b[3], b[2], top2);
                        drawer.relative(sheets, b[0], b[1], b[2], bottom2);
                        int mid1 = EspRenderer.alpha(high, strength * 0.6F * shimmer1 * edge1);
                        int mid2 = EspRenderer.alpha(high, strength * 0.6F * shimmer2 * edge2);
                        float m1 = a[1] + (a[3] - a[1]) * 0.35F;
                        float m2 = b[1] + (b[3] - b[1]) * 0.35F;
                        drawer.relative(sheets, a[0], a[1], a[2], EspRenderer.alpha(high, 0.0F));
                        drawer.relative(sheets, a[0], m1, a[2], mid1);
                        drawer.relative(sheets, b[0], m2, b[2], mid2);
                        drawer.relative(sheets, b[0], b[1], b[2], EspRenderer.alpha(high, 0.0F));
                    }
                }
            }
        }
    }

    private static float[] point(float u, float time, float phase, float depth, float scale) {
        float x = u * 130.0F * scale;
        float z = depth + Mth.sin(u * 2.6F + time * 0.12F + phase) * 22.0F * scale;
        float bottom = (38.0F + Mth.sin(u * 4.3F + time * 0.25F + phase) * 6.0F) * scale;
        float top = bottom + (30.0F + Mth.sin(u * 6.1F + time * 0.4F + phase * 1.3F) * 10.0F) * scale;
        return new float[]{x, bottom, z, top};
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.dimensionFade.get() && this.arrivedAt != 0L) {
            long age = System.currentTimeMillis() - this.arrivedAt;
            if (age <= 2600L) {
                Theme t = ThemeManager.current();
                float black = LoadingArt.exitRunning() ? 0.0F : Mth.clamp(1.0F - (float)age / 900.0F, 0.0F, 1.0F);
                if (black > 0.0F) {
                    g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.round(black * 255.0F) << 24);
                }

                float text = age < 300L ? (float)age / 300.0F : (age > 1900L ? Math.max(0.0F, 1.0F - (float)(age - 1900L) / 700.0F) : 1.0F);
                int cell = 3;
                int w = PixelFont.width(this.arrivedName, cell);
                int x = (g.guiWidth() - w) / 2;
                int y = g.guiHeight() / 3;
                int glow = Draw.fade(t.accent | 0xFF000000, text * 0.35F);
                PixelFont.draw(g, this.arrivedName, x + 1, y + 1, cell, new int[]{glow}, Integer.MAX_VALUE);
                PixelFont.draw(g, this.arrivedName, x, y, cell, new int[]{Draw.fade(t.headerText | 0xFF000000, text)}, Integer.MAX_VALUE);
                int lineW = Math.round(w * Math.min(1.0F, (float)age / 700.0F));
                g.fill((g.guiWidth() - lineW) / 2, y + 7 * cell + 5, (g.guiWidth() + lineW) / 2, y + 7 * cell + 6, Draw.fade(t.accent2 | 0xFF000000, text));
            }
        }
    }
}
