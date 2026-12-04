package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(
    targets = {
            "net/minecraft/client/gui/components/ChatComponent$DrawingBackgroundGraphicsAccess",
            "net/minecraft/client/gui/components/ChatComponent$DrawingFocusedGraphicsAccess"
    }
)
public abstract class ChatStyleMixin {
    @WrapOperation(method = "fill(IIIII)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 0)
    private void zenclient$line(GuiGraphics g, int x1, int y1, int x2, int y2, int color, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud() && x2 - x1 > 20) {
            ZenUi.chatLine(g, x1, y1, x2, y2, color);
        } else {
            original.call(new Object[]{g, x1, y1, x2, y2, color});
        }
    }
}
