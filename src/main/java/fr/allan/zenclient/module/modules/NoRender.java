package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;

public class NoRender extends Module {
    private final Setting.Bool fog = this.add(new Setting.Bool("Fog", "No fog: not in water, lava or snow, not at the edge of the view distance", true));
    private final Setting.Bool weather = this.add(new Setting.Bool("Weather", "No rain and no snow falling", true));
    private final Setting.Bool hurtCamera = this.add(new Setting.Bool("Hurt shake", "The view does not shake when you are hit", true));
    private final Setting.Bool overlays = this.add(new Setting.Bool("Pumpkin and frost", "No carved pumpkin view, no powder snow frost on the screen", true));
    private final Setting.Bool fire = this.add(new Setting.Bool("Fire overlay", "No flames in front of your eyes when you burn", true));
    private final Setting.Bool water = this.add(new Setting.Bool("Underwater overlay", "No blue tint over the screen under water", false));

    public NoRender() {
        super("No Render", "Removes fog, rain, the hurt shake and the overlays that hide the view.", Category.RENDER);
    }

    public boolean fog() {
        return this.isActive() && (Boolean)this.fog.get();
    }

    public boolean weather() {
        return this.isActive() && (Boolean)this.weather.get();
    }

    public boolean hurtCamera() {
        return this.isActive() && (Boolean)this.hurtCamera.get();
    }

    public boolean overlays() {
        return this.isActive() && (Boolean)this.overlays.get();
    }

    public boolean fire() {
        return this.isActive() && (Boolean)this.fire.get();
    }

    public boolean water() {
        return this.isActive() && (Boolean)this.water.get();
    }
}
