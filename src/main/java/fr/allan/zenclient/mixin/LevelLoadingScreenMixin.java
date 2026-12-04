package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.LoadingArt;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen.Reason;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
    @Shadow
    private LevelLoadTracker loadTracker;
    @Shadow
    private float smoothedProgress;
    @Shadow
    private Reason reason;

    @Redirect(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/LevelLoadTracker;isLevelReady()Z"))
    private boolean zenclient$hold(LevelLoadTracker tracker) {
        return LoadingArt.levelReady(tracker.isLevelReady());
    }

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$tunnel(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (LoadingArt.enabled()) {
            LoadingArt.Palette palette = switch (this.reason) {
                case NETHER_PORTAL -> LoadingArt.Palette.NETHER;
                case END_PORTAL -> LoadingArt.Palette.END;
                default -> LoadingArt.Palette.THEME;
            };
            if (LoadingArt.flashOpaque()) {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), -1);
            } else {
                LoadingArt.drawTunnel(g, g.guiWidth(), g.guiHeight(), palette);
            }

            ci.cancel();
        }
    }

    @Inject(method = "drawProgressBar(Lnet/minecraft/client/gui/GuiGraphics;IIIIF)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$noBar(GuiGraphics g, int x, int y, int width, int height, float progress, CallbackInfo ci) {
        if (LoadingArt.enabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void zenclient$ring(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (LoadingArt.enabled()) {
            int w = g.guiWidth();
            int h = g.guiHeight();
            ChunkLoadStatusView view = this.loadTracker.statusView();
            float radius = view != null ? (view.radius() * 2 + 1) * 2 / 2.0F * 1.42F + 10.0F : 26.0F;
            LoadingArt.drawRing(g, w / 2.0F, h / 2.0F, radius, this.loadTracker.hasProgress() ? this.smoothedProgress : -1.0F, (String)null);
            LoadingArt.drawHint(g, w, h, true);
            LoadingArt.drawHoldFlash(g, w, h);
            LoadingArt.onFrame();
        }
    }
}
