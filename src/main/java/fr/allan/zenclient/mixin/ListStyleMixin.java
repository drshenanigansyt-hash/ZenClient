package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class ListStyleMixin {
    private static boolean zenclient$on() {
        return Modules.interfaceModule != null && Modules.interfaceModule.styledWidgets();
    }

    @Inject(method = "renderListBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenclient$background(GuiGraphics g, CallbackInfo ci) {
        if (zenclient$on()) {
            AbstractWidget w = (AbstractWidget)(Object)this;
            ZenUi.listBackground(g, w.getX(), w.getY(), w.getRight(), w.getBottom(), Minecraft.getInstance().level != null);
            ci.cancel();
        }
    }

    @Inject(method = "renderListSeparators(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenclient$separators(GuiGraphics g, CallbackInfo ci) {
        if (zenclient$on()) {
            AbstractWidget w = (AbstractWidget)(Object)this;
            ZenUi.listSeparators(g, w.getX(), w.getY(), w.getRight(), w.getBottom(), System.currentTimeMillis());
            ci.cancel();
        }
    }

    @Inject(
        method = "renderSelection(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/components/AbstractSelectionList$Entry;I)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private void zenclient$selection(GuiGraphics g, @Coerce Object entry, int color, CallbackInfo ci) {
        if (zenclient$on() && entry instanceof LayoutElement row) {
            ZenUi.selection(g, row.getX(), row.getY(), row.getX() + row.getWidth(), row.getY() + row.getHeight(), color == -1, System.currentTimeMillis());
            ci.cancel();
        }
    }
}
