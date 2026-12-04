package fr.allan.zenclient.module;

import fr.allan.zenclient.setting.Setting;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public abstract class EspModule extends Module {
    public final Setting.Bool boxes = this.add(new Setting.Bool("Boxes", "Draw a box around each target", true));
    private int lastCount;

    protected EspModule(String name, String description) {
        super(name, description, Category.RENDER);
    }

    protected EspModule(String name, String description, Category category) {
        super(name, description, category);
    }

    public void setCount(int count) {
        this.lastCount = count;
    }

    @Override
    public String info() {
        return String.valueOf(this.lastCount);
    }

    public abstract void collect(Vec3 vec3, float f, List<EspModule.Target> list);

    public record Target(AABB box, int color, Object key, String label) {
        public Target(AABB box, int color) {
            this(box, color, null, (String)null);
        }
    }
}
