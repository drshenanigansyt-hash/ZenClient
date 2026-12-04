package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.fog.FogRenderer.FogMode;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    private FogRenderer fogRenderer;
    @Shadow
    private Camera mainCamera;

    @Inject(
        method = "renderLevel",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
            shift = Shift.AFTER
        )
    )
    private void zenclient$esp(DeltaTracker deltaTracker, CallbackInfo ci, @Local(ordinal = 0) Matrix4f projection, @Local(ordinal = 1) Matrix4f cameraRotation) {
        EspRenderer.VIEW_PROJECTION.set(projection).mul(cameraRotation);
        EspRenderer.lastCameraPos = this.mainCamera.position();
        EspRenderer.hasView = true;
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(cameraRotation);
        RenderSystem.setShaderFog(this.fogRenderer.getBuffer(FogMode.NONE));
        EspRenderer.render(poseStack.last(), this.mainCamera.position());
        if (Modules.triggerBot != null) {
            fr.allan.zenclient.util.Safe.run(Modules.triggerBot, "frame", Modules.triggerBot::onFrame);
        }
    }

    @Inject(method = "renderItemInHand(FZLorg/joml/Matrix4f;)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$noHand(CallbackInfo ci) {
        boolean freecam = Modules.freecam != null && Modules.freecam.isActive();
        boolean behind = Modules.freelook != null && Modules.freelook.looking() && Modules.freelook.thirdPerson();
        if (freecam || behind) {
            ci.cancel();
        }
    }

    @Inject(method = "bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("HEAD"), cancellable = true)
    private void zenclient$noHurtShake(CallbackInfo ci) {
        if (Modules.noRender != null && Modules.noRender.hurtCamera()) {
            ci.cancel();
        }
    }

    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), cancellable = true)
    private void zenclient$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (useFovSetting && Modules.zoom != null) {
            cir.setReturnValue(Modules.zoom.apply(Modules.photoMode.apply(cir.getReturnValue())));
        }
    }
}
