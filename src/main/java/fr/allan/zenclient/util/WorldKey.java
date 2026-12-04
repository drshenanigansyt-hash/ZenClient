package fr.allan.zenclient.util;

import net.minecraft.client.Minecraft;

public final class WorldKey {
    private static Object lastLevel;
    private static Object lastServer;
    private static String cached = "unknown";

    private WorldKey() {
    }

    public static String current() {
        Minecraft mc = Minecraft.getInstance();
        Object level = mc.level;
        Object server = mc.getCurrentServer();
        if (level == lastLevel && server == lastServer && level != null) {
            return cached;
        }

        String raw;
        if (mc.getCurrentServer() != null) {
            raw = mc.getCurrentServer().ip;
        } else if (mc.getSingleplayerServer() != null) {
            raw = "solo_" + mc.getSingleplayerServer().getWorldData().getLevelName();
        } else {
            raw = "unknown";
        }

        cached = raw.replaceAll("[^A-Za-z0-9._-]", "_");
        lastLevel = level;
        lastServer = server;
        return cached;
    }
}
