package fr.allan.zenclient.mixin;

import fr.allan.zenclient.util.JoinWatch;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class JoinTimingMixin {
    @Inject(method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V", at = @At("HEAD"), require = 0)
    private void zenclient$loginStart(CallbackInfo ci) {
        JoinWatch.begin("handleLogin");
    }

    @Inject(method = "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V", at = @At("RETURN"), require = 0)
    private void zenclient$loginEnd(CallbackInfo ci) {
        JoinWatch.end("handleLogin");
    }

    @Inject(method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V", at = @At("HEAD"), require = 0)
    private void zenclient$respawnStart(CallbackInfo ci) {
        JoinWatch.begin("handleRespawn");
    }

    @Inject(method = "handleRespawn(Lnet/minecraft/network/protocol/game/ClientboundRespawnPacket;)V", at = @At("RETURN"), require = 0)
    private void zenclient$respawnEnd(CallbackInfo ci) {
        JoinWatch.end("handleRespawn");
    }
}
