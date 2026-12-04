package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.HashMap;
import java.util.Map;

public class Tracers extends Module {
    private final Map<EspModule, Setting.Bool> sources = new HashMap<>();

    public Tracers(EspModule... esps) {
        super("Tracers", "Draws lines from the centre of the screen to ESP targets.", Category.RENDER);
        this.defaultKey(89);

        for (EspModule esp : esps) {
            this.sources.put(esp, this.add(new Setting.Bool(esp.name, "Draw tracers to " + esp.name + " targets", true)));
        }
    }

    public boolean appliesTo(EspModule esp) {
        Setting.Bool s = this.sources.get(esp);
        return this.isActive() && s != null && (Boolean)s.get();
    }
}
