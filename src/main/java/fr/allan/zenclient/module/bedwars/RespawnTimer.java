package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.util.Lang;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.GuiGraphics;

/** A big countdown while you wait to respawn, from the server's "You will respawn in 5 seconds" line. */
public class RespawnTimer extends BwModule {
    private static final Pattern RESPAWN = Pattern.compile("respawn(?:ing)? in (\\d+) sec", Pattern.CASE_INSENSITIVE);
    private long endAt;

    public RespawnTimer() {
        super("Respawn Timer", "A big countdown on screen while you wait to respawn.");
    }

    @Override
    public void onChat(String text) {
        Matcher m = RESPAWN.matcher(text);
        if (m.find()) {
            this.endAt = System.currentTimeMillis() + Integer.parseInt(m.group(1)) * 1000L;
        } else if (text.contains("You have respawned") || text.contains("You respawned")) {
            this.endAt = 0L;
        }
    }

    @Override
    public void renderHud(GuiGraphics g) {
        long left = this.endAt - System.currentTimeMillis();
        if (left > 0L && MC.screen == null) {
            Bedwars.banner(g, Lang.f("Respawning in %s", String.format("%.1f", left / 1000.0)), 0xFFFFFFFF, 0.45F, 2.2F);
        }
    }
}
