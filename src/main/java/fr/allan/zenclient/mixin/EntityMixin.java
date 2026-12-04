package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void zenclient$freecamTurn(double dx, double dy, CallbackInfo ci) {
        if ((Object)this instanceof LocalPlayer) {
            if (Modules.freecam != null && Modules.freecam.isActive()) {
                Modules.freecam.turn(dx, dy);
                ci.cancel();
            } else if (Modules.freelook != null && Modules.freelook.looking()) {
                Modules.freelook.turn(dx, dy);
                ci.cancel();
            }
        }
    }

    @ModifyVariable(method = "turn", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double zenclient$zoomTurnX(double dx) {
        return (Object)this instanceof LocalPlayer && Modules.zoom != null ? dx * Modules.zoom.mouseScale() : dx;
    }

    @ModifyVariable(method = "turn", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double zenclient$zoomTurnY(double dy) {
        return (Object)this instanceof LocalPlayer && Modules.zoom != null ? dy * Modules.zoom.mouseScale() : dy;
    }
}
