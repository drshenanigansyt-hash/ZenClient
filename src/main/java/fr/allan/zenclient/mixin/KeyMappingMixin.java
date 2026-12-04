package fr.allan.zenclient.mixin;

import com.mojang.blaze3d.platform.InputConstants.Key;
import fr.allan.zenclient.module.Modules;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "click(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V", at = @At("HEAD"))
    private static void zenclient$countClick(Key key, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (Modules.keystrokes != null && mc.options != null && mc.screen == null) {
            if (key.equals(KeyBindingHelper.getBoundKeyOf(mc.options.keyAttack))) {
                Modules.keystrokes.leftClick();
            } else if (key.equals(KeyBindingHelper.getBoundKeyOf(mc.options.keyUse))) {
                Modules.keystrokes.rightClick();
            }
        }
    }
}
