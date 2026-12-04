package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.util.Lang;
import net.minecraft.world.phys.AABB;

/** Diamond and emerald generators through walls, with their tier and the seconds until the next drop. */
public class GeneratorEsp extends BwEsp {
    static final int DIAMOND = 0xFF4DE8FF;
    static final int EMERALD = 0xFF3DFF7A;
    private long ticks;

    public GeneratorEsp() {
        super("Generator ESP", "Diamond and emerald generators through walls, with tier and seconds until the next drop.");
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 10L != 0L) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        for (Bedwars.Generator gen : Bedwars.generators) {
            int c = gen.diamond() ? DIAMOND : EMERALD;
            AABB box = new AABB(gen.pos().x - 1.0, gen.pos().y - 1.0, gen.pos().z - 1.0, gen.pos().x + 1.0, gen.pos().y + 0.2, gen.pos().z + 1.0);
            this.targets.add(new EspModule.Target(box, c, gen.pos(), null));
            String what = Lang.t(gen.diamond() ? "Diamond" : "Emerald") + (gen.tier().isEmpty() ? "" : " " + gen.tier());
            String when = gen.seconds() >= 0 ? " · " + gen.seconds() + "s" : "";
            this.tag(gen.pos().add(0.0, 0.6, 0.0), what + when + " · " + meters(gen.pos()), c);
        }
        this.setCount(this.targets.size());
    }
}
