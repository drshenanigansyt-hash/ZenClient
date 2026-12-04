package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.item.PrimedTnt;

/** Lit TNT with the seconds left on its fuse, and a warning when one is close enough to hurt you. */
public class TntWarning extends BwEsp {
    private final Setting.Number danger = this.add(new Setting.Number("Danger range", "Warn when lit TNT is this close, in blocks", 6.0, 2.0, 16.0));
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "A ping when lit TNT lands near you", true));
    private final Set<UUID> warned = new HashSet<>();
    private String warning = "";

    public TntWarning() {
        super("TNT Warning", "Lit TNT with its fuse time, and a warning when one is close enough to blow you up.");
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        this.warning = "";
        double best = Double.MAX_VALUE;
        for (PrimedTnt t : MC.level.getEntitiesOfClass(PrimedTnt.class, MC.player.getBoundingBox().inflate(24.0))) {
            double dist = t.distanceTo(MC.player);
            float secs = t.getFuse() / 20.0F;
            boolean close = dist <= this.danger.get();
            int c = close ? 0xFFFF3B30 : 0xFFFFB03D;
            this.targets.add(new EspModule.Target(t.getBoundingBox(), c, t.getUUID(), null));
            this.tag(t.position().add(0.0, 1.4, 0.0), String.format("TNT %.1fs", secs), c);
            if (close && dist < best) {
                best = dist;
                this.warning = Lang.f("TNT %ss · %dm · MOVE", String.format("%.1f", secs), Math.round(dist));
                if (this.warned.add(t.getUUID()) && (Boolean)this.sound.get()) {
                    Bedwars.ping(0.7F);
                }
            }
        }
        if (this.warned.size() > 64) {
            this.warned.clear();
        }
        this.setCount(this.targets.size());
    }

    @Override
    public void renderHud(GuiGraphics g) {
        super.renderHud(g);
        if (!this.warning.isEmpty() && MC.screen == null) {
            Bedwars.banner(g, this.warning, 0xFFFFB03D, 0.36F, 1.5F);
        }
    }
}
