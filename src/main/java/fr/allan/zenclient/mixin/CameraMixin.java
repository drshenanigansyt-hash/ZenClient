package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setPosition(Vec3 vec3);

    @Shadow
    protected abstract void setRotation(float f, float g);

    @Inject(method = "setup", at = @At("TAIL"))
    private void zenclient$freecam(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
        if (Modules.freecam != null && Modules.freecam.isActive()) {
            this.setRotation(Modules.freecam.getYaw(partialTick), Modules.freecam.getPitch(partialTick));
            this.setPosition(Modules.freecam.getPos(partialTick));
            this.detached = true;
        } else if (Modules.freelook != null && Modules.freelook.looking() && entity != null) {
            this.setRotation(Modules.freelook.getYaw(partialTick), Modules.freelook.getPitch(partialTick));
            this.setPosition(Modules.freelook.cameraPosition(entity.getEyePosition(partialTick), partialTick));
            if (Modules.freelook.thirdPerson()) {
                this.detached = true;
            }
        }
    }
}
