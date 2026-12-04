package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.NewChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    // HEAD also runs on the network thread before the packet is handed to the game thread: only look on the game thread
    @Unique
    private static void zenclient$beforeChange(BlockPos pos, BlockState neu) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread() && mc.level != null) {
            BlockState old = mc.level.getBlockState(pos);
            if (old != neu) {
                BlockPos fixed = pos.immutable();
                if (Modules.leakFinder != null) {
                    Modules.leakFinder.onBlockChange(fixed, old, neu);
                }

                if (Modules.revealProbe != null) {
                    Modules.revealProbe.onBlockChange(fixed, old, neu);
                }

                if (Modules.activityFinder != null) {
                    fr.allan.zenclient.util.Safe.run(Modules.activityFinder, "block change", () -> Modules.activityFinder.onBlockChange(fixed, old, neu));
                }
            }
        }
    }

    @Inject(method = "handleBlockUpdate(Lnet/minecraft/network/protocol/game/ClientboundBlockUpdatePacket;)V", at = @At("HEAD"))
    private void zenclient$beforeBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        zenclient$beforeChange(packet.getPos(), packet.getBlockState());
    }

    @Inject(method = "handleChunkBlocksUpdate(Lnet/minecraft/network/protocol/game/ClientboundSectionBlocksUpdatePacket;)V", at = @At("HEAD"))
    private void zenclient$beforeSectionUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) {
            packet.runUpdates(ClientPacketListenerMixin::zenclient$beforeChange);
        }
    }

    @Inject(method = "handleSoundEvent(Lnet/minecraft/network/protocol/game/ClientboundSoundPacket;)V", at = @At("TAIL"))
    private void zenclient$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if (Modules.leakFinder != null) {
            Modules.leakFinder.onSound(packet);
        }
    }

    @Inject(method = "handleLevelEvent(Lnet/minecraft/network/protocol/game/ClientboundLevelEventPacket;)V", at = @At("TAIL"))
    private void zenclient$levelEvent(ClientboundLevelEventPacket packet, CallbackInfo ci) {
        if (Modules.leakFinder != null) {
            Modules.leakFinder.onLevelEvent(packet);
        }
    }

    @Inject(method = "handleBlockEvent(Lnet/minecraft/network/protocol/game/ClientboundBlockEventPacket;)V", at = @At("TAIL"))
    private void zenclient$blockEvent(ClientboundBlockEventPacket packet, CallbackInfo ci) {
        if (Modules.leakFinder != null) {
            Modules.leakFinder.onBlockEvent(packet);
        }
    }

    @Inject(method = "handleBlockUpdate(Lnet/minecraft/network/protocol/game/ClientboundBlockUpdatePacket;)V", at = @At("TAIL"))
    private void zenclient$blockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (Modules.newChunks != null) {
            Modules.newChunks.onBlockUpdate(packet.getPos(), packet.getBlockState());
        }
    }

    @Inject(method = "handleSetTime(Lnet/minecraft/network/protocol/game/ClientboundSetTimePacket;)V", at = @At("TAIL"))
    private void zenclient$time(ClientboundSetTimePacket packet, CallbackInfo ci) {
        if (Modules.lagMeter != null) {
            Modules.lagMeter.onTimeUpdate(packet.gameTime());
        }
    }

    @Inject(method = "handleChunkBlocksUpdate(Lnet/minecraft/network/protocol/game/ClientboundSectionBlocksUpdatePacket;)V", at = @At("TAIL"))
    private void zenclient$sectionUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (Modules.newChunks != null) {
            NewChunks var10001 = Modules.newChunks;
            packet.runUpdates(var10001::onBlockUpdate);
        }
    }

    @Inject(method = "handleHurtAnimation(Lnet/minecraft/network/protocol/game/ClientboundHurtAnimationPacket;)V", at = @At("TAIL"))
    private void zenclient$hurt(ClientboundHurtAnimationPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (Modules.combatHud != null && mc.player != null && packet.id() == mc.player.getId()) {
            Modules.combatHud.onHurt(packet.yaw());
        }
    }

    // Activity Finder: light baselines (chunk loads) and light changes. HEAD on the game thread only: the handler runs once
    // on the network thread first, and queues the light, so the client has not applied it yet here.
    @Inject(method = "handleLevelChunkWithLight(Lnet/minecraft/network/protocol/game/ClientboundLevelChunkWithLightPacket;)V", at = @At("HEAD"))
    private void zenclient$chunkLight(net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (Modules.activityFinder != null && Minecraft.getInstance().isSameThread()) {
            fr.allan.zenclient.util.Safe.run(
                Modules.activityFinder, "chunk light", () -> Modules.activityFinder.onChunkLight(packet.getX(), packet.getZ(), packet.getLightData())
            );
        }
    }

    @Inject(method = "handleLightUpdatePacket(Lnet/minecraft/network/protocol/game/ClientboundLightUpdatePacket;)V", at = @At("HEAD"))
    private void zenclient$lightUpdate(net.minecraft.network.protocol.game.ClientboundLightUpdatePacket packet, CallbackInfo ci) {
        if (Modules.activityFinder != null && Minecraft.getInstance().isSameThread()) {
            fr.allan.zenclient.util.Safe.run(
                Modules.activityFinder, "light update", () -> Modules.activityFinder.onLightUpdate(packet.getX(), packet.getZ(), packet.getLightData())
            );
        }
    }

    // event 35 = a totem of undying popped (the green burst); Double Pop follows up on it
    @Inject(method = "handleEntityEvent(Lnet/minecraft/network/protocol/game/ClientboundEntityEventPacket;)V", at = @At("TAIL"))
    private void zenclient$entityEvent(net.minecraft.network.protocol.game.ClientboundEntityEventPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (packet.getEventId() == 35 && Modules.doublePop != null && mc.level != null && mc.isSameThread()) {
            fr.allan.zenclient.util.Safe.run(Modules.doublePop, "totem pop", () -> Modules.doublePop.onTotemPop(packet.getEntity(mc.level)));
        }
        if (packet.getEventId() == 35 && Modules.totemHit != null && mc.level != null && mc.isSameThread()) {
            fr.allan.zenclient.util.Safe.run(Modules.totemHit, "totem pop", () -> Modules.totemHit.onTotemPop(packet.getEntity(mc.level)));
        }
        if (packet.getEventId() == 35 && Modules.targetHud != null && mc.level != null && mc.isSameThread()) {
            fr.allan.zenclient.util.Safe.run(Modules.targetHud, "totem pop", () -> Modules.targetHud.onTotemPop(packet.getEntity(mc.level)));
        }
    }
}
