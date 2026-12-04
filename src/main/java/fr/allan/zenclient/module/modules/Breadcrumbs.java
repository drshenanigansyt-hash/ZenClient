package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayDeque;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** A line along the path you walked, fading out towards its oldest end; per world, cleared when you change dimension. */
public class Breadcrumbs extends Module implements WorldDrawable {
    private final Setting.Number length = this.add(new Setting.Number("Length", "How many points of the path it keeps (one every half block)", 1000.0, 50.0, 10000.0).curved(2.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", 0xFF4DE0FF));
    private final Setting.Action clear = this.add(new Setting.Action("Clear path", "Forget the path walked so far", this::reset));
    private final ArrayDeque<Vec3> points = new ArrayDeque<>();
    private ClientLevel level;

    public Breadcrumbs() {
        super("Breadcrumbs", "Draws the path you walked as a line, fading with age, so you can find your way back.", Category.RENDER);
    }

    private void reset() {
        this.points.clear();
    }

    @Override
    public void onDisable() {
        this.reset();
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            return;
        }
        if (MC.level != this.level) {
            this.level = MC.level;
            this.reset();
        }
        Vec3 now = MC.player.position().add(0.0, 0.1, 0.0);
        Vec3 last = this.points.peekLast();
        if (last == null || last.distanceToSqr(now) >= 0.25) {
            // a jump of over 32 blocks is a teleport: start a new path
            if (last != null && last.distanceToSqr(now) > 32.0 * 32.0) {
                this.reset();
            }
            this.points.addLast(now);
            while (this.points.size() > this.length.get().intValue()) {
                this.points.removeFirst();
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer d) {
        int n = this.points.size();
        if (n < 2) {
            return;
        }
        int base = this.color.get() & 0xFFFFFF;
        int i = 0;
        Vec3 prev = null;
        for (Vec3 p : this.points) {
            if (prev != null) {
                // older points fade out
                int alpha = 40 + (int)(215.0 * i / n);
                d.line(prev.x, prev.y, prev.z, p.x, p.y, p.z, alpha << 24 | base);
            }
            prev = p;
            i++;
        }
    }

    @Override
    public String info() {
        return String.valueOf(this.points.size());
    }
}
