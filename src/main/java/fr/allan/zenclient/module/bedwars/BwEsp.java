package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.modules.LeakFinder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

/** A Bed Wars ESP: boxes through walls (drawn by EspRenderer) plus optional labels, rebuilt in onTick (not per frame). */
public abstract class BwEsp extends EspModule implements Bedwars.Hooks {
    protected final List<EspModule.Target> targets = new ArrayList<>();
    protected final List<Object[]> tags = new ArrayList<>();

    protected BwEsp(String name, String description) {
        super(name, description, Category.BEDWARS);
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    @Override
    public void onDisable() {
        this.targets.clear();
        this.tags.clear();
    }

    protected void tag(Vec3 at, String text, int color) {
        this.tags.add(new Object[]{at, text, color});
    }

    /** Labels above the targets; subclasses that also draw a warning call super.renderHud first. */
    @Override
    public void renderHud(GuiGraphics g) {
        if (MC.screen != null || MC.player == null) {
            return;
        }
        int n = 0;
        for (Object[] t : this.tags) {
            if (n++ >= 24) {
                break;
            }
            LeakFinder.drawTag(g, (Vec3)t[0], (String)t[1], (Integer)t[2]);
        }
    }

    protected static String meters(Vec3 a) {
        return Math.round(Math.sqrt(a.distanceToSqr(MC.player.position()))) + "m";
    }
}
