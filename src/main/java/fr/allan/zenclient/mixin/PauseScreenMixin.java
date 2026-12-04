package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.ZenPause;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {
    @Shadow
    @Final
    private boolean showPauseMenu;

    private static int[] zenclient$widgetBounds(Screen s) {
        int x1 = Integer.MAX_VALUE;
        int y1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE;
        int y2 = Integer.MIN_VALUE;
        boolean any = false;

        for (GuiEventListener child : s.children()) {
            if (child instanceof AbstractWidget widget && widget.visible) {
                int cx = widget.getX() + widget.getWidth() / 2;
                if (Math.abs(cx - s.width / 2) <= 140 && widget.getY() >= 30) {
                    x1 = Math.min(x1, widget.getX());
                    y1 = Math.min(y1, widget.getY());
                    x2 = Math.max(x2, widget.getX() + widget.getWidth());
                    y2 = Math.max(y2, widget.getY() + widget.getHeight());
                    any = true;
                }
            }
        }

        return any ? new int[]{x1, y1, x2, y2} : null;
    }

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"), require = 0)
    private void zenclient$background(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this.showPauseMenu && Modules.interfaceModule != null && Modules.interfaceModule.pauseBackground()) {
            Screen self = (Screen)(Object)this;
            ZenPause.draw(g, self, self.width, self.height, zenclient$widgetBounds(self));
        }
    }
}
