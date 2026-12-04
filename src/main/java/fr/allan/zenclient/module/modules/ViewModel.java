package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;

public class ViewModel extends Module {
    private final Setting.Number x = this.add(new Setting.Number("Sideways", "Move the hands toward the edges (+) or the middle (-)", 0.0, -1.0, 1.0));
    private final Setting.Number y = this.add(new Setting.Number("Height", "Move the hands up (+) or down (-)", 0.0, -1.0, 1.0));
    private final Setting.Number z = this.add(new Setting.Number("Depth", "Move the hands closer (+) or further (-)", 0.0, -1.0, 1.0));
    private final Setting.Number size = this.add(new Setting.Number("Item size", "How big the items in your hands look", 1.0, 0.3, 2.0));

    private final Setting.Number rx = this.add(new Setting.Number("Rotate X", "Tilt the items up or down (degrees)", 0.0, -180.0, 180.0));
    private final Setting.Number ry = this.add(new Setting.Number("Rotate Y", "Turn the items left or right (degrees)", 0.0, -180.0, 180.0));
    private final Setting.Number rz = this.add(new Setting.Number("Rotate Z", "Roll the items (degrees)", 0.0, -180.0, 180.0));
    private final Setting.Bool mainOnly = this.add(new Setting.Bool("Main hand only", "Only change the main hand, leave the off hand alone", false));

    public float rotX() {
        return ((Double)this.rx.get()).floatValue();
    }

    public float rotY() {
        return ((Double)this.ry.get()).floatValue();
    }

    public float rotZ() {
        return ((Double)this.rz.get()).floatValue();
    }

    public boolean mainHandOnly() {
        return this.mainOnly.get();
    }

    public ViewModel() {
        super("View Model", "Move and resize the items in your hands.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    public float x() {
        return ((Double)this.x.get()).floatValue() * 0.5F;
    }

    public float y() {
        return ((Double)this.y.get()).floatValue() * 0.5F;
    }

    public float z() {
        return ((Double)this.z.get()).floatValue() * 0.5F;
    }

    public float size() {
        return ((Double)this.size.get()).floatValue();
    }
}
