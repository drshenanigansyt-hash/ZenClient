package fr.allan.zenclient.module.modules;

import com.google.gson.JsonObject;
import fr.allan.zenclient.fun.SessionStats;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.DiscordIpc;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.multiplayer.ServerData;

public class DiscordPresence extends Module {
    private final Setting.Text applicationId = this.add(
        new Setting.Text("Application ID", "Create an application on discord.com/developers and paste its ID here", "")
    );
    private final Setting.Bool showServer = this.add(new Setting.Bool("Show server", "Show the name of the server you play on", false));
    private final Setting.Bool showDimension = this.add(
        new Setting.Bool("Show dimension", "Show whether you are in the Overworld, the Nether or the End", true)
    );
    private final Setting.Text imageKey = this.add(
        new Setting.Text("Image key", "The name of an image uploaded in your application (Rich Presence > Art Assets)", "")
    );
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ZenClient Discord");
        t.setDaemon(true);
        return t;
    });
    private volatile DiscordIpc ipc;
    private volatile String connectedId = "";
    private volatile String lastSent = "";
    private volatile long nextTry;
    private volatile String status = "";
    private long started;
    private int ticks;

    public DiscordPresence() {
        super("Discord Presence", "Show on your Discord profile that you are playing ZenClient.", Category.STYLE);
    }

    @Override
    public String info() {
        return this.status;
    }

    @Override
    public void onEnable() {
        if (Ghost.isGhost() && Modules.ghost.killDiscord.get()) { this.setActive(false); return; }
        this.started = System.currentTimeMillis();
        this.lastSent = "";
        this.nextTry = 0L;
        this.ticks = 0;
    }

    @Override
    public void onDisable() {
        this.worker.execute(this::disconnect);
    }

    private void disconnect() {
        if (this.ipc != null) {
            this.ipc.close();
            this.ipc = null;
        }

        this.connectedId = "";
        this.status = "";
    }

    private JsonObject activity() {
        JsonObject a = new JsonObject();
        String details;
        if (MC.level == null) {
            details = Lang.t("In the menus");
        } else if (MC.getSingleplayerServer() != null) {
            details = Lang.t("Playing singleplayer");
        } else {
            ServerData server = MC.getCurrentServer();
            details = this.showServer.get() && server != null ? Lang.f("Playing on %s", server.name) : Lang.t("Playing multiplayer");
        }

        a.addProperty("details", details);
        if (MC.level != null && (Boolean)this.showDimension.get()) {
            a.addProperty("state", switch (MC.level.dimension().identifier().getPath()) {
                case "overworld" -> Lang.t("In the Overworld");
                case "the_nether" -> Lang.t("In the Nether");
                case "the_end" -> Lang.t("In the End");
                default -> MC.level.dimension().identifier().getPath().replace('_', ' ');
            });
        }

        JsonObject timestamps = new JsonObject();
        long session = SessionStats.seconds();
        timestamps.addProperty("start", MC.level != null && session > 0L ? System.currentTimeMillis() - session * 1000L : this.started);
        a.add("timestamps", timestamps);
        if (!((String)this.imageKey.get()).isBlank()) {
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", ((String)this.imageKey.get()).trim());
            assets.addProperty("large_text", "ZenClient");
            a.add("assets", assets);
        }

        return a;
    }

    @Override
    public void onTick() {
        if (this.ticks++ % 100 == 0) {
            String id = ((String)this.applicationId.get()).trim();
            if (id.isEmpty()) {
                this.status = Lang.t("no ID");
            } else {
                JsonObject activity = this.activity();
                String json = activity.toString();
                if (!json.equals(this.lastSent) || !id.equals(this.connectedId)) {
                    long now = System.currentTimeMillis();
                    if (this.ipc != null || now >= this.nextTry) {
                        this.lastSent = json;
                        this.worker.execute(() -> this.send(id, activity));
                    }
                }
            }
        }
    }

    private void send(String id, JsonObject activity) {
        try {
            if (this.ipc == null || !id.equals(this.connectedId)) {
                this.disconnect();
                this.ipc = DiscordIpc.connect(id);
                this.connectedId = id;
            }

            this.ipc.setActivity(activity);
            this.status = Lang.t("connected");
        } catch (RuntimeException | IOException var4) {
            this.disconnect();
            this.status = Lang.t("Discord not found");
            this.lastSent = "";
            this.nextTry = System.currentTimeMillis() + 30000L;
        }
    }
}
