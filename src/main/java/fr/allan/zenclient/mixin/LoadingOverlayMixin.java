package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.Splash;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow
    @Final
    private boolean fadeIn;
    @Shadow
    private float currentProgress;
    @Shadow
    private long fadeOutStart;
    @Shadow
    private long fadeInStart;

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"))
    private void zenclient$splash(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.startupAnimation()) {
            long now = Util.getMillis();
            float fadeOut = this.fadeOutStart > -1L ? (float)(now - this.fadeOutStart) / 1000.0F : -1.0F;
            float alpha;
            if (fadeOut >= 1.0F) {
                alpha = 1.0F - Mth.clamp(fadeOut - 1.0F, 0.0F, 1.0F);
            } else if (this.fadeIn) {
                alpha = this.fadeInStart > -1L ? Mth.clamp((float)(now - this.fadeInStart) / 500.0F, 0.0F, 1.0F) : 0.0F;
            } else {
                alpha = 1.0F;
            }

            Splash.draw(g, alpha, this.currentProgress, fadeOut < 1.0F, this);
        }
    }
}
