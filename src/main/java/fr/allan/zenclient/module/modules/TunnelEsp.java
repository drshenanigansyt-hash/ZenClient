package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.PosScanner;
import fr.allan.zenclient.module.scan.BlockView;
import fr.allan.zenclient.module.scan.TunnelScan;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class TunnelEsp extends EspModule {
    private static final long BUDGET_NANOS = 1500000L;
    private static final int RESCAN_TICKS = 20;
    private static final int MAX_CELLS = 30000;
    private static final int MAX_RESULTS = 600;
    private final Setting.Number range = this.add(new Setting.Number("Range", "How far to look for tunnels (blocks)", 12.0, 4.0, 32.0));
    private final Setting.Number vertical = this.add(new Setting.Number("Vertical range", "How far up and down to look (blocks)", 4.0, 1.0, 12.0));
    private final Setting.Number height = this.add(new Setting.Number("Height", "Tunnel height in blocks (2 = the usual one-by-two tunnel)", 2.0, 1.0, 3.0));
    private final Setting.Number minLength = this.add(new Setting.Number("Min length", "Shortest straight run that counts as a tunnel", 3.0, 2.0, 20.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -10696449));
    private final Setting.Action report = this.add(
        new Setting.Action("Scan report", "Print in chat what the next scan saw (also done when you switch the module on)", () -> this.reportPending = true)
    );
    private List<EspModule.Target> found = new ArrayList<>();
    private TunnelEsp.Job job;
    private int timer = 20;
    private boolean reportPending;

    public TunnelEsp() {
        super("Tunnel ESP", "Highlights one-block-wide tunnels around you.");
    }

    @Override
    public void onEnable() {
        this.reportPending = true;
        this.timer = 20;
    }

    @Override
    public void onReload() {
        this.found = new ArrayList<>();
        this.job = null;
        this.timer = 20;
    }

    @Override
    public void onDisable() {
        this.found = new ArrayList<>();
        this.job = null;
    }

    @Override
    public String info() {
        return String.valueOf(this.found.size());
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            if (this.job == null) {
                if (++this.timer < 20) {
                    return;
                }

                this.timer = 0;
                this.job = new TunnelEsp.Job();
            }

            if (this.job.scanner.step(System.nanoTime() + 1500000L, this.job::visit)) {
                this.job.finish();
                this.found = this.job.results;
                if (this.reportPending) {
                    this.reportPending = false;
                    this.say(this.job.summary());
                }

                this.job = null;
            }
        } else {
            this.job = null;
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Tunnel ESP] " + text), false);
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        double reach = (Double)this.range.get() + 8.0;
        double maxSq = reach * reach;

        for (EspModule.Target t : this.found) {
            if (t.box().distanceToSqr(cameraPos) <= maxSq) {
                out.add(t);
            }
        }
    }

    private final class Job {
        final PosScanner scanner;
        final List<EspModule.Target> results = new ArrayList<>();
        final TunnelScan.Stats stats = new TunnelScan.Stats();
        private final Map<Long, int[]> cells = new HashMap<>();
        private final BlockView view;
        private final int tall = (int)((Double)TunnelEsp.this.height.get()).doubleValue();
        private final int minRun = (int)((Double)TunnelEsp.this.minLength.get()).doubleValue();
        private final int colour = (Integer)TunnelEsp.this.color.get();
        private final int radius = (int)((Double)TunnelEsp.this.range.get()).doubleValue();
        private final int up = (int)((Double)TunnelEsp.this.vertical.get()).doubleValue();
        private int longest;

        Job() {
            ClientLevel level = TunnelEsp.MC.level;
            this.view = new BlockView(level);
            this.scanner = new PosScanner(TunnelEsp.MC.player.blockPosition(), this.radius, this.up, level.getMinY(), level.getMaxY());
        }

        void visit(MutableBlockPos p) {
            if (this.cells.size() < 30000) {
                int axis = TunnelScan.cell(this.view, p.getX(), p.getY(), p.getZ(), this.tall, this.stats);
                if (axis >= 0) {
                    this.cells.put(TunnelScan.pack(p.getX(), p.getY(), p.getZ()), new int[]{p.getX(), p.getY(), p.getZ(), axis});
                }
            }
        }

        void finish() {
            for (TunnelScan.Run run : TunnelScan.runs(this.cells, 1)) {
                this.longest = Math.max(this.longest, run.length());
                if (run.length() >= this.minRun && this.results.size() < 600) {
                    int endX = run.axis() == 0 ? run.x() + run.length() : run.x() + 1;
                    int endZ = run.axis() == 0 ? run.z() + 1 : run.z() + run.length();
                    AABB box = new AABB(run.x(), run.y(), run.z(), endX, run.y() + this.tall, endZ).deflate(0.05);
                    this.results.add(new EspModule.Target(box, this.colour, new BlockPos(run.x(), run.y(), run.z()), Lang.f("Tunnel (%d)", run.length())));
                }
            }
        }

        String summary() {
            String text = Lang.f(
                "scanned %d positions (%d blocks around you, %d up/down): %d with a solid floor, %d with %d free blocks above, %d also with a solid ceiling, %d with walls on both sides (tunnel cells). Showing %d tunnels of at least %d blocks; the longest straight run is %d.",
                this.stats.positions,
                this.radius,
                this.up,
                this.stats.floors,
                this.stats.columns,
                this.tall,
                this.stats.capped,
                this.stats.cells,
                this.results.size(),
                this.minRun,
                this.longest
            );
            if (this.results.isEmpty()) {
                text = text
                    + Lang.f(
                        " A tunnel is %d blocks high and one block wide with solid floor, ceiling and walls; try another Height or a shorter Min length.",
                        this.tall
                    );
            }

            return text;
        }
    }
}
