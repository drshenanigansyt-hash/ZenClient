package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** What protects your bed: the blocks around it by material, and how many of its sides are open to the air. */
public class BedDefense extends BwModule {
    private List<String[]> rows = List.of();
    private long ticks;

    public BedDefense() {
        super("Bed Defense", "Shows what your bed is covered with (wool, wood, end stone, obsidian...) and how many sides are still open.");
    }

    static String material(BlockState s) {
        if (s.isAir()) {
            return "";
        }
        String p = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (p.contains("bed")) {
            return "";
        }
        if (p.contains("wool")) {
            return "Wool";
        }
        if (p.contains("terracotta")) {
            return "Clay";
        }
        if (p.contains("planks") || p.contains("log") || p.contains("wood")) {
            return "Wood";
        }
        if (p.contains("end_stone")) {
            return "End stone";
        }
        if (p.contains("glass")) {
            return "Glass";
        }
        if (p.contains("obsidian")) {
            return "Obsidian";
        }
        return "Other";
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || ++this.ticks % 20L != 0L) {
            return;
        }
        Bedwars.Bed bed = Bedwars.myBed;
        List<String[]> out = new ArrayList<>();
        if (Bedwars.myBedGone) {
            out.add(new String[]{Lang.t("Your bed"), Lang.t("GONE")});
        } else if (bed == null) {
            out.add(new String[]{Lang.t("Your bed"), Lang.t("not found yet")});
        } else {
            Map<String, Integer> counts = new LinkedHashMap<>();
            BlockPos a = bed.head();
            BlockPos b = bed.foot();
            int minX = Math.min(a.getX(), b.getX()) - 3;
            int maxX = Math.max(a.getX(), b.getX()) + 3;
            int minZ = Math.min(a.getZ(), b.getZ()) - 3;
            int maxZ = Math.max(a.getZ(), b.getZ()) + 3;
            for (int x = minX; x <= maxX; x++) {
                for (int y = a.getY(); y <= a.getY() + 3; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        String m = material(MC.level.getBlockState(new BlockPos(x, y, z)));
                        if (!m.isEmpty()) {
                            counts.merge(m, 1, Integer::sum);
                        }
                    }
                }
            }
            int open = 0;
            for (BlockPos half : new BlockPos[]{a, b}) {
                for (Direction d : Direction.values()) {
                    if (d == Direction.DOWN) {
                        continue;
                    }
                    BlockPos n = half.relative(d);
                    if (!n.equals(a) && !n.equals(b) && MC.level.getBlockState(n).isAir()) {
                        open++;
                    }
                }
            }
            out.add(new String[]{Lang.t("Open sides"), open == 0 ? Lang.t("none") : String.valueOf(open)});
            counts.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6)
                .forEach(e -> out.add(new String[]{Lang.t(e.getKey()), String.valueOf(e.getValue())}));
        }
        this.rows = out;
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (Bedwars.showPanels()) {
            HudPanel.draw(g, "Bed Defense", 6, 120, Lang.t("Bed defense"), this.rows, Bedwars.myBedGone ? 0xFFFF5A46 : 0xFF5CE07A);
        }
    }
}
