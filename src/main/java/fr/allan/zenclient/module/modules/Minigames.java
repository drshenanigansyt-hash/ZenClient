package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.SnakeScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.util.Lang;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/** A Snake button in the top-left corner of the pause menu (see gui/SnakeScreen). */
public class Minigames extends Module {
    public Minigames() {
        super("Minigames", "Adds Snake and 2048 to the pause menu. On a server the game keeps running while you play, so play somewhere safe.", Category.UTILITY);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (this.isActive() && screen instanceof PauseScreen) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("🐍 " + Lang.t("Snake")), b -> client.setScreen(new SnakeScreen(screen))).bounds(6, 6, 64, 20).build());
                Screens.getButtons(screen).add(Button.builder(Component.literal("2048"), b -> client.setScreen(new fr.allan.zenclient.gui.Game2048Screen(screen))).bounds(74, 6, 44, 20).build());
            }
        });
    }
}
