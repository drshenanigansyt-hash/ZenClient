package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class SidebarStyleMixin {
    @WrapOperation(
        method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0),
        require = 0
    )
    private void zenclient$title(GuiGraphics g, int x1, int y1, int x2, int y2, int color, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.sidebarTitle(g, x1, y1, x2, y2);
        } else {
            original.call(new Object[]{g, x1, y1, x2, y2, color});
        }
    }

    @WrapOperation(
        method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/scores/Objective;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 1),
        require = 0
    )
    private void zenclient$body(GuiGraphics g, int x1, int y1, int x2, int y2, int color, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.sidebarBody(g, x1, y1, x2, y2);
        } else {
            original.call(new Object[]{g, x1, y1, x2, y2, color});
        }
    }
}
