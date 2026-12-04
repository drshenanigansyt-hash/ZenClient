package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BossHealthOverlay.class)
public abstract class BossBarStyleMixin {
    @WrapOperation(
        method = "drawBar(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/world/BossEvent;I[Lnet/minecraft/resources/Identifier;[Lnet/minecraft/resources/Identifier;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"
        ),
        require = 0
    )
    private void zenclient$layer(
        GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int spriteW, int spriteH, int u, int v, int x, int y, int w, int h, Operation<Void> original
    ) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.bossBar(g, sprite.getPath(), x, y, w, h);
        } else {
            original.call(new Object[]{g, pipeline, sprite, spriteW, spriteH, u, v, x, y, w, h});
        }
    }
}
