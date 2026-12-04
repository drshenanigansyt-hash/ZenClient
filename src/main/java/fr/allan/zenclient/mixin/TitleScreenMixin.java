package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.gui.TitleArt;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    private static boolean zenclient$redesigned() {
        return Modules.interfaceModule != null && Modules.interfaceModule.titleScreen();
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;renderLogo(Lnet/minecraft/client/gui/GuiGraphics;IF)V")
    )
    private void zenclient$logo(LogoRenderer logo, GuiGraphics g, int width, float alpha, Operation<Void> original) {
        if (zenclient$redesigned()) {
            TitleArt.drawLogo(g, width, alpha);
        } else {
            original.call(new Object[]{logo, g, width, alpha});
        }
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/SplashRenderer;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/client/gui/Font;F)V"
        )
    )
    private void zenclient$splash(SplashRenderer splash, GuiGraphics g, int width, Font font, float alpha, Operation<Void> original) {
        if (!zenclient$redesigned()) {
            original.call(new Object[]{splash, g, width, font, alpha});
        }
    }
}
