package fr.allan.zenclient.mixin;

import fr.allan.zenclient.module.modules.NameProtect;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** NameProtect: all text the game draws goes through prepareText, and its width through width(). */
@Mixin(Font.class)
public abstract class FontMixin {
    @ModifyVariable(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;", at = @At("HEAD"), argsOnly = true)
    private String zenclient$hideNameString(String text) {
        return NameProtect.filter(text);
    }

    @ModifyVariable(
        method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;", at = @At("HEAD"), argsOnly = true
    )
    private FormattedCharSequence zenclient$hideNameSequence(FormattedCharSequence text) {
        return NameProtect.filter(text);
    }

    @ModifyVariable(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), argsOnly = true)
    private String zenclient$widthString(String text) {
        return NameProtect.filter(text);
    }

    @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", at = @At("HEAD"), argsOnly = true)
    private FormattedCharSequence zenclient$widthSequence(FormattedCharSequence text) {
        return NameProtect.filter(text);
    }
}
