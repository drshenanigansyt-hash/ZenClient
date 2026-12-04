package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Safe;
import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

/**
 * GG Anywhere: says gg once when a server's system/game message says the game ended, on any server. Player chat is
 * ignored (only GAME messages count). The Bed Wars module has its own "Auto GG".
 */
public class AutoGgAnywhere extends Module {
    private static boolean hooked;
    private static AutoGgAnywhere instance;

    private final Setting.Text message = this.add(new Setting.Text("Message", "What to say when the game ends", "gg"));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds after the end before sending it", 1.5, 0.0, 10.0));
    private final Setting.Text triggers = this.add(new Setting.Text("Triggers", "Words in a server message that mean the game ended, separated by commas", "won the game, you won, victory!, game over"));
    private long sendAt;
    private long lastSent;
    private String[] parsed = new String[0];
    private String parsedFrom = "";

    public AutoGgAnywhere() {
        super("GG Anywhere", "Says gg in chat once when a server message says the game is over, on any server.", Category.UTILITY);
        instance = this;
        if (!hooked) {
            hooked = true;
            ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
                AutoGgAnywhere m = instance;
                if (!overlay && m != null && m.isActive()) {
                    String text = msg.getString();
                    Safe.run(m, "chat", () -> m.onGameMessage(text));
                }
            });
        }
    }

    private void onGameMessage(String text) {
        long now = System.currentTimeMillis();
        if (this.sendAt > 0L || now - this.lastSent < 30000L) {
            return;
        }
        String t = this.triggers.get();
        if (!t.equals(this.parsedFrom)) {
            this.parsedFrom = t;
            java.util.List<String> out = new java.util.ArrayList<>();
            for (String part : t.split(",")) {
                String q = part.trim().toLowerCase(Locale.ROOT);
                if (!q.isEmpty()) {
                    out.add(q);
                }
            }
            this.parsed = out.toArray(new String[0]);
        }
        String low = text.toLowerCase(Locale.ROOT);
        for (String q : this.parsed) {
            if (low.contains(q)) {
                this.sendAt = now + (long)(this.delay.get() * 1000.0);
                return;
            }
        }
    }

    @Override
    public void onDisable() {
        this.sendAt = 0L;
    }

    @Override
    public void onTick() {
        if (this.sendAt > 0L && System.currentTimeMillis() >= this.sendAt) {
            this.sendAt = 0L;
            String text = this.message.get().trim();
            if (MC.player != null && !text.isEmpty()) {
                this.lastSent = System.currentTimeMillis();
                MC.player.connection.sendChat(text);
            }
        }
    }
}