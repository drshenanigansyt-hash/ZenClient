package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.allan.zenclient.gui.ZenHud;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(
        method = "renderTextureOverlay(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/resources/Identifier;F)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void zenclient$noOverlay(CallbackInfo ci) {
        if (Modules.noRender != null && Modules.noRender.overlays()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderCrosshair(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$crosshair(GuiGraphics g, DeltaTracker tracker, CallbackInfo ci) {
        if (Modules.crosshair != null && Modules.crosshair.isActive()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.getCameraType().isFirstPerson() && mc.gameMode != null && mc.gameMode.getPlayerMode() != GameType.SPECTATOR) {
                Modules.crosshair.draw(g);
            }

            ci.cancel();
        }
    }

    @WrapOperation(
        method = "renderItemHotbar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            ordinal = 0
        ),
        require = 0
    )
    private void zenclient$hotbar(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.neonHotbar()) {
            ZenHud.hotbar(g, x, y, w, h);
        } else {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h});
        }
    }

    @WrapOperation(
        method = "renderItemHotbar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V",
            ordinal = 1
        ),
        require = 0
    )
    private void zenclient$hotbarSelection(GuiGraphics g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h, Operation<Void> original) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.neonHotbar()) {
            ZenHud.selection(g, x, y, w, h);
        } else {
            original.call(new Object[]{g, pipeline, sprite, x, y, w, h});
        }
    }

    @Inject(
        method = "renderHearts(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void zenclient$hearts(
        GuiGraphics g,
        Player player,
        int x,
        int y,
        int rowHeight,
        int regenerating,
        float maxHealth,
        int health,
        int displayHealth,
        int absorption,
        boolean blinking,
        CallbackInfo ci
    ) {
        if (Modules.healthBar != null && Modules.healthBar.isActive()) {
            Modules.healthBar.drawBar(g, player, x, y);
            ci.cancel();
        }
    }
}
