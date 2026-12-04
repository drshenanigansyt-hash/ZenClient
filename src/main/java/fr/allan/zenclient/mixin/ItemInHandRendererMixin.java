package fr.allan.zenclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD")
    )
    private void zenclient$moveHand(
        AbstractClientPlayer player,
        float partialTick,
        float pitch,
        InteractionHand hand,
        float swing,
        ItemStack stack,
        float equip,
        PoseStack pose,
        SubmitNodeCollector collector,
        int light,
        CallbackInfo ci
    ) {
        pose.pushPose();
        if (Modules.viewModel != null && Modules.viewModel.isActive() && (hand == InteractionHand.MAIN_HAND || !Modules.viewModel.mainHandOnly())) {
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
            pose.translate(Modules.viewModel.x() * side, Modules.viewModel.y(), Modules.viewModel.z());
            float rx = Modules.viewModel.rotX();
            float ry = Modules.viewModel.rotY();
            float rz = Modules.viewModel.rotZ();
            if (rx != 0.0F || ry != 0.0F || rz != 0.0F) {
                // Pivot around where the hand sits on screen, not around the camera; Y/Z mirrored for the left arm.
                pose.translate(0.56F * side, -0.52F, -0.72F);
                pose.mulPose(Axis.XP.rotationDegrees(rx));
                pose.mulPose(Axis.YP.rotationDegrees(ry * side));
                pose.mulPose(Axis.ZP.rotationDegrees(rz * side));
                pose.translate(-0.56F * side, 0.52F, 0.72F);
            }
        }
    }

    @Inject(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("RETURN")
    )
    private void zenclient$restoreHand(
        AbstractClientPlayer player,
        float partialTick,
        float pitch,
        InteractionHand hand,
        float swing,
        ItemStack stack,
        float equip,
        PoseStack pose,
        SubmitNodeCollector collector,
        int light,
        CallbackInfo ci
    ) {
        pose.popPose();
    }

    @Inject(
        method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD")
    )
    private void zenclient$itemSize(
        LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci
    ) {
        if (Modules.viewModel != null && Modules.viewModel.isActive() && context.firstPerson()) {
            float s = Modules.viewModel.size();
            pose.scale(s, s, s);
        }
        if (Modules.swordBlock != null && Modules.swordBlock.isActive() && context.firstPerson() && stack == entity.getMainHandItem()) {
            HumanoidArm arm = entity.getMainArm();
            float partial = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            Modules.swordBlock.transform(pose, stack, arm, entity.getAttackAnim(partial));
        }
    }
}
