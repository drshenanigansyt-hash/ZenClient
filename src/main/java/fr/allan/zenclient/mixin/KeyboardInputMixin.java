package fr.allan.zenclient.mixin;

import fr.allan.zenclient.late.Access;
import fr.allan.zenclient.module.Modules;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void zenclient$input(CallbackInfo ci) {
        KeyboardInput self = (KeyboardInput)(Object)this;
        if (Modules.freecam != null && Modules.freecam.isActive()) {
            Modules.freecam.handleInput(self.keyPresses);
            self.keyPresses = Input.EMPTY;
            Access.of(ClientInputAccessor.class, self).zenclient$setMoveVector(Vec2.ZERO);
        } else {
            Input bot = Modules.schematicBuilder == null ? null : Modules.schematicBuilder.botInput();
            if (bot != null) {
                self.keyPresses = bot;
                float forward = bot.forward() == bot.backward() ? 0.0F : (bot.forward() ? 1.0F : -1.0F);
                float side = bot.left() == bot.right() ? 0.0F : (bot.left() ? 1.0F : -1.0F);
                Access.of(ClientInputAccessor.class, self).zenclient$setMoveVector(new Vec2(side, forward).normalized());
            }
        }
    }
}
