package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public abstract class WeatherEffectRendererMixin {
    @Inject(
        method = "render(Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/client/renderer/state/WeatherRenderState;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void zenclient$noWeather(CallbackInfo ci) {
        if (Modules.noRender != null && Modules.noRender.weather()) {
            ci.cancel();
        }
    }
}
