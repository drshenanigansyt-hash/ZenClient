package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.LoadingArt;
import fr.allan.zenclient.gui.TitleArt;
import fr.allan.zenclient.gui.ZenPause;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderPanorama(Lnet/minecraft/client/gui/GuiGraphics;F)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$background(GuiGraphics g, float partialTick, CallbackInfo ci) {
        Screen self = (Screen)(Object)this;
        if (LoadingArt.enabled() && LoadingArt.isLoadingScreen(self)) {
            LoadingArt.drawTunnel(g, self.width, self.height, LoadingArt.Palette.THEME);
            ci.cancel();
        } else if (Modules.interfaceModule != null && Modules.interfaceModule.titleScreen()) {
            TitleArt.drawBackground(g, self.width, self.height);
            ci.cancel();
        }
    }

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"), require = 0)
    private void zenclient$worldBackdrop(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Screen self = (Screen)(Object)this;
        if (Minecraft.getInstance().level != null
            && !self.isInGameUi()
            && !(self instanceof PauseScreen)
            && !LoadingArt.isLoadingScreen(self)
            && Modules.interfaceModule != null
            && Modules.interfaceModule.menuBackdrop()) {
            ZenPause.backdrop(g, self, self.width, self.height);
        }
    }

    @Inject(method = "renderBlurredBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$sharpTunnel(GuiGraphics g, CallbackInfo ci) {
        if (LoadingArt.enabled() && LoadingArt.isLoadingScreen((Screen)(Object)this)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$noVeil(GuiGraphics g, CallbackInfo ci) {
        if (LoadingArt.enabled() && LoadingArt.isLoadingScreen((Screen)(Object)this)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderTransparentBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"))
    private void zenclient$inventoryBlur(GuiGraphics g, CallbackInfo ci) {
        if ((Object)this instanceof AbstractContainerScreen
            && Minecraft.getInstance().level != null
            && Modules.interfaceModule != null
            && Modules.interfaceModule.inventoryBlur()) {
            try {
                g.blurBeforeThisStratum();
            } catch (IllegalStateException var4) {
            }
        }
    }
}
