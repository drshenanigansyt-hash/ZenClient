package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    /** Safe Walk: the edge check that sneaking uses, always on for you. */
    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void zenclient$safeWalk(CallbackInfoReturnable<Boolean> cir) {
        if ((Object)this instanceof LocalPlayer self
            && (Modules.safeWalk != null && Modules.safeWalk.isActive() || fr.allan.zenclient.module.bedwars.BridgeAssist.holds(self))) {
            cir.setReturnValue(true);
        }
    }
}
