package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;

/**
 * Per-server module setups: Save for this server stores every module and setting as the profile "Server <address>";
 * joining that server again switches to it, and leaving puts back what was on before. Uses the ordinary profiles (they
 * show in the profile list too).
 */
public class ServerProfiles extends Module {
    private static final String BEFORE = "_before server";
    private final Setting.Action save = this.add(
        new Setting.Action("Save for this server", "Remember every module and setting as they are now for the server you are on", this::saveHere)
    );
    private final Setting.Action forget = this.add(new Setting.Action("Forget this server", "Stop switching setups on the server you are on", this::forget));
    private String switchedTo;

    public ServerProfiles() {
        super(
            "Server Profiles",
            "Each server gets its own modules and settings: save them once on a server and they switch in when you join it, and back when you leave.",
            Category.UTILITY
        );
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(this::onJoin));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(this::onLeave));
    }

    /** The server's address as a file-safe name, null in singleplayer. */
    public static String serverKey() {
        ServerData data = MC.getCurrentServer();
        return data == null ? null : data.ip.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.\\-_]", "_");
    }

    private static String profileName(String key) {
        return "Server " + key;
    }

    /** The server profile in use now, or null. */
    public String activeProfile() {
        return this.switchedTo;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Server Profiles] " + text), false);
        }
    }

    private void onJoin() {
        String key = serverKey();
        if (!this.isActive() || key == null || this.switchedTo != null || !Profiles.names().contains(profileName(key))) {
            return;
        }
        Profiles.saveCurrent(BEFORE);
        if (Profiles.load(profileName(key))) {
            this.switchedTo = profileName(key);
            this.say(Lang.f("Switched to the setup saved for %s", key));
        }
    }

    private void onLeave() {
        if (this.switchedTo != null) {
            this.switchedTo = null;
            if (Profiles.load(BEFORE)) {
                Profiles.delete(BEFORE);
            }
        }
    }

    private void saveHere() {
        String key = serverKey();
        if (key == null) {
            this.say(Lang.t("Join a server first"));
            return;
        }
        Profiles.saveCurrent(profileName(key));
        // what was on before joining stays the setup to go back to
        if (this.switchedTo == null) {
            this.switchedTo = profileName(key);
            Profiles.saveCurrent(BEFORE);
        }
        this.say(Lang.f("Saved: this setup now switches in whenever you join %s", key));
    }

    private void forget() {
        String key = serverKey();
        if (key == null) {
            this.say(Lang.t("Join a server first"));
            return;
        }
        Profiles.delete(profileName(key));
        this.say(Lang.f("Forgot the setup for %s", key));
    }

    @Override
    public String info() {
        return this.switchedTo == null ? "" : this.switchedTo.substring(7);
    }
}
