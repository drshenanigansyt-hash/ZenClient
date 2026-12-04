package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.contextualbar.ExperienceBarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ExperienceBarRenderer.class)
public abstract class XpBarStyleMixin {
    @WrapOperation(
        method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
        ),
        require = 0
    )
    private void zenclient$track(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.xpBar(g, x, y, w, h, false);
        } else {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h});
        }
    }

    @WrapOperation(
        method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"
        ),
        require = 0
    )
    private void zenclient$fill(
        GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int spriteW, int spriteH, int u, int v, int x, int y, int w, int h, Operation<Void> original
    ) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.xpBar(g, x, y, w, h, true);
        } else {
            original.call(new Object[]{g, pipeline, sprite, spriteW, spriteH, u, v, x, y, w, h});
        }
    }
}
