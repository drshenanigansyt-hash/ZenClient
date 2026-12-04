package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerTabOverlay.class)
public abstract class TabListStyleMixin {
    @WrapOperation(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"),
        require = 0
    )
    private void zenclient$panel(GuiGraphics g, int x1, int y1, int x2, int y2, int color, Operation<Void> original) {
        if (Modules.interfaceModule == null || !Modules.interfaceModule.styledHud()) {
            original.call(new Object[]{g, x1, y1, x2, y2, color});
        } else if (color == Integer.MIN_VALUE) {
            ZenUi.glass(g, x1, y1, x2, y2, 0.62F);
        } else {
            ZenUi.tabCell(g, x1, y1, x2, y2);
        }
    }
}
