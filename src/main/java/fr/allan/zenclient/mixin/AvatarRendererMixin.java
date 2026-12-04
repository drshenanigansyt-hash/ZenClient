package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("RETURN")
    )
    private void zenclient$cape(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (avatar == Minecraft.getInstance().player && Modules.cosmetics != null && Modules.cosmetics.wearsCape()) {
            state.skin = Modules.cosmetics.withCape(state.skin);
            state.showCape = true;
        }
    }
}
