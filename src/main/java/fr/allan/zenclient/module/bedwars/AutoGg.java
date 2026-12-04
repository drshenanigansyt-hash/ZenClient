package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;

/** Says gg (or your own message) in chat once when a game ends. */
public class AutoGg extends BwModule {
    private final Setting.Text message = this.add(new Setting.Text("Message", "What to say when the game ends", "gg"));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds after the end before sending it", 1.5, 0.0, 10.0));
    private long sendAt;

    public AutoGg() {
        super("Auto GG", "Says gg in chat once when the game ends.");
    }

    @Override
    public void onGameEnd() {
        this.sendAt = System.currentTimeMillis() + (long)(this.delay.get() * 1000.0);
    }

    @Override
    public void onTick() {
        if (this.sendAt > 0L && System.currentTimeMillis() >= this.sendAt) {
            this.sendAt = 0L;
            String text = ((String)this.message.get()).trim();
            if (MC.player != null && !text.isEmpty()) {
                MC.player.connection.sendChat(text);
            }
        }
    }
}
