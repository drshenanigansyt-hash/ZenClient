package fr.allan.zenclient.mixin;

import fr.allan.zenclient.fun.SessionStats;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Unique
    private boolean zenclient$holdsBlock;

    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void zenclient$hitMarker(Player player, Entity target, CallbackInfo ci) {
        // Breach Swap first: the mace must be in hand before attack() sends the held slot
        if (Modules.breachSwap != null) {
            fr.allan.zenclient.util.Safe.run(Modules.breachSwap, "attack", () -> Modules.breachSwap.beforeAttack(target));
        }
        if (Modules.combatHud != null) {
            Modules.combatHud.onAttack(target);
        }

        if (Modules.ambience != null) {
            Modules.ambience.onAttack(target);
        }

        SessionStats.onAttack(target);
        if (Modules.hitCrystal != null) {
            fr.allan.zenclient.util.Safe.run(Modules.hitCrystal, "attack", () -> Modules.hitCrystal.onAttack(target));
        }
        if (Modules.sTap != null) {
            fr.allan.zenclient.util.Safe.run(Modules.sTap, "attack", () -> Modules.sTap.onAttack(target));
        }
        if (Modules.sprintReset != null) {
            fr.allan.zenclient.util.Safe.run(Modules.sprintReset, "attack", () -> Modules.sprintReset.onAttack(target));
        }
    }

    @Inject(method = "attack(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void zenclient$afterAttack(Player player, Entity target, CallbackInfo ci) {
        if (Modules.insaneCrystals != null) {
            fr.allan.zenclient.util.Safe.run(Modules.insaneCrystals, "attack", () -> Modules.insaneCrystals.afterAttack(target));
        }
        if (Modules.stunWeb != null) {
            fr.allan.zenclient.util.Safe.run(Modules.stunWeb, "attack", () -> Modules.stunWeb.afterAttack(target));
        }
        if (Modules.targetGlow != null) {
            Modules.targetGlow.afterAttack(target);
        }
        if (Modules.targetHud != null) {
            fr.allan.zenclient.util.Safe.run(Modules.targetHud, "attack", () -> Modules.targetHud.onAttack(target));
        }
        if (Modules.combatTag != null) {
            fr.allan.zenclient.util.Safe.run(Modules.combatTag, "attack", () -> Modules.combatTag.onAttack(target));
        }
        if (Modules.killEffects != null) {
            fr.allan.zenclient.util.Safe.run(Modules.killEffects, "attack", () -> Modules.killEffects.onAttack(target));
        }
    }

    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"))
    private void zenclient$broken(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) {
            SessionStats.onBroken();
        }

        if (Modules.revealProbe != null) {
            Modules.revealProbe.onOwnChange(pos);
        }
    }

    @Inject(method = "startDestroyBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z", at = @At("HEAD"))
    private void zenclient$startDigging(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (Modules.revealProbe != null) {
            Modules.revealProbe.onOwnChange(pos);
        }
    }

    @Inject(
        method = "useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
        at = @At("HEAD")
    )
    private void zenclient$beforeUse(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        this.zenclient$holdsBlock = player.getItemInHand(hand).getItem() instanceof BlockItem;
    }

    @Inject(
        method = "useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;",
        at = @At("RETURN")
    )
    private void zenclient$afterUse(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (this.zenclient$holdsBlock && cir.getReturnValue().consumesAction()) {
            SessionStats.onPlaced();
            if (Modules.revealProbe != null) {
                Modules.revealProbe.onOwnChange(hit.getBlockPos().relative(hit.getDirection()));
            }
        }
    }
}
