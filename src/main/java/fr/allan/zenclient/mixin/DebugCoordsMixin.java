package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.modules.NameProtect;
import net.minecraft.client.gui.components.debug.DebugEntryLookingAtBlock;
import net.minecraft.client.gui.components.debug.DebugEntryLookingAtFluid;
import net.minecraft.client.gui.components.debug.DebugEntryPosition;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** NameProtect "Hide coordinates": the F3 position / block / chunk / targeted lines show ???. */
@Mixin({DebugEntryPosition.class, DebugEntryLookingAtBlock.class, DebugEntryLookingAtFluid.class})
public abstract class DebugCoordsMixin {
    @ModifyVariable(method = "display", at = @At("HEAD"), argsOnly = true)
    private DebugScreenDisplayer zenclient$hideCoords(DebugScreenDisplayer displayer) {
        return NameProtect.wrapDebug(displayer);
    }
}
