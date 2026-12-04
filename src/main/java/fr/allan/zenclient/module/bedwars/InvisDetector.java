package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.player.Player;

/**
 * Enemies who drank invisibility: the server still sends where they are, so this boxes them and tells you once when one
 * shows up near you.
 */
public class InvisDetector extends BwEsp {
    private static final int COLOR = 0xFFC08BFF;
    private final Map<UUID, Long> told = new HashMap<>();

    public InvisDetector() {
        super("Invis Detector", "Boxes enemies who drank invisibility and tells you when one is near.");
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        long now = System.currentTimeMillis();
        for (Player p : MC.level.players()) {
            if (!p.isInvisible() || !Bedwars.enemy(p) || p.distanceTo(MC.player) > 96.0F) {
                continue;
            }
            this.targets.add(new EspModule.Target(p.getBoundingBox(), COLOR, p.getUUID(), null));
            this.tag(p.position().add(0.0, p.getBbHeight() + 0.5, 0.0), Lang.f("INVISIBLE %s", p.getName().getString()) + " · " + meters(p.position()), COLOR);
            Long last = this.told.get(p.getUUID());
            if (last == null || now - last > 30000L) {
                this.told.put(p.getUUID(), now);
                Bedwars.notify(Lang.t("Invisible enemy"), Lang.f("%s is invisible, %dm away", p.getName().getString(), Math.round(p.distanceTo(MC.player))), COLOR);
                Bedwars.ping(1.2F);
            }
        }
        this.setCount(this.targets.size());
    }
}
