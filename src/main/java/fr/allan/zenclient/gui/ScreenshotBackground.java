package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

public final class ScreenshotBackground {
    private static final long SHOW_MS = 20000L;
    private static final long FADE_MS = 1500L;
    private static final Identifier[] SLOTS = new Identifier[]{
        Identifier.fromNamespaceAndPath("zenclient", "title/shot_a"), Identifier.fromNamespaceAndPath("zenclient", "title/shot_b")
    };
    private static final Random RANDOM = new Random();
    private static final int[][] SIZE = new int[2][];
    private static int shown = -1;
    private static long shownAt;
    private static CompletableFuture<NativeImage> loading;
    private static boolean none;
    private static Path last;

    private ScreenshotBackground() {
    }

    private static List<Path> screenshots() {
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
        if (!Files.isDirectory(dir)) {
            return List.of();
        }

        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.toString().toLowerCase().endsWith(".png")).toList();
        } catch (IOException var6) {
            return List.of();
        }
    }

    private static void loadNext() {
        List<Path> all = screenshots();
        if (all.isEmpty()) {
            none = true;
        } else {
            Path pick = all.get(RANDOM.nextInt(all.size()));
            if (all.size() > 1 && pick.equals(last)) {
                pick = all.get((all.indexOf(pick) + 1) % all.size());
            }

            last = pick;
            Path file = pick;
            loading = CompletableFuture.supplyAsync(() -> {
                try (InputStream in = Files.newInputStream(file)) {
                    return NativeImage.read(in);
                } catch (IOException var6) {
                    return null;
                }
            }, Util.backgroundExecutor());
        }
    }

    public static boolean draw(GuiGraphics g, int w, int h) {
        if (none) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (loading == null && (shown < 0 || now - shownAt > 20000L)) {
            loadNext();
        }

        if (loading != null && loading.isDone()) {
            NativeImage image = loading.getNow(null);
            loading = null;
            if (image != null) {
                int slot = shown < 0 ? 0 : 1 - shown;
                SIZE[slot] = new int[]{image.getWidth(), image.getHeight()};
                mc.getTextureManager().register(SLOTS[slot], new DynamicTexture(() -> "zenclient title screenshot", image));
                shown = slot;
                shownAt = now;
            } else if (shown < 0) {
                none = true;
                return false;
            }
        }

        if (shown < 0) {
            g.fill(0, 0, w, h, -16777216);
            return true;
        }

        long age = now - shownAt;
        int previous = 1 - shown;
        if (age < 1500L && SIZE[previous] != null) {
            drawOne(g, w, h, previous, now - shownAt + 20000L, 1.0F);
        }

        drawOne(g, w, h, shown, age, Math.min(1.0F, (float)age / 1500.0F));
        g.fill(0, 0, w, h, 1342177280);
        Draw.gradientV(g, 0, h / 2, w, h, 0, -1342177280);
        return true;
    }

    private static void drawOne(GuiGraphics g, int w, int h, int slot, long age, float alpha) {
        int tw = SIZE[slot][0];
        int th = SIZE[slot][1];
        float zoom = 1.0F + 0.08F * Math.min(1.0F, (float)age / 21500.0F);
        float scale = Math.min((float)tw / w, (float)th / h) / zoom;
        int uw = Math.round(w * scale);
        int vh = Math.round(h * scale);
        float drift = Math.min(1.0F, (float)age / 21500.0F);
        int u = Math.round((tw - uw) * (0.3F + 0.4F * drift));
        int v = (th - vh) / 2;
        int color = Math.round(alpha * 255.0F) << 24 | 16777215;
        g.blit(RenderPipelines.GUI_TEXTURED, SLOTS[slot], 0, 0, u, v, w, h, uw, vh, tw, th, color);
    }
}
