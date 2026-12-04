package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;

/** A grid of block edges on the level you stand on, with a brighter line every few blocks, for laying out builds. */
public class BuildGrid extends Module implements WorldDrawable {
    private final Setting.Number size = this.add(new Setting.Number("Size", "Blocks of grid around you", 12.0, 4.0, 32.0));
    private final Setting.Number major = this.add(new Setting.Number("Major lines", "A brighter line every this many blocks (0 = none)", 5.0, 0.0, 16.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", 0x50FFFFFF));
    private final Setting.Color majorColor = this.add(new Setting.Color("Major colour", "", 0xC04DE0FF));

    public BuildGrid() {
        super("Build Grid", "A grid of block lines on the ground around you, with a brighter line every few blocks, to plan builds.", Category.BUILD);
    }

    @Override
    public void draw(EspRenderer.Drawer d) {
        if (MC.player == null) {
            return;
        }
        int n = this.size.get().intValue();
        int every = this.major.get().intValue();
        int px = MC.player.getBlockX();
        int pz = MC.player.getBlockZ();
        double y = Math.floor(MC.player.getY()) + 0.01;
        for (int i = -n; i <= n + 1; i++) {
            int x = px + i;
            int z = pz + i;
            int cx = every > 0 && Math.floorMod(x, every) == 0 ? this.majorColor.get() : this.color.get();
            int cz = every > 0 && Math.floorMod(z, every) == 0 ? this.majorColor.get() : this.color.get();
            d.line(x, y, pz - n, x, y, pz + n + 1, cx);
            d.line(px - n, y, z, px + n + 1, y, z, cz);
        }
    }
}
