package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    private static boolean zenclient$fullbright() {
        return Modules.fullbright != null && Modules.fullbright.isActive();
    }

    @ModifyExpressionValue(
        method = "updateLightTexture(F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z", ordinal = 0)
    )
    private boolean zenclient$seesInTheDark(boolean original) {
        return original || zenclient$fullbright();
    }

    @WrapOperation(
        method = "updateLightTexture(F)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F")
    )
    private float zenclient$fullStrength(LivingEntity entity, float partialTick, Operation<Float> original) {
        return zenclient$fullbright() ? 1.0F : (Float)original.call(new Object[]{entity, partialTick});
    }
}
