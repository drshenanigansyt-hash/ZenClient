package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    private static final String UPDATE = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V";
    private static final float FAR = 1.0E7F;

    private static float zenclient$far(float value) {
        return Modules.noRender != null && Modules.noRender.fog() ? 1.0E7F : value;
    }

    @ModifyArg(
        method = "setupFog",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
        index = 3
    )
    private float zenclient$environmentStart(float value) {
        return zenclient$far(value);
    }

    @ModifyArg(
        method = "setupFog",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
        index = 4
    )
    private float zenclient$environmentEnd(float value) {
        return zenclient$far(value);
    }

    @ModifyArg(
        method = "setupFog",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
        index = 5
    )
    private float zenclient$distanceStart(float value) {
        return zenclient$far(value);
    }

    @ModifyArg(
        method = "setupFog",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
        index = 6
    )
    private float zenclient$distanceEnd(float value) {
        return zenclient$far(value);
    }
}
