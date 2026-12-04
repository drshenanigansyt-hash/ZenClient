package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
public abstract class TooltipRenderUtilMixin {
    @Inject(
        method = "renderTooltipBackground(Lnet/minecraft/client/gui/GuiGraphics;IIIILnet/minecraft/resources/Identifier;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void zenclient$themed(GuiGraphics g, int x, int y, int w, int h, Identifier style, CallbackInfo ci) {
        if (style == null && Modules.interfaceModule != null && Modules.interfaceModule.themedTooltips()) {
            Theme t = ThemeManager.current();
            int x1 = x - 4;
            int y1 = y - 4;
            int x2 = x + w + 4;
            int y2 = y + h + 4;
            g.fill(x1, y1, x2, y2, -267383272);
            int top = t.accent | 0xFF000000;
            int bottom = t.accent2 | 0xFF000000;
            Draw.gradientH(g, x1, y1, x2, y1 + 1, top, bottom);
            Draw.gradientH(g, x1, y2 - 1, x2, y2, bottom, top);
            Draw.gradientV(g, x1, y1, x1 + 1, y2, top, bottom);
            Draw.gradientV(g, x2 - 1, y1, x2, y2, bottom, top);
            g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, Draw.fade(top, 0.25F));
            ci.cancel();
        }
    }
}
