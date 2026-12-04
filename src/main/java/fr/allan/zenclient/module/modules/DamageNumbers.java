package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Floating numbers where creatures and players lose (red) or gain (green) health, rising and fading over a second. */
public class DamageNumbers extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Show numbers for entities up to this far (blocks)", 24.0, 4.0, 64.0));
    private final Setting.Bool healing = this.add(new Setting.Bool("Healing", "Also show health gained, in green", false));
    private final Setting.Bool self = this.add(new Setting.Bool("Your own", "Also show numbers on yourself", false));
    private final Map<Integer, Float> last = new HashMap<>();
    private final List<Pop> pops = new ArrayList<>();

    private record Pop(Vec3 at, String text, int color, long time) {
    }

    public DamageNumbers() {
        super("Damage Numbers", "Numbers float up from entities when they take damage (and heal, if you want), so you see each hit.", Category.RENDER);
    }

    @Override
    public void onDisable() {
        this.last.clear();
        this.pops.clear();
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            this.last.clear();
            return;
        }
        double r = this.range.get();
        Map<Integer, Float> seen = new HashMap<>();
        long now = System.currentTimeMillis();
        for (Entity e : MC.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e.distanceTo(MC.player) > r || e == MC.player && !this.self.get()) {
                continue;
            }
            float hp = living.getHealth() + living.getAbsorptionAmount();
            Float before = this.last.get(e.getId());
            seen.put(e.getId(), hp);
            if (before == null) {
                continue;
            }
            float diff = hp - before;
            if (diff <= -0.05F || diff >= 0.05F && this.healing.get()) {
                Vec3 at = e.position().add((MC.level.random.nextDouble() - 0.5) * 0.6, e.getBbHeight() * 0.8, (MC.level.random.nextDouble() - 0.5) * 0.6);
                String text = (diff > 0 ? "+" : "") + String.format("%.1f", diff).replace("-", "");
                this.pops.add(new Pop(at, diff < 0 ? "-" + text : text, diff < 0 ? 0xFFFF5050 : 0xFF5CE07A, now));
            }
        }
        this.last.clear();
        this.last.putAll(seen);
        this.pops.removeIf(p -> now - p.time > 1200L);
        while (this.pops.size() > 60) {
            this.pops.remove(0);
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || this.pops.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Pop> it = this.pops.iterator();
        while (it.hasNext()) {
            Pop p = it.next();
            float age = (now - p.time) / 1200.0F;
            int alpha = (int)(255 * Math.max(0.0F, 1.0F - age));
            if (alpha < 8) {
                continue;
            }
            LeakFinder.drawTag(g, p.at.add(0.0, age * 0.8, 0.0), p.text, alpha << 24 | p.color & 0xFFFFFF);
        }
    }
}
