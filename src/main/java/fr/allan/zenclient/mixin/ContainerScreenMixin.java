package fr.allan.zenclient.mixin;

import fr.allan.zenclient.gui.ZenHud;
import fr.allan.zenclient.gui.ZenUi;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Shadow
    protected Slot hoveredSlot;
    @Shadow
    protected int leftPos;
    @Shadow
    protected int topPos;
    @Shadow
    protected int imageWidth;
    @Shadow
    protected int imageHeight;

    @Inject(method = "renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"), require = 0)
    private void zenclient$frame(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.animatedInventory()) {
            ZenUi.containerFrame(g, this.leftPos, this.topPos, this.imageWidth, this.imageHeight, System.currentTimeMillis());
        }
    }

    @Inject(method = "renderSlotHighlightBack(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenclient$highlightBack(GuiGraphics g, CallbackInfo ci) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.animatedInventory()) {
            ZenHud.slotBack(g, this.hoveredSlot);
            ci.cancel();
        }
    }

    @Inject(method = "renderSlotHighlightFront(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenclient$highlightFront(GuiGraphics g, CallbackInfo ci) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.animatedInventory()) {
            ZenHud.slotFront(g);
            ci.cancel();
        }
    }
}
