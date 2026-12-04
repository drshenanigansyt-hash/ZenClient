package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;

/** The edges of the chunk you stand in (and its neighbours), with a ring every 16 blocks up and down. */
public class ChunkBorders extends Module implements WorldDrawable {
    private final Setting.Number neighbours = this.add(new Setting.Number("Neighbours", "Also outline this many chunks around yours", 1.0, 0.0, 3.0));
    private final Setting.Number height = this.add(new Setting.Number("Height", "Blocks above and below you to draw", 48.0, 8.0, 192.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "Your chunk", 0xFFFFD34D));
    private final Setting.Color other = this.add(new Setting.Color("Neighbour colour", "The chunks around it", 0x8059B4FF));

    public ChunkBorders() {
        super("Chunk Borders", "Shows the edges of chunks around you, with a ring every 16 blocks (sections), like F3+G but lighter.", Category.RENDER);
    }

    @Override
    public void draw(EspRenderer.Drawer d) {
        if (MC.player == null || MC.level == null) {
            return;
        }
        int cx = MC.player.chunkPosition().x;
        int cz = MC.player.chunkPosition().z;
        int n = this.neighbours.get().intValue();
        double h = this.height.get();
        double minY = Math.max(MC.level.getMinY(), Math.floor(d.cameraPos.y - h));
        double maxY = Math.min(MC.level.getMaxY() + 1, Math.ceil(d.cameraPos.y + h));
        for (int x = cx - n; x <= cx + n; x++) {
            for (int z = cz - n; z <= cz + n; z++) {
                boolean mine = x == cx && z == cz;
                int c = mine ? this.color.get() : this.other.get();
                double x1 = x * 16.0;
                double z1 = z * 16.0;
                double x2 = x1 + 16.0;
                double z2 = z1 + 16.0;
                // the four corner posts
                d.line(x1, minY, z1, x1, maxY, z1, c);
                d.line(x2, minY, z1, x2, maxY, z1, c);
                d.line(x2, minY, z2, x2, maxY, z2, c);
                d.line(x1, minY, z2, x1, maxY, z2, c);
                // a ring at every section boundary (multiple of 16)
                for (double y = Math.ceil(minY / 16.0) * 16.0; y <= maxY; y += 16.0) {
                    d.line(x1, y, z1, x2, y, z1, c);
                    d.line(x2, y, z1, x2, y, z2, c);
                    d.line(x2, y, z2, x1, y, z2, c);
                    d.line(x1, y, z2, x1, y, z1, c);
                }
                // your own chunk also gets a ring at your feet, so you see the edge on the ground
                if (mine) {
                    double y = Math.floor(MC.player.getY()) + 0.02;
                    d.line(x1, y, z1, x2, y, z1, c);
                    d.line(x2, y, z1, x2, y, z2, c);
                    d.line(x2, y, z2, x1, y, z2, c);
                    d.line(x1, y, z2, x1, y, z1, c);
                }
            }
        }
    }
}
