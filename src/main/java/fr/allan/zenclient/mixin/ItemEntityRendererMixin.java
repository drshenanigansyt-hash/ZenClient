package fr.allan.zenclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    private static boolean zenclient$physics() {
        return Modules.itemPhysics != null && Modules.itemPhysics.isActive();
    }

    @WrapOperation(
        method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0)
    )
    private void zenclient$noBob(PoseStack pose, float x, float y, float z, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState state) {
        if (zenclient$physics()) {
            AABB box = state.item.getModelBoundingBox();
            original.call(new Object[]{pose, 0.0F, (float)(box.getZsize() * 0.5) + 0.01F, 0.0F});
        } else {
            original.call(new Object[]{pose, x, y, z});
        }
    }

    @WrapOperation(
        method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionfc;)V", ordinal = 0)
    )
    private void zenclient$lieFlat(PoseStack pose, Quaternionfc spin, Operation<Void> original, @Local(argsOnly = true) ItemEntityRenderState state) {
        if (zenclient$physics()) {
            original.call(new Object[]{pose, Axis.YP.rotation(state.bobOffset)});
            original.call(new Object[]{pose, Axis.XP.rotationDegrees(90.0F)});
        } else {
            original.call(new Object[]{pose, spin});
        }
    }
}
