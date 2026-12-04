package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Finds clusters of item frames (and glow item frames) holding filled maps or many other items: map art walls and display
 * rooms, which almost always mean a base. Frames are entities, so only those the server sends (tracking range) are seen;
 * clusters seen earlier stay marked until you come back within {@link #FORGET} blocks and they are gone.
 */
public class MapWallFinder extends EspModule {
    private static final int MAP_COLOR = 0xFFE05AFF;
    private static final int ITEM_COLOR = 0xFFFFB84A;
    private static final int MAX_FRAMES = 4000;
    private static final double LINK_SQ = 25.0;
    private static final double FORGET = 64.0;

    private final Setting.Number minFrames = this.add(new Setting.Number("Min frames", "A group of at least this many frames close together (5 blocks apart at most) counts as a find", 4.0, 2.0, 40.0));
    private final Setting.Bool nonMap = this.add(new Setting.Bool("Count non-map items", "Frames holding other items count too (display rooms, item walls), not only maps", true));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Show finds up to this far (blocks); finds you walked away from stay marked", 256.0, 32.0, 2048.0).curved(2.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Write the number of maps and items above each find", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a new find turns up", true));

    private final Map<Long, MapWallFinder.Cluster> memory = new HashMap<>();
    private final java.util.Set<Long> known = new java.util.HashSet<>();
    private final List<MapWallFinder.Cluster> fresh = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final List<MapWallFinder.Cluster> shown = new ArrayList<>();
    private String context = "";
    private long ticks;

    public MapWallFinder() {
        super("Map Wall Finder", "Flags groups of item frames holding maps or many items: map art walls and display rooms mean a base.");
    }

    private record Cluster(long key, AABB box, int maps, int items, double cx, double cy, double cz) {
        int color() {
            return this.maps > 0 ? MAP_COLOR : ITEM_COLOR;
        }

        String label() {
            return Lang.f("%d maps / %d items", this.maps, this.items);
        }
    }

    private void clearAll() {
        this.memory.clear();
        this.known.clear();
        this.fresh.clear();
        this.targets.clear();
        this.shown.clear();
        this.setCount(0);
    }

    @Override
    public void onDisable() {
        this.clearAll();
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

        if (this.ticks % 10L != 0L) {
            return;
        }

        this.scan();
        if (this.ticks % 100L == 0L) {
            this.announce();
        }
    }

    private void scan() {
        List<ItemFrame> frames = new ArrayList<>();
        Vec3 me = MC.player.position();
        double reach = Math.max(this.range.get(), 64.0);
        for (Entity e : MC.level.entitiesForRendering()) {
            if (e instanceof ItemFrame f && !f.isRemoved() && !f.getItem().isEmpty() && f.distanceToSqr(me) <= reach * reach) {
                frames.add(f);
                if (frames.size() >= MAX_FRAMES) {
                    break;
                }
            }
        }

        int n = frames.size();
        int[] parent = new int[n];
        Long2ObjectOpenHashMap<List<Integer>> cells = new Long2ObjectOpenHashMap<>();
        int[][] pos = new int[n][3];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
            BlockPos p = frames.get(i).blockPosition();
            pos[i] = new int[]{Math.floorDiv(p.getX(), 5), Math.floorDiv(p.getY(), 5), Math.floorDiv(p.getZ(), 5)};
            cells.computeIfAbsent(cell(pos[i][0], pos[i][1], pos[i][2]), k -> new ArrayList<>()).add(i);
        }

        for (int i = 0; i < n; i++) {
            Vec3 a = frames.get(i).position();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        List<Integer> in = cells.get(cell(pos[i][0] + dx, pos[i][1] + dy, pos[i][2] + dz));
                        if (in != null) {
                            for (int j : in) {
                                if (j < i && frames.get(j).position().distanceToSqr(a) <= LINK_SQ) {
                                    parent[find(parent, i)] = find(parent, j);
                                }
                            }
                        }
                    }
                }
            }
        }

        Map<Integer, List<ItemFrame>> groups = new HashMap<>();
        for (int i = 0; i < n; i++) {
            groups.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(frames.get(i));
        }

        // Forget remembered finds in the area we can see right now; the live scan re-adds the ones that still exist
        this.memory.values().removeIf(c -> me.distanceToSqr(c.cx, c.cy, c.cz) <= FORGET * FORGET);
        int need = this.minFrames.get().intValue();
        boolean other = this.nonMap.get();

        for (List<ItemFrame> g : groups.values()) {
            int maps = 0;
            int items = 0;
            AABB box = null;
            for (ItemFrame f : g) {
                if (f.hasFramedMap()) {
                    maps++;
                } else {
                    items++;
                }

                box = box == null ? f.getBoundingBox() : box.minmax(f.getBoundingBox());
            }

            if (box != null && maps + (other ? items : 0) >= need) {
                Vec3 c = box.getCenter();
                long key = BlockPos.asLong((int)Math.floor(box.minX), (int)Math.floor(box.minY), (int)Math.floor(box.minZ));
                MapWallFinder.Cluster cl = new MapWallFinder.Cluster(key, box.inflate(0.3), maps, items, c.x, c.y, c.z);
                this.memory.put(key, cl);
                if (this.known.add(key)) {
                    this.fresh.add(cl);
                }
            }
        }

        this.rebuild();
    }

    private static long cell(int x, int y, int z) {
        return ((long)x & 0x1FFFFFL) << 42 | ((long)y & 0x1FFFFFL) << 21 | (long)z & 0x1FFFFFL;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }

        return i;
    }

    private void rebuild() {
        this.targets.clear();
        this.shown.clear();
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        double max = this.range.get();
        for (MapWallFinder.Cluster c : this.memory.values()) {
            if (view.distanceToSqr(c.cx, c.cy, c.cz) <= max * max) {
                this.shown.add(c);
                this.targets.add(new EspModule.Target(c.box, EspRenderer.alpha(c.color(), 1.0F), c.key, c.label()));
            }
        }

        this.setCount(this.shown.size());
    }

    private void announce() {
        this.fresh.removeIf(c -> !this.memory.containsKey(c.key));
        if (!this.fresh.isEmpty() && this.alerts.get()) {
            MapWallFinder.Cluster first = this.fresh.get(0);
            String text = Lang.f("%s at %d %d %d", first.label(), (int)first.cx, (int)first.cy, (int)first.cz);
            if (this.fresh.size() > 1) {
                text = Lang.f("%s (+%d more)", text, this.fresh.size() - 1);
            }

            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Map Wall Finder", text, first.color());
            } else {
                MC.player.displayClientMessage(Component.literal("[Map Wall Finder] " + text), false);
            }
        }

        this.fresh.clear();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !this.shown.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();
            List<MapWallFinder.Cluster> nearest = new ArrayList<>(this.shown);
            nearest.sort(Comparator.comparingDouble(c -> me.distanceToSqr(c.cx, c.cy, c.cz)));
            for (MapWallFinder.Cluster c : nearest.subList(0, Math.min(16, nearest.size()))) {
                String text = c.label() + " - " +Math.round(Math.sqrt(me.distanceToSqr(c.cx, c.cy, c.cz))) + "m";
                LeakFinder.drawTag(g, new Vec3(c.cx, c.box.maxY + 0.4, c.cz), text, c.color());
            }
        }
    }
}
