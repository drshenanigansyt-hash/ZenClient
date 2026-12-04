package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.module.scan.TrailScan;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Finds routes people built in the loaded chunks (ice roads, nether highways, torch lines, paths, rails, bridges) and draws
 * them, because a highway leads to a base. The detection is {@link TrailScan}; this class only schedules it (time-sliced,
 * ~1 ms per tick), remembers the cells of each chunk, and builds the drawing data once per rebuild.
 */
public class TrailFinder extends EspModule implements WorldDrawable {
    private final Setting.Bool ice = this.add(new Setting.Bool("Ice roads", "Runs of packed ice or blue ice, 1 to 3 wide, on the surface", true));
    private final Setting.Bool highways = this.add(new Setting.Bool("Nether highways", "Long straight cleared tunnels, 2 to 4 wide and tall, in the Nether (slower to scan)", true));
    private final Setting.Bool torches = this.add(new Setting.Bool("Torch lines", "Torches or lanterns spaced regularly along a line", true));
    private final Setting.Bool paths = this.add(new Setting.Bool("Paths", "Dirt path lines that are not part of a village", true));
    private final Setting.Bool rails = this.add(new Setting.Bool("Rails", "Rail lines that are not part of a mineshaft", true));
    private final Setting.Bool bridges = this.add(new Setting.Bool("Bridges", "Straight runs of cobblestone, obsidian or bricks over water, lava or air", true));
    private final Setting.Number minLength = this.add(new Setting.Number("Min length", "Shortest route to show (blocks)", 24.0, 8.0, 200.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Only show routes closer than this (blocks)", 160.0, 32.0, 2000.0).curved(2.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name, length and heading above each route", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell me when a new route is found", true));
    private final Setting.Bool pointAlong = this.add(new Setting.Bool("Point along", "Draw an arrow where a route reaches the edge of the loaded chunks, showing where it continues", true));

    private static final class View {
        TrailScan.Segment seg;
        String label;
        int color;
        double[] arrows = new double[0];
        List<EspModule.Target> ends = new ArrayList<>();
        String key;
    }

    private final ChunkQueue chunks = new ChunkQueue();
    private final Long2ObjectOpenHashMap<TrailScan.Cells> cells = new Long2ObjectOpenHashMap<>();
    private final List<View> views = new ArrayList<>();
    private final Set<String> known = new HashSet<>();
    private String context = "";
    private boolean cellsHighway;
    private boolean dirty;
    private boolean firstBuildDone;
    private String lastSignature = "";
    private long ticks;
    private long lastBuild;

    public TrailFinder() {
        super("Trail Finder", "Finds ice roads, nether highways, torch lines, paths, rails and bridges in the loaded chunks and draws them: a highway leads to a base.");
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        this.clearAll();
    }

    @Override
    public void onDisable() {
        this.clearAll();
    }

    private void clearAll() {
        this.chunks.clear();
        this.cells.clear();
        this.views.clear();
        this.known.clear();
        this.dirty = false;
        this.firstBuildDone = false;
        this.lastSignature = "";
        this.setCount(0);
    }

    private boolean nether() {
        return MC.level != null && MC.level.dimension() == Level.NETHER;
    }

    private EnumSet<TrailScan.Kind> kinds() {
        EnumSet<TrailScan.Kind> k = EnumSet.noneOf(TrailScan.Kind.class);
        if (this.ice.get()) {
            k.add(TrailScan.Kind.ICE_ROAD);
        }
        if (this.highways.get() && this.nether()) {
            k.add(TrailScan.Kind.HIGHWAY);
        }
        if (this.torches.get()) {
            k.add(TrailScan.Kind.TORCH_LINE);
        }
        if (this.paths.get()) {
            k.add(TrailScan.Kind.PATH);
        }
        if (this.rails.get()) {
            k.add(TrailScan.Kind.RAILS);
        }
        if (this.bridges.get()) {
            k.add(TrailScan.Kind.BRIDGE);
        }
        return k;
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.ticks++;
        String now = WorldKey.current() + "|" + MC.level.dimension().identifier();
        if (!now.equals(this.context)) {
            this.context = now;
            this.clearAll();
        }
        boolean wantHighway = this.highways.get() && this.nether();
        if (wantHighway != this.cellsHighway) {
            // highway cells were not recorded (or are no longer wanted): rescan everything
            this.cellsHighway = wantHighway;
            this.cells.clear();
            this.chunks.clear();
        }

        ChunkPos center = MC.player.chunkPosition();
        int radius = Math.min(32, MC.options.getEffectiveRenderDistance() + 1);
        if (this.ticks % 20L == 0L && this.chunks.isEmpty()) {
            this.chunks.refill(MC.level, center.x, center.z, radius, this.ticks, wantHighway ? 2400L : 1200L);
        }

        long deadline = System.nanoTime() + 1000000L;
        int done = 0;
        while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
            long key = this.chunks.poll();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk != null) {
                this.scan(chunk, cx, cz, wantHighway);
                this.chunks.scanned(key, this.ticks);
                this.dirty = true;
                done++;
            }
        }

        if (this.ticks % 100L == 0L) {
            // forget chunks well outside the render distance so memory stays bounded
            int keep = radius * 3;
            this.cells.keySet().removeIf(k -> Math.abs(ChunkPos.getX(k) - center.x) > keep || Math.abs(ChunkPos.getZ(k) - center.z) > keep);
        }

        String signature = this.kinds() + "|" + this.minLength.get().intValue();
        boolean settingsChanged = !signature.equals(this.lastSignature);
        boolean scanFinished = this.chunks.isEmpty() && this.dirty;
        if (settingsChanged || scanFinished || this.dirty && this.ticks - this.lastBuild >= 100L) {
            this.lastSignature = signature;
            this.rebuild();
        }
    }

    private void scan(LevelChunk chunk, int cx, int cz, boolean highway) {
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSectionY();
        TrailScan.Cells out = new TrailScan.Cells();
        TrailScan.scanChunk(MC.level, cx, cz, MC.level.getMinY(), MC.level.getMaxY(), highway, sy -> {
            int i = (sy >> 4) - minSection;
            if (i < 0 || i >= sections.length || sections[i] == null || sections[i].hasOnlyAir()) {
                return false;
            }
            return highway || sections[i].maybeHas(TrailScan::interesting);
        }, out);
        if (out.size() == 0) {
            this.cells.remove(ChunkPos.asLong(cx, cz));
        } else {
            this.cells.put(ChunkPos.asLong(cx, cz), out);
        }
    }

    private void rebuild() {
        this.dirty = false;
        this.lastBuild = this.ticks;
        TrailScan.Cells all = new TrailScan.Cells();
        for (TrailScan.Cells c : this.cells.values()) {
            all.addAll(c);
        }
        List<TrailScan.Segment> segs = TrailScan.segments(all, this.kinds(), this.minLength.get().intValue());
        Vec3 me = MC.player.position();
        this.views.clear();
        List<View> fresh = new ArrayList<>();
        for (TrailScan.Segment s : segs) {
            View v = this.makeView(s, me);
            this.views.add(v);
            if (this.known.add(v.key) && this.firstBuildDone) {
                fresh.add(v);
            }
        }
        this.firstBuildDone = true;
        this.setCount(this.views.size());
        if (!fresh.isEmpty() && this.alerts.get()) {
            View first = fresh.get(0);
            String text = first.label + " " + Lang.f("at %d %d", Math.round((first.seg.x1() + first.seg.x2()) / 2), Math.round((first.seg.z1() + first.seg.z2()) / 2));
            if (fresh.size() > 1) {
                text = Lang.f("%s (+%d more)", text, fresh.size() - 1);
            }
            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Trail Finder", text, first.color);
            } else {
                MC.player.displayClientMessage(Component.literal("[Trail Finder] " + text), false);
            }
        }
    }

    private static int colorOf(TrailScan.Kind k) {
        return switch (k) {
            case ICE_ROAD -> 0xFF66E0FF;
            case HIGHWAY -> 0xFFFF6A3D;
            case TORCH_LINE -> 0xFFFFD84D;
            case PATH -> 0xFFC9A66B;
            case RAILS -> 0xFFD0D0D0;
            case BRIDGE -> 0xFFA583FF;
        };
    }

    private static String nameOf(TrailScan.Kind k) {
        return Lang.t(switch (k) {
            case ICE_ROAD -> "Ice road";
            case HIGHWAY -> "Nether highway";
            case TORCH_LINE -> "Torch line";
            case PATH -> "Path";
            case RAILS -> "Rails";
            case BRIDGE -> "Bridge";
        });
    }

    private boolean loaded(double x, double z) {
        return MC.level.getChunkSource().getChunk(((int)Math.floor(x)) >> 4, ((int)Math.floor(z)) >> 4, ChunkStatus.FULL, false) != null;
    }

    private View makeView(TrailScan.Segment s, Vec3 me) {
        View v = new View();
        v.seg = s;
        v.color = colorOf(s.kind());
        double ux = s.x2() - s.x1();
        double uz = s.z2() - s.z1();
        double len = Math.max(1.0, Math.hypot(ux, uz));
        ux /= len;
        uz /= len;
        // an end is "open" when the route would carry on into a chunk that is not loaded
        boolean open1 = !this.loaded(s.x1() - ux * 3, s.z1() - uz * 3);
        boolean open2 = !this.loaded(s.x2() + ux * 3, s.z2() + uz * 3);
        boolean toEnd2;
        if (open1 != open2) {
            toEnd2 = open2;
        } else {
            toEnd2 = me.distanceToSqr(s.x2(), s.y2(), s.z2()) >= me.distanceToSqr(s.x1(), s.y1(), s.z1());
        }
        double hx = toEnd2 ? ux : -ux;
        double hz = toEnd2 ? uz : -uz;
        v.label = Lang.f("%s, %d m, heading %s", nameOf(s.kind()), s.length(), TrailScan.compass(hx, hz));
        double midX = (s.x1() + s.x2()) / 2;
        double midZ = (s.z1() + s.z2()) / 2;
        v.key = s.kind() + "@" + Math.floorDiv((int)midX, 64) + "," + Math.floorDiv((int)midZ, 64) + "," + s.dirX() + s.dirZ();

        List<Double> lines = new ArrayList<>();
        if (open1) {
            arrow(lines, s.x1(), s.y1(), s.z1(), -ux, -uz);
        }
        if (open2) {
            arrow(lines, s.x2(), s.y2(), s.z2(), ux, uz);
        }
        v.arrows = new double[lines.size()];
        for (int i = 0; i < v.arrows.length; i++) {
            v.arrows[i] = lines.get(i);
        }
        v.ends.add(new EspModule.Target(new AABB(s.x1() - 1.5, s.y1(), s.z1() - 1.5, s.x1() + 1.5, s.y1() + 2, s.z1() + 1.5), v.color, v.key + "a", null));
        v.ends.add(new EspModule.Target(new AABB(s.x2() - 1.5, s.y2(), s.z2() - 1.5, s.x2() + 1.5, s.y2() + 2, s.z2() + 1.5), v.color, v.key + "b", null));
        return v;
    }

    /** A shaft 12 blocks long past (x,y,z) plus two wings, as 3 lines of 6 numbers. */
    private static void arrow(List<Double> out, double x, double y, double z, double ux, double uz) {
        double tx = x + ux * 12, tz = z + uz * 12, ty = y + 1;
        double cos = Math.cos(Math.toRadians(150)), sin = Math.sin(Math.toRadians(150));
        double[][] wings = {{ux * cos - uz * sin, ux * sin + uz * cos}, {ux * cos + uz * sin, -ux * sin + uz * cos}};
        add(out, x, ty, z, tx, ty, tz);
        for (double[] w : wings) {
            add(out, tx, ty, tz, tx + w[0] * 3, ty, tz + w[1] * 3);
        }
    }

    private static void add(List<Double> out, double... v) {
        for (double d : v) {
            out.add(d);
        }
    }

    /** Squared distance from a point to the segment, in the horizontal plane widened by the height difference. */
    private static double nearDistSq(TrailScan.Segment s, double px, double py, double pz) {
        double dx = s.x2() - s.x1(), dz = s.z2() - s.z1();
        double l2 = dx * dx + dz * dz;
        double t = l2 < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, ((px - s.x1()) * dx + (pz - s.z1()) * dz) / l2));
        double nx = s.x1() + dx * t - px, ny = s.y1() + (s.y2() - s.y1()) * t - py, nz = s.z1() + dz * t - pz;
        return nx * nx + ny * ny + nz * nz;
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        double max = this.range.get();
        max *= max;
        for (int i = 0; i < this.views.size(); i++) {
            View v = this.views.get(i);
            if (nearDistSq(v.seg, cameraPos.x, cameraPos.y, cameraPos.z) <= max) {
                out.addAll(v.ends);
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        if (!this.isActive() || MC.gameRenderer == null) {
            return;
        }
        Vec3 cam = MC.gameRenderer.getMainCamera().position();
        double max = this.range.get();
        max *= max;
        boolean arrows = this.pointAlong.get();
        for (int i = 0; i < this.views.size(); i++) {
            View v = this.views.get(i);
            TrailScan.Segment s = v.seg;
            if (nearDistSq(s, cam.x, cam.y, cam.z) > max) {
                continue;
            }
            drawer.line(s.x1(), s.y1() + 0.6, s.z1(), s.x2(), s.y2() + 0.6, s.z2(), v.color);
            if (arrows) {
                double[] a = v.arrows;
                for (int j = 0; j + 5 < a.length; j += 6) {
                    drawer.line(a[j], a[j + 1], a[j + 2], a[j + 3], a[j + 4], a[j + 5], v.color);
                }
            }
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || this.views.isEmpty() || MC.options.hideGui || MC.screen != null || MC.player == null) {
            return;
        }
        Vec3 cam = MC.gameRenderer.getMainCamera().position();
        double max = this.range.get();
        max *= max;
        List<View> near = new ArrayList<>();
        for (int i = 0; i < this.views.size(); i++) {
            View v = this.views.get(i);
            if (nearDistSq(v.seg, cam.x, cam.y, cam.z) <= max) {
                near.add(v);
            }
        }
        near.sort(Comparator.comparingDouble(v -> nearDistSq(v.seg, cam.x, cam.y, cam.z)));
        for (View v : near.subList(0, Math.min(8, near.size()))) {
            TrailScan.Segment s = v.seg;
            double dx = s.x2() - s.x1(), dz = s.z2() - s.z1();
            double l2 = dx * dx + dz * dz;
            double t = l2 < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, ((cam.x - s.x1()) * dx + (cam.z - s.z1()) * dz) / l2));
            Vec3 at = new Vec3(s.x1() + dx * t, s.y1() + (s.y2() - s.y1()) * t + 1.6, s.z1() + dz * t);
            LeakFinder.drawTag(g, at, v.label, v.color);
        }
    }
}
