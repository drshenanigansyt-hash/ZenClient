package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.fun.ServerHistory;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.Updater;
import fr.allan.zenclient.util.ZenSounds;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public final class TitleExtras {
    private static boolean chimed;

    private TitleExtras() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT
            .register(
                (client, screen, width, height) -> {
                    if (screen instanceof TitleScreen) {
                        ScreenEvents.afterRender(screen)
                            .register(
                                (s, g, mx, my, delta) -> {
                                    int ready = Updater.readyRelease();
                                    if (ready > 0) {
                                        ZenUi.updateNotice(
                                            g,
                                            client.font,
                                            Lang.f("ZenClient V%d is ready: it installs when you close the game", ready),
                                            s.width - 4,
                                            s.height - 14,
                                            System.currentTimeMillis()
                                        );
                                    }
                                }
                            );
                    }

                    if (screen instanceof TitleScreen title && Modules.interfaceModule.lastServer() && !Config.lastServerIp.isEmpty()) {
                        Screens.getButtons(title).add(lastServerButton(client, title));
                    }

                    if (screen instanceof TitleScreen title && Modules.interfaceModule.lastServer() && !ServerHistory.all().isEmpty()) {
                        Screens.getButtons(title)
                            .add(
                                Button.builder(Component.literal(Lang.t("Server history")), b -> client.setScreen(new ServerHistoryScreen(title)))
                                    .bounds(4, Config.lastServerIp.isEmpty() ? 4 : 28, 150, 20)
                                    .build()
                            );
                    }
                }
            );
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ServerData server = client.getCurrentServer();
            if (server != null && !client.isLocalServer()) {
                Config.lastServerName = server.name;
                Config.lastServerIp = server.ip;
                Config.save();
            }
        });
    }

    private static Button lastServerButton(Minecraft client, TitleScreen title) {
        String name = Config.lastServerName.isEmpty() ? Config.lastServerIp : Config.lastServerName;
        String label = Lang.f("Join %s", name.length() > 22 ? name.substring(0, 21) + "..." : name);
        return Button.builder(
                Component.literal(label),
                b -> ConnectScreen.startConnecting(
                    title,
                    client,
                    ServerAddress.parseString(Config.lastServerIp),
                    new ServerData(Config.lastServerName, Config.lastServerIp, Type.OTHER),
                    false,
                    (TransferState)null
                )
            )
            .bounds(4, 4, 150, 20)
            .build();
    }

    public static void tick(Minecraft mc) {
        if (mc.screen instanceof TitleScreen title && mc.getOverlay() == null) {
            if (!chimed) {
                chimed = true;
                if (Modules.interfaceModule.startupIntro()) {
                    // the intro plays the chime itself, and What's new waits until the title screen is back
                    mc.setScreen(new IntroScreen(title));
                    return;
                }
                if (Modules.interfaceModule.startupSound()) {
                    ZenSounds.play(ZenSounds.STARTUP, 0.8F);
                }
            }

            String newest = WhatsNewScreen.newest();
            if (!newest.isEmpty() && !newest.equals(Config.seenChangelog)) {
                Config.seenChangelog = newest;
                Config.save();
                if (Modules.interfaceModule.whatsNew()) {
                    mc.setScreen(new WhatsNewScreen(title));
                }
            }
        }
    }
}
