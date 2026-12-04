package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.Interface;
import fr.allan.zenclient.util.JoinWatch;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public final class ScreenExtras {
    private static final int MAX_AUTO_RECONNECTS = 5;
    private static long sessionStart;
    private static ServerData target;
    private static long connectingSince;
    private static long disconnectedAt;
    private static int autoReconnects;
    private static Vec3 lastDeath;
    private static Screen lastScreen;
    private static long transitionAt;
    private static boolean ingameTransition;
    private static final long TRANSITION_MS = 380L;
    private static final long INGAME_MS = 260L;

    private ScreenExtras() {
    }

    public static void connecting(ServerData server) {
        target = server;
        connectingSince = System.currentTimeMillis();
    }

    public static ServerData target() {
        return target;
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sessionStart = System.currentTimeMillis());
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            Interface ui = Modules.interfaceModule;
            if (screen != lastScreen) {
                lastScreen = screen;
                if (client.level == null && ui.menuTransitions() && !LoadingArt.isLoadingScreen(screen)) {
                    transitionAt = System.currentTimeMillis();
                    ingameTransition = false;
                } else if (client.level != null && ui.animatedInventory() && (screen instanceof AbstractContainerScreen || screen instanceof PauseScreen)) {
                    transitionAt = System.currentTimeMillis();
                    ingameTransition = true;
                }
            }

            if (LoadingArt.isLoadingScreen(screen) || screen instanceof DisconnectedScreen) {
                String screenName = screen.getClass().getSimpleName();
                JoinWatch.screen("open", screenName);
                ScreenEvents.remove(screen).register(s -> JoinWatch.screen("closed", screenName));
            }

            ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> drawTransition(s, g));
            if (screen instanceof LevelLoadingScreen) {
                ScreenEvents.remove(screen).register(s -> LoadingArt.startExit());
            }

            if (screen instanceof PauseScreen && ui.pauseScreen()) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> drawPause(client, s, g));
            } else if (screen instanceof DeathScreen && ui.deathScreen()) {
                lastDeath = client.player == null ? null : client.player.position();
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> drawDeath(s, g));
            } else if (screen instanceof ConnectScreen && ui.connectingScreen()) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> drawConnecting(s, g));
            } else if (LoadingArt.isLoadingScreen(screen) && !(screen instanceof LevelLoadingScreen)) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> {
                    if (LoadingArt.enabled()) {
                        LoadingArt.drawRing(g, s.width / 2.0F, s.height / 2.0F + 62.0F, 16.0F, -1.0F, (String)null);
                        LoadingArt.drawHint(g, s.width, s.height, true);
                    }
                });
            } else if (screen instanceof DisconnectedScreen && ui.reconnectButton() && target != null) {
                disconnectedAt = System.currentTimeMillis();
                Button button = Button.builder(Component.literal(reconnectLabel()), b -> reconnect(client)).bounds(4, 4, 160, 20).build();
                Screens.getButtons(screen).add(button);
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> button.setMessage(Component.literal(reconnectLabel())));
            }
        });
    }

    private static boolean autoReconnecting() {
        return Modules.interfaceModule.autoReconnect() && autoReconnects < 5;
    }

    private static String reconnectLabel() {
        String name = target.name != null && !target.name.isBlank() ? target.name : target.ip;
        if (name.length() > 18) {
            name = name.substring(0, 17) + "...";
        }

        if (autoReconnecting()) {
            long left = (long)Math.ceil(Modules.interfaceModule.reconnectDelay() - (System.currentTimeMillis() - disconnectedAt) / 1000.0);
            return Lang.f("Rejoin %s (%d s)", name, Math.max(0L, left));
        } else {
            return Lang.f("Rejoin %s", name);
        }
    }

    private static void reconnect(Minecraft client) {
        if (target != null) {
            Screen parent = new JoinMultiplayerScreen(new TitleScreen());
            ConnectScreen.startConnecting(parent, client, ServerAddress.parseString(target.ip), target, false, (TransferState)null);
        }
    }

    public static void tick(Minecraft client) {
        if (client.player != null && sessionStart != 0L && System.currentTimeMillis() - sessionStart > 60000L) {
            autoReconnects = 0;
        }

        if (client.screen instanceof DisconnectedScreen
            && target != null
            && Modules.interfaceModule.reconnectButton()
            && autoReconnecting()
            && System.currentTimeMillis() - disconnectedAt >= Modules.interfaceModule.reconnectDelay() * 1000L) {
            autoReconnects++;
            reconnect(client);
        }
    }

    private static void drawIngameTransition(Screen s, GuiGraphics g, long age) {
        Theme t = ThemeManager.current();
        float p = (float)age / 260.0F;
        float eased = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
        int sweep = Math.round(s.height * eased);
        g.nextStratum();
        g.fill(0, sweep, s.width, s.height, Cyber.alpha(-16777216, 0.45F * (1.0F - p)));
        int accent = t.accent | 0xFF000000;
        Draw.gradientV(g, 0, Math.max(0, sweep - 28), s.width, sweep, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, 0.2F * (1.0F - p)));
        Cyber.glowLine(g, 0.0F, sweep, s.width, sweep, 1.5F, Cyber.alpha(accent, 1.0F - p * 0.6F));
    }

    private static void drawTransition(Screen s, GuiGraphics g) {
        long age = System.currentTimeMillis() - transitionAt;
        if (transitionAt != 0L && ingameTransition) {
            if (age <= 260L && Modules.interfaceModule.animatedInventory()) {
                drawIngameTransition(s, g, age);
            }
        } else {
            if (transitionAt != 0L && age <= 380L) {
                Theme t = ThemeManager.current();
                float p = (float)age / 380.0F;
                float eased = 1.0F - (1.0F - p) * (1.0F - p);
                int sweep = Math.round(s.height * eased);
                g.nextStratum();
                g.fill(0, sweep, s.width, s.height, -402324464);

                for (int y = sweep; y < s.height; y += 3) {
                    g.fill(0, y, s.width, y + 1, Cyber.alpha(t.accent | 0xFF000000, 0.06F));
                }

                Cyber.glowLine(g, 0.0F, sweep, s.width, sweep, 1.5F, Cyber.alpha(t.accent | 0xFF000000, 1.0F - p * 0.5F));
                if (p < 0.45F) {
                    int seed = (int)(transitionAt / 7L + age / 45L);

                    for (int i = 0; i < 5; i++) {
                        int y = Math.round(Cyber.random(seed * 5 + i) * s.height);
                        int bh = 1 + Math.round(Cyber.random(seed * 5 + i + 99) * 4.0F);
                        int x = Math.round((Cyber.random(seed * 5 + i + 7) - 0.3F) * s.width);
                        int color = i % 2 == 0 ? t.accent | 0xFF000000 : t.accent2 | 0xFF000000;
                        g.fill(x, y, x + s.width / 2, y + bh, Cyber.alpha(color, (1.0F - p / 0.45F) * 0.5F));
                    }
                }
            }
        }
    }

    private static void drawPause(Minecraft client, Screen s, GuiGraphics g) {
        long now = System.currentTimeMillis();
        Splash.drawLogo(g, s.width / 2, 10, 2, 1.0F, 1.0F, now);
        Theme t = ThemeManager.current();
        List<String> lines = new ArrayList<>();
        if (sessionStart != 0L) {
            long seconds = (now - sessionStart) / 1000L;
            lines.add(
                Lang.f(
                    "Session: %s",
                    seconds >= 3600L
                        ? String.format("%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L)
                        : String.format("%d:%02d", seconds / 60L, seconds % 60L)
                )
            );
        }

        ServerData server = client.getCurrentServer();
        lines.add(!client.isLocalServer() && server != null ? Lang.f("Server: %s", server.name) : Lang.t("Singleplayer"));
        if (client.player != null) {
            lines.add(String.format("XYZ: %d %d %d", client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ()));
            PlayerInfo info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(client.player.getUUID());
            if (info != null && !client.isLocalServer()) {
                lines.add(Lang.f("Ping: %d ms", info.getLatency()));
            }
        }

        lines.add(Lang.f("FPS: %d", client.getFps()));
        int w = 0;

        for (String line : lines) {
            w = Math.max(w, client.font.width(line));
        }

        int h = lines.size() * 11 + 6;
        int x = 6;
        int y = s.height - h - 6;
        Draw.bordered(g, x, y, x + w + 12, y + h, -1072689128, t.border | 0xFF000000);
        g.fill(x, y, x + 2, y + h, t.accent | 0xFF000000);

        for (int i = 0; i < lines.size(); i++) {
            g.drawString(client.font, lines.get(i), x + 7, y + 4 + i * 11, i == 0 ? t.accent | 0xFF000000 : t.text);
        }
    }

    private static void drawDeath(Screen s, GuiGraphics g) {
        if (lastDeath != null) {
            float pulse = 0.35F + 0.15F * (float)Math.sin(System.currentTimeMillis() / 300.0);
            int red = Draw.fade(-65536, pulse);
            int edge = Math.min(s.width, s.height) / 5;
            Draw.gradientV(g, 0, 0, s.width, edge, red, 16711680);
            Draw.gradientV(g, 0, s.height - edge, s.width, s.height, 16711680, red);
            String where = Lang.f("Died at %d %d %d", (int)Math.floor(lastDeath.x), (int)Math.floor(lastDeath.y), (int)Math.floor(lastDeath.z));
            int var10003 = s.width / 2;
            g.drawCenteredString(Minecraft.getInstance().font, where, var10003, 114, -11684);
        }
    }

    private static void drawConnecting(Screen s, GuiGraphics g) {
        long now = System.currentTimeMillis();
        Splash.drawLogo(g, s.width / 2, s.height / 2 - 95, 3, 1.0F, 1.0F, now);
        String caption = "";
        if (target != null) {
            caption = target.name != null && !target.name.isBlank() ? target.name : target.ip;
        }

        if (connectingSince != 0L) {
            caption = caption + String.format("  %.1f s", (now - connectingSince) / 1000.0);
        }

        LoadingArt.drawRing(g, s.width / 2.0F, s.height / 2.0F + 4.0F, 22.0F, -1.0F, caption.trim());
        if (LoadingArt.enabled()) {
            LoadingArt.drawHint(g, s.width, s.height, false);
        }
    }
}
