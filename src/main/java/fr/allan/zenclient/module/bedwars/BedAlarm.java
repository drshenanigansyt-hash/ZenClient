package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Rings when an enemy comes near your bed, even when you are on the other side of the map (as long as they are loaded). */
public class BedAlarm extends BwModule {
    private final Setting.Number radius = this.add(new Setting.Number("Radius", "How close to your bed an enemy must be, in blocks", 16.0, 4.0, 40.0));
    private final Map<UUID, Long> told = new HashMap<>();
    private String alert = "";

    public BedAlarm() {
        super("Bed Alarm", "Rings and warns you when an enemy gets close to your bed.");
    }

    @Override
    public void onTick() {
        this.alert = "";
        Bedwars.Bed bed = Bedwars.myBed;
        if (MC.level == null || MC.player == null || bed == null || Bedwars.myBedGone) {
            return;
        }
        Vec3 c = bed.center();
        long now = System.currentTimeMillis();
        double best = Double.MAX_VALUE;
        for (Player p : MC.level.players()) {
            if (!Bedwars.enemy(p)) {
                continue;
            }
            double d = p.position().distanceTo(c);
            if (d > this.radius.get()) {
                continue;
            }
            if (d < best) {
                best = d;
                this.alert = Lang.f("%s IS AT YOUR BED · %dm", p.getName().getString(), Math.round(d));
            }
            Long last = this.told.get(p.getUUID());
            if (last == null || now - last > 15000L) {
                this.told.put(p.getUUID(), now);
                Bedwars.notify(Lang.t("Bed alarm"), Lang.f("%s is %dm from your bed", p.getName().getString(), Math.round(d)), 0xFFFF5A46);
                Bedwars.ping(0.5F);
                Bedwars.ping(0.6F);
            }
        }
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!this.alert.isEmpty() && MC.screen == null) {
            float pulse = 0.5F + 0.5F * (float)Math.sin(System.currentTimeMillis() / 150.0);
            int color = pulse > 0.5F ? 0xFFFF3B30 : 0xFFFFD0C8;
            Bedwars.banner(g, this.alert, color, 0.22F, 1.4F);
        }
    }
}
