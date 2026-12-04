package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/**
 * Nether portal coordinate maths: a label on each nether portal in range with the matching coordinates in the other
 * dimension (overworld = nether x 8, nether = overworld / 8), and the same for your own position
 * ({@link #otherDimensionText()}, for the Info HUD).
 */
public class PortalMath extends Module {
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the matching coordinates in the other dimension on each nether portal in range", true));
    private final Setting.Bool ownLine = this.add(new Setting.Bool("Own position line", "Know your own matching coordinates in the other dimension (shown in the module list and the Info HUD)", true));

    private static final class Portal {
        Vec3 center;
        String label;
    }

    private final ChunkQueue chunks = new ChunkQueue();
    private final Long2ObjectOpenHashMap<long[]> blocksByChunk = new Long2ObjectOpenHashMap<>();
    private final List<Portal> portals = new ArrayList<>();
    private String context = "";
    private String ownText = "";
    private boolean dirty;
    private long ticks;

    public PortalMath() {
        super("Portal Math", "Shows the matching coordinates in the other dimension on nether portals and for your own position.", Category.HUD);
    }

    @Override
    public void onEnable() {
        this.reset();
    }

    @Override
    public void onDisable() {
        this.reset();
        this.ownText = "";
    }

    private void reset() {
        this.chunks.clear();
        this.blocksByChunk.clear();
        this.portals.clear();
        this.dirty = false;
    }

    /** "Nether: x z" in the overworld, "Overworld: x z" in the nether, "" elsewhere or when the line is off. Cached each tick. */
    public String otherDimensionText() {
        return this.isActive() && this.ownLine.get() ? this.ownText : "";
    }

    @Override
    public String info() {
        return this.ownText;
    }

    private static String convert(Level level, double x, double z) {
        if (level.dimension() == Level.OVERWORLD) {
            return Lang.f("Nether: %d %d", (int)Math.floor(x / 8.0), (int)Math.floor(z / 8.0));
        }
        if (level.dimension() == Level.NETHER) {
            return Lang.f("Overworld: %d %d", (int)Math.floor(x * 8.0), (int)Math.floor(z * 8.0));
        }
        return "";
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            this.ownText = "";
            return;
        }
        this.ticks++;
        this.ownText = convert(MC.level, MC.player.getX(), MC.player.getZ());
        String now = WorldKey.current() + "|" + MC.level.dimension().identifier();
        if (!now.equals(this.context)) {
            this.context = now;
            this.reset();
        }
        if (!this.labels.get() || this.ownText.isEmpty()) {
            if (!this.portals.isEmpty()) {
                this.reset();
            }
            return;
        }

        ChunkPos center = MC.player.chunkPosition();
        if (this.ticks % 20L == 0L && this.chunks.isEmpty()) {
            this.chunks.refill(MC.level, center.x, center.z, Math.min(32, MC.options.getEffectiveRenderDistance() + 1), this.ticks, 200L);
        }
        long deadline = System.nanoTime() + 500000L;
        int done = 0;
        while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
            long key = this.chunks.poll();
            LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), ChunkStatus.FULL, false);
            if (chunk != null) {
                this.scan(chunk, key);
                this.chunks.scanned(key, this.ticks);
                this.dirty = true;
                done++;
            }
        }
        if (this.dirty && this.chunks.isEmpty()) {
            this.dirty = false;
            this.rebuild();
        }
    }

    private void scan(LevelChunk chunk, long key) {
        LongOpenHashSet found = new LongOpenHashSet();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection s = sections[i];
            if (s == null || s.hasOnlyAir() || !s.maybeHas(st -> st.is(Blocks.NETHER_PORTAL))) {
                continue;
            }
            int baseY = (chunk.getMinSectionY() + i) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (s.getBlockState(x, y, z).is(Blocks.NETHER_PORTAL)) {
                            found.add(BlockPos.asLong((ChunkPos.getX(key) << 4) + x, baseY + y, (ChunkPos.getZ(key) << 4) + z));
                        }
                    }
                }
            }
        }
        if (found.isEmpty()) {
            this.blocksByChunk.remove(key);
        } else {
            this.blocksByChunk.put(key, found.toLongArray());
        }
    }

    /** Joins touching portal blocks (also across chunk borders) into portals, one label each. */
    private void rebuild() {
        LongOpenHashSet all = new LongOpenHashSet();
        for (long[] a : this.blocksByChunk.values()) {
            for (long l : a) {
                all.add(l);
            }
        }
        this.portals.clear();
        LongOpenHashSet seen = new LongOpenHashSet();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long start : all) {
            if (!seen.add(start)) {
                continue;
            }
            ArrayDeque<Long> queue = new ArrayDeque<>();
            queue.add(start);
            double sx = 0, sy = 0, sz = 0;
            int n = 0;
            while (!queue.isEmpty() && n < 400) {
                long cur = queue.poll();
                int x = BlockPos.getX(cur), y = BlockPos.getY(cur), z = BlockPos.getZ(cur);
                sx += x + 0.5;
                sy += y + 0.5;
                sz += z + 0.5;
                n++;
                for (Direction d : Direction.values()) {
                    long nb = p.set(x, y, z).relative(d).asLong();
                    if (all.contains(nb) && seen.add(nb)) {
                        queue.add(nb);
                    }
                }
            }
            Portal portal = new Portal();
            portal.center = new Vec3(sx / n, sy / n, sz / n);
            portal.label = convert(MC.level, portal.center.x, portal.center.z);
            this.portals.add(portal);
        }
    }

    /** HUD element: a tag on each portal near the camera. */
    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || this.portals.isEmpty() || MC.options.hideGui || MC.screen != null || MC.player == null) {
            return;
        }
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        List<Portal> near = new ArrayList<>(this.portals);
        near.sort(Comparator.comparingDouble(pt -> pt.center.distanceToSqr(view)));
        for (Portal pt : near.subList(0, Math.min(8, near.size()))) {
            if (pt.center.distanceToSqr(view) <= 128.0 * 128.0) {
                LeakFinder.drawTag(g, new Vec3(pt.center.x, pt.center.y + 1.6, pt.center.z), pt.label, 0xFFB04DFF);
            }
        }
    }
}
