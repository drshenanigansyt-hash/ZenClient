package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;

public final class HudText {
    private static final FontDescription FONT = new Resource(Identifier.fromNamespaceAndPath("zenclient", "hud"));

    private HudText() {
    }

    public static Component of(String text) {
        Component c = Component.literal(text);
        return Modules.interfaceModule != null && Modules.interfaceModule.hudFont() ? c.copy().withStyle(s -> s.withFont(FONT)) : c;
    }
}
