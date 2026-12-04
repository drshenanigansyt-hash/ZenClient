package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.JoinWatch;
import fr.allan.zenclient.util.ZenSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow
    private int rightClickDelay;

    @Inject(method = "setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;)V", at = @At("HEAD"), require = 0)
    private void zenclient$levelStart(CallbackInfo ci) {
        JoinWatch.begin("Minecraft.setLevel");
    }

    @Inject(method = "setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;)V", at = @At("RETURN"), require = 0)
    private void zenclient$levelEnd(CallbackInfo ci) {
        JoinWatch.end("Minecraft.setLevel");
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void zenclient$noAttack(CallbackInfoReturnable<Boolean> cir) {
        if (Modules.freecam != null && Modules.freecam.blocksInteractions()) {
            cir.setReturnValue(false);
        } else if (Modules.schematicBuilder != null && Modules.schematicBuilder.selectionClick(true)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void zenclient$noUse(CallbackInfo ci) {
        if (Modules.freecam != null && Modules.freecam.blocksInteractions()) {
            ci.cancel();
        } else if (Modules.schematicBuilder != null && Modules.schematicBuilder.selectionClick(false)) {
            this.rightClickDelay = 4;
            ci.cancel();
        } else if (Modules.schematicBuilder != null && Modules.schematicBuilder.easyPlaceClick()) {
            this.rightClickDelay = 4;
            ci.cancel();
        }
    }

    // Insane Crystals: shorter right-click delay while holding crystals (vanilla sets 4 at the start of startUseItem)
    @Inject(method = "startUseItem", at = @At("RETURN")) // every return: a successful placement returns early
    private void zenclient$crystalDelay(CallbackInfo ci) {
        if (Modules.insaneCrystals != null) {
            int d = Modules.insaneCrystals.placeDelay();
            if (d >= 0 && this.rightClickDelay > d) {
                this.rightClickDelay = d;
            }
        }

        if (fr.allan.zenclient.module.modules.FastPlace.instance != null) {
            int d = fr.allan.zenclient.module.modules.FastPlace.instance.placeDelay();
            if (d >= 0 && this.rightClickDelay > d) {
                this.rightClickDelay = d;
            }
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void zenclient$noContinue(boolean leftClick, CallbackInfo ci) {
        if (Modules.freecam != null && Modules.freecam.blocksInteractions()) {
            ci.cancel();
        } else if (leftClick && Modules.schematicBuilder != null && Modules.schematicBuilder.holdsSelectionTool()) {
            ci.cancel();
        }
    }

    @Inject(method = "getSituationalMusic()Lnet/minecraft/sounds/Music;", at = @At("RETURN"), cancellable = true)
    private void zenclient$menuMusic(CallbackInfoReturnable<Music> cir) {
        if (cir.getReturnValue() == Musics.MENU && Modules.interfaceModule != null && Modules.interfaceModule.menuMusic()) {
            cir.setReturnValue(ZenSounds.MENU);
        }
    }

    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void zenclient$noPick(CallbackInfo ci) {
        if (Modules.freecam != null && Modules.freecam.blocksInteractions()) {
            ci.cancel();
        }
    }
}
