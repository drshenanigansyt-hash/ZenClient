package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;

/** Every bed in its team colour, through walls, with a label; yours is marked. */
public class BedEsp extends BwEsp {
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Team and distance above each bed", true));
    private final Setting.Bool mine = this.add(new Setting.Bool("Show yours", "Also box your own bed", true));
    private long ticks;

    public BedEsp() {
        super("Bed ESP", "Every bed in its team colour through walls, with its distance. Yours is marked.");
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 10L != 0L) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        for (Bedwars.Bed b : Bedwars.beds) {
            boolean own = b.equals(Bedwars.myBed);
            if (own && !(Boolean)this.mine.get()) {
                continue;
            }
            this.targets.add(new EspModule.Target(b.box(), b.rgb(), b.head(), null));
            if ((Boolean)this.labels.get()) {
                String name = own ? Lang.t("YOUR BED") : Lang.f("%s bed", Lang.t(b.name()));
                this.tag(b.center().add(0.0, 0.7, 0.0), name + " · " + meters(b.center()), b.rgb());
            }
        }
        this.setCount(this.targets.size());
    }
}
