package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.scan.OldChunkScan;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Marks overworld chunks generated before 1.18 (bedrock floor at Y 0, nothing below, no deepslate), the way old areas of
 * long-lived servers look. The decision is in {@link OldChunkScan}; this class only schedules it and draws the result.
 */
public class OldChunks extends EspModule {
    private static final int OLD_PRE117 = 0xFFFF7A3D;
    private static final int OLD_117 = 0xFFE8D24A;
    private static final int NEW_COLOR = 0x884A8CFF;
    private static final int MAX_BOXES = 3000;

    private final Setting.Number range = this.add(new Setting.Number("Range", "Show marked chunks up to this far (blocks); chunks you already passed stay marked", 256.0, 32.0, 4096.0).curved(2.0));
    private final Setting.Number minConfidence = this.add(
        new Setting.Number("Min confidence", "How sure (0-100) the chunk checks must be before a chunk is marked old; several signs have to agree to reach 70", 70.0, 30.0, 100.0)
    );
    private final Setting.Bool showNew = this.add(new Setting.Bool("Show new chunks too", "Also outline the chunks that are surely 1.18 or newer, in blue", false));
    private final Setting.Bool fill = this.add(new Setting.Bool("Fill", "Draw each chunk as a 1-block slab so the fill of your ESP look shows, instead of a flat outline", false));
    private final Setting.Choice<OldChunks.HeightMode> heightMode = this.add(
        new Setting.Choice<>("Draw at", "Surface follows the ground of each chunk; Fixed uses the Height setting", OldChunks.HeightMode.SURFACE)
    );
    private final Setting.Number height = this.add(new Setting.Number("Height", "Y of the outline in Fixed mode", 64.0, -64.0, 320.0));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when old chunks turn up", true));
    private final Setting.Action rescan = this.add(new Setting.Action("Rescan", "Forget every chunk result and check them again", this::clearAll));

    private final Long2ObjectOpenHashMap<OldChunks.Entry> entries = new Long2ObjectOpenHashMap<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final ChunkQueue chunks = new ChunkQueue();
    private final List<Long> fresh = new ArrayList<>();
    private String context = "";
    private long ticks;
    private boolean dirty = true;

    public OldChunks() {
        super("Old Chunks", "Marks overworld chunks generated before 1.18 on upgraded servers: old areas hold old bases.");
    }

    public enum HeightMode {
        SURFACE("Surface"),
        FIXED("Fixed");

        private final String label;

        HeightMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return Lang.t(this.label);
        }
    }

    private record Entry(OldChunkScan.Result result, int surface) {
    }

    private void clearAll() {
        this.entries.clear();
        this.targets.clear();
        this.fresh.clear();
        this.chunks.clear();
        this.setCount(0);
        this.dirty = true;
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

        if (MC.level.dimension() != Level.OVERWORLD) {
            if (!this.targets.isEmpty()) {
                this.targets.clear();
                this.setCount(0);
            }

            return;
        }

        ChunkPos center = MC.player.chunkPosition();
        if (this.ticks % 20L == 0L && this.chunks.isEmpty()) {
            this.chunks.refill(MC.level, center.x, center.z, Math.min(32, MC.options.getEffectiveRenderDistance() + 1), this.ticks, 1000000000L);
        }

        long deadline = System.nanoTime() + 700000L;
        int done = 0;
        int min = this.minConfidence.get().intValue();

        while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
            long pos = this.chunks.poll();
            LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
            if (chunk != null) {
                OldChunkScan.Result r = OldChunkScan.classify(new OldChunks.ChunkSource(chunk));
                this.entries.put(pos, new OldChunks.Entry(r, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, 8, 8)));
                this.chunks.scanned(pos, this.ticks);
                this.dirty = true;
                if (r.verdict(min) == OldChunkScan.Verdict.OLD) {
                    this.fresh.add(pos);
                }

                done++;
            }
        }

        if (this.ticks % 100L == 0L) {
            this.announce(center);
        }

        if (this.dirty || this.ticks % 10L == 0L) {
            this.dirty = false;
            this.rebuild(min);
        }
    }

    private void announce(ChunkPos center) {
        if (!this.fresh.isEmpty() && this.alerts.get()) {
            long best = this.fresh.get(0);
            long bestD = Long.MAX_VALUE;
            for (long k : this.fresh) {
                long dx = ChunkPos.getX(k) - center.x;
                long dz = ChunkPos.getZ(k) - center.z;
                if (dx * dx + dz * dz < bestD) {
                    bestD = dx * dx + dz * dz;
                    best = k;
                }
            }

            OldChunks.Entry e = this.entries.get(best);
            int score = e == null ? 0 : e.result.score();
            String text = Lang.f("Old chunk at %d %d (%d%% sure)", ChunkPos.getX(best) * 16 + 8, ChunkPos.getZ(best) * 16 + 8, score);
            if (this.fresh.size() > 1) {
                text = Lang.f("%s (+%d more)", text, this.fresh.size() - 1);
            }

            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Old Chunks", text, OLD_PRE117);
            } else {
                MC.player.displayClientMessage(Component.literal("[Old Chunks] " + text), false);
            }
        }

        this.fresh.clear();
    }

    private void rebuild(int min) {
        this.targets.clear();
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        double max = this.range.get();
        double maxSq = max * max;
        boolean fixed = this.heightMode.get() == OldChunks.HeightMode.FIXED;
        double thick = this.fill.get() ? 1.0 : 0.04;
        boolean withNew = this.showNew.get();
        int old = 0;

        for (Long2ObjectOpenHashMap.Entry<OldChunks.Entry> en : this.entries.long2ObjectEntrySet()) {
            long key = en.getLongKey();
            OldChunkScan.Verdict v = en.getValue().result.verdict(min);
            if (v == OldChunkScan.Verdict.UNKNOWN || v == OldChunkScan.Verdict.NEW && !withNew) {
                continue;
            }

            double x0 = ChunkPos.getX(key) * 16;
            double z0 = ChunkPos.getZ(key) * 16;
            double dx = x0 + 8.0 - view.x;
            double dz = z0 + 8.0 - view.z;
            if (dx * dx + dz * dz > maxSq || this.targets.size() >= MAX_BOXES) {
                continue;
            }

            double y = fixed ? this.height.get() : en.getValue().surface;
            int color;
            String label;
            if (v == OldChunkScan.Verdict.OLD) {
                old++;
                color = en.getValue().result.era117() ? OLD_117 : OLD_PRE117;
                label = Lang.f("Old chunk %d%%", en.getValue().result.score());
            } else {
                color = NEW_COLOR;
                label = Lang.t("New chunk");
            }

            this.targets.add(new EspModule.Target(new AABB(x0, y, z0, x0 + 16.0, y + thick, z0 + 16.0), EspRenderer.alpha(color, 1.0F), key, label));
        }

        this.setCount(old);
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    /** Reads a loaded chunk straight from its sections (no BlockPos allocation). */
    private static final class ChunkSource implements OldChunkScan.Source {
        private final LevelChunk chunk;
        private final LevelChunkSection[] sections;

        ChunkSource(LevelChunk chunk) {
            this.chunk = chunk;
            this.sections = chunk.getSections();
        }

        @Override
        public BlockState get(int x, int y, int z) {
            return this.sections[this.chunk.getSectionIndex(y)].getBlockState(x, y & 15, z);
        }

        @Override
        public int minY() {
            return this.chunk.getMinY();
        }

        @Override
        public int maxY() {
            return this.chunk.getMinY() + this.chunk.getHeight();
        }

        @Override
        public boolean sectionEmpty(int secMinY) {
            return this.sections[this.chunk.getSectionIndex(secMinY)].hasOnlyAir();
        }

        @Override
        public boolean sectionMayHave(int secMinY, Predicate<BlockState> p) {
            return this.sections[this.chunk.getSectionIndex(secMinY)].maybeHas(p);
        }
    }
}
