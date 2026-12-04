package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatScreen.class)
public abstract class ChatScreenStyleMixin {
    @WrapOperation(
        method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V", ordinal = 0),
        require = 0
    )
    private void zenclient$input(GuiGraphics g, int x1, int y1, int x2, int y2, int color, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.styledHud()) {
            ZenUi.editBox(g, x1, y1, x2 - x1, y2 - y1, true, System.currentTimeMillis());
        } else {
            original.call(new Object[]{g, x1, y1, x2, y2, color});
        }
    }
}
