package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.allan.zenclient.gui.NeonWidgets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Shadow
    protected double value;

    @WrapOperation(
        method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
            ordinal = 0
        )
    )
    private void zenclient$track(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
        if (!NeonWidgets.enabled()) {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h, color});
        } else {
            AbstractSliderButton self = (AbstractSliderButton)(Object)this;
            NeonWidgets.drawSlider(g, self, x, y, w, h, this.value, self.active, self.isHoveredOrFocused(), (color >>> 24) / 255.0F);
        }
    }

    @WrapOperation(
        method = "renderWidget(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
            ordinal = 1
        )
    )
    private void zenclient$handle(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
        if (!NeonWidgets.enabled()) {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h, color});
        }
    }
}
