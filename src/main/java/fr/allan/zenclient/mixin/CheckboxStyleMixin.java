package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Checkbox.class)
public abstract class CheckboxStyleMixin {
    @WrapOperation(
        method = "renderContents(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"
        ),
        require = 0
    )
    private void zenclient$box(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, int color, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledWidgets()) {
            String path = sprite.getPath();
            ZenUi.checkbox(g, x, y, w, path.contains("selected"), path.contains("highlighted"), System.currentTimeMillis());
        } else {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h, color});
        }
    }
}
