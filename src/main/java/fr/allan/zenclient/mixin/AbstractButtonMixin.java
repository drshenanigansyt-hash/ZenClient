package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.NeonWidgets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "renderDefaultSprite(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$neon(GuiGraphics g, CallbackInfo ci) {
        if (NeonWidgets.enabled()) {
            AbstractButton self = (AbstractButton)(Object)this;
            float alpha = fr.allan.zenclient.late.Access.of(AbstractWidgetAccessor.class, self).zenclient$alpha();
            NeonWidgets.drawButton(g, self, self.getX(), self.getY(), self.getWidth(), self.getHeight(), self.active, self.isHoveredOrFocused(), alpha);
            ci.cancel();
        }
    }
}
