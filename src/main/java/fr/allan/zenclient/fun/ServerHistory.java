package fr.allan.zenclient.fun;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import fr.allan.zenclient.config.Config;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.multiplayer.ServerData;

public final class ServerHistory {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<ServerHistory.Entry> entries;
    private static ServerHistory.Entry current;
    private static long joinedAt;

    private ServerHistory() {
    }

    private static Path file() {
        return Config.directory().resolve("servers.json");
    }

    private static List<ServerHistory.Entry> entries() {
        if (entries == null) {
            entries = new ArrayList<>();
            if (Files.exists(file())) {
                try (Reader r = Files.newBufferedReader(file())) {
                    List<ServerHistory.Entry> read = (List<ServerHistory.Entry>)GSON.fromJson(r, (new TypeToken<List<ServerHistory.Entry>>() {}).getType());
                    if (read != null) {
                        entries.addAll(read);
                    }
                } catch (RuntimeException | IOException var5) {
                }
            }
        }

        return entries;
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());

            try (Writer w = Files.newBufferedWriter(file())) {
                GSON.toJson(entries(), w);
            }
        } catch (IOException var5) {
        }
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ServerData server = client.getCurrentServer();
            if (server != null && !client.isLocalServer()) {
                long now = System.currentTimeMillis();
                ServerHistory.Entry e = entries().stream().filter(x -> x.ip.equalsIgnoreCase(server.ip)).findFirst().orElse(null);
                if (e == null) {
                    e = new ServerHistory.Entry();
                    e.ip = server.ip;
                    e.firstSeen = now;
                    entries().add(e);
                }

                e.name = server.name;
                e.lastSeen = now;
                e.joins++;
                current = e;
                joinedAt = now;
                save();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (current != null) {
                long now = System.currentTimeMillis();
                ServerHistory.Entry var10000 = current;
                var10000.seconds = var10000.seconds + (now - joinedAt) / 1000L;
                current.lastSeen = now;
                current = null;
                save();
            }
        });
    }

    public static List<ServerHistory.Entry> all() {
        return entries().stream().sorted(Comparator.<ServerHistory.Entry>comparingLong(e -> e.lastSeen).reversed()).toList();
    }

    public static void remove(ServerHistory.Entry e) {
        entries().remove(e);
        save();
    }

    public static final class Entry {
        public String name = "";
        public String ip = "";
        public long firstSeen;
        public long lastSeen;
        public long seconds;
        public int joins;
    }
}
