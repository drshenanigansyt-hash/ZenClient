package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.PhotoModeScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.gui.screens.Screen;

public class PhotoMode extends Module {
    public final Setting.Choice<PhotoMode.Filter> filter = this.add(new Setting.Choice<>("Filter", "The colour laid over the picture", PhotoMode.Filter.NONE));
    public final Setting.Bool vignette = this.add(new Setting.Bool("Vignette", "Darker corners", true));
    public final Setting.Bool letterbox = this.add(new Setting.Bool("Cinema bars", "Black bars at the top and the bottom", false));
    public final Setting.Bool grid = this.add(new Setting.Bool("Grid", "Lines on the thirds, to place what you shoot (not in the photo)", false));
    private float zoom = 1.0F;

    public PhotoMode() {
        super("Photo Mode", "Hide the HUD, add a filter, zoom with the wheel and take a photo with Space.", Category.CAMERA);
        this.defaultKey(295);
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        if (MC.player == null) {
            this.setActive(false);
        } else {
            this.zoom = 1.0F;
            MC.setScreen(new PhotoModeScreen(this));
        }
    }

    @Override
    public void onDisable() {
        if (MC.screen instanceof PhotoModeScreen screen && !screen.closing()) {
            MC.setScreen((Screen)null);
        }
    }

    public void zoom(double wheel) {
        this.zoom = (float)Math.max(0.5, Math.min(8.0, this.zoom * (wheel > 0.0 ? 1.12 : 0.8928571428571428)));
    }

    public float apply(float fov) {
        return this.isActive() ? fov / this.zoom : fov;
    }

    public enum Filter {
        NONE("None"),
        WARM("Warm"),
        COLD("Cold"),
        NOIR("Noir"),
        VINTAGE("Vintage"),
        DREAM("Dream"),
        NEON("Neon");

        private final String label;

        Filter(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
