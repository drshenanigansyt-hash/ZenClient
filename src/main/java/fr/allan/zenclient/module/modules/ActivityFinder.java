package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.PoweredBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Finds people who are active right now, underground, anywhere in your render distance: the server sends your client
 * every block-light change and every redstone switch in the chunks you have loaded, even where you can't see. This keeps
 * the block light it was sent for each chunk below "Max height", and when an update arrives compares it nibble by nibble:
 * a torch placed or broken, a lit base opened, a lamp switched. Redstone components changing state (clocks, doors, farms)
 * are flagged from the block updates. Natural causes are skipped: lava flowing, redstone ore lit by a mob, amethyst, and
 * the first seconds of a chunk (the server finishes lighting new chunks then). Nothing is sent to the server.
 */
public class ActivityFinder extends EspModule {
    private static final byte[] ZERO = new byte[2048];
    private static final int MAX_CHUNKS = 1500;
    private static final int MAX_MARKS = 600;
    private static final int LIGHT_COLOR = 0xFFFFB347;
    private static final int REDSTONE_COLOR = 0xFFFF4A4A;
    private final Setting.Number maxY = this.add(
        new Setting.Number("Max height", "Only watch below this Y (deepslate starts at 0; bases hide there)", 0.0, -64.0, 320.0)
    );
    private final Setting.Bool lights = this.add(new Setting.Bool("Light changes", "A light placed, broken or uncovered somewhere underground", true));
    private final Setting.Bool redstone = this.add(new Setting.Bool("Redstone", "Redstone components switching (clocks, doors, farms, pistons)", true));
    private final Setting.Number near = this.add(new Setting.Number("Ignore near you", "Skip changes within this many blocks of you (your own torches)", 24.0, 0.0, 64.0));
    private final Setting.Number settle = this.add(
        new Setting.Number("Settle time", "Seconds to ignore a chunk after it loads (the server is still lighting it)", 5.0, 1.0, 30.0)
    );
    private final Setting.Number range = this.add(new Setting.Number("Range", "Show marks up to this far (blocks)", 512.0, 32.0, 4096.0).curved(2.0));
    private final Setting.Number keep = this.add(new Setting.Number("Keep for", "Minutes a mark stays after its last change", 10.0, 1.0, 120.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Say what changed above each mark", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when activity turns up", true));
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "A bell when activity turns up (5 s apart at most)", true));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear every mark", this::clearAll));
    private final Map<Long, Map<Integer, byte[]>> light = new LinkedHashMap<>(256, 0.75F, true);
    private final Map<Long, Long> loadedAt = new HashMap<>();
    private final Set<Long> mine = new HashSet<>();
    private final Map<Long, ActivityFinder.Mark> marks = new LinkedHashMap<>();
    private final List<ActivityFinder.Mark> fresh = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String context = "";
    private long ticks;
    private long lastSound;

    public ActivityFinder() {
        super(
            "Activity Finder",
            "Flags underground spots where light or redstone changes right now: someone mining, a farm running, a door opening. Reads only what the server already sends you."
        );
    }

    private static final class Mark {
        final BlockPos pos;
        final boolean redstone;
        String what;
        int count = 1;
        long last;

        Mark(BlockPos pos, boolean redstone, String what, long now) {
            this.pos = pos;
            this.redstone = redstone;
            this.what = what;
            this.last = now;
        }
    }

    private void clearAll() {
        this.light.clear();
        this.loadedAt.clear();
        this.mine.clear();
        this.marks.clear();
        this.fresh.clear();
        this.targets.clear();
        this.setCount(0);
    }

    @Override
    public void onDisable() {
        this.clearAll();
    }

    private boolean watching() {
        return this.isActive() && MC.level != null && MC.player != null && MC.level.dimension() != net.minecraft.world.level.Level.NETHER;
    }

    private int maxSection() {
        return SectionPos.blockToSectionCoord((int)Math.floor(this.maxY.get()));
    }

    // ---- light ----

    /** A chunk arrives with its light: that is the baseline, never a change. */
    public void onChunkLight(int cx, int cz, ClientboundLightUpdatePacketData data) {
        if (!this.watching() || !this.lights.get()) {
            return;
        }
        long key = ChunkPos.asLong(cx, cz);
        this.loadedAt.put(key, System.currentTimeMillis());
        Map<Integer, byte[]> sections = new HashMap<>();
        this.apply(data, sections, null, cx, cz);
        this.store(key, sections);
    }

    /** A light update for a loaded chunk: compare with what was there. */
    public void onLightUpdate(int cx, int cz, ClientboundLightUpdatePacketData data) {
        if (!this.watching() || !this.lights.get()) {
            return;
        }
        long key = ChunkPos.asLong(cx, cz);
        Map<Integer, byte[]> sections = this.light.get(key);
        if (sections == null) {
            sections = new HashMap<>();
        }
        Long loaded = this.loadedAt.get(key);
        boolean settled = loaded == null || System.currentTimeMillis() - loaded >= this.settle.get() * 1000.0;
        boolean compare = settled && !this.mine.contains(key);
        BlockPos[] found = new BlockPos[1];
        this.apply(data, sections, compare ? found : null, cx, cz);
        this.store(key, sections);
        if (found[0] != null) {
            this.mark(found[0], false, Lang.t("Light changed"));
        }
    }

    private void store(long key, Map<Integer, byte[]> sections) {
        this.light.put(key, sections);
        while (this.light.size() > MAX_CHUNKS) {
            Long eldest = this.light.keySet().iterator().next();
            this.light.remove(eldest);
            this.loadedAt.remove(eldest);
        }
    }

    /** Copies the packet's block light into {@code sections}; with {@code found}, looks for an unnatural change first. */
    private void apply(ClientboundLightUpdatePacketData data, Map<Integer, byte[]> sections, BlockPos[] found, int cx, int cz) {
        int min = MC.level.getLightEngine().getMinLightSection();
        int top = this.maxSection();
        BitSet mask = data.getBlockYMask();
        List<byte[]> updates = data.getBlockUpdates();
        int index = 0;
        for (int bit = mask.nextSetBit(0); bit >= 0 && index < updates.size(); bit = mask.nextSetBit(bit + 1)) {
            byte[] next = updates.get(index++);
            int sy = min + bit;
            if (sy <= top && next.length == 2048) {
                this.compareInto(sections, sy, next, found, cx, cz);
            }
        }
        BitSet empty = data.getEmptyBlockYMask();
        for (int bit = empty.nextSetBit(0); bit >= 0; bit = empty.nextSetBit(bit + 1)) {
            int sy = min + bit;
            if (sy <= top) {
                this.compareInto(sections, sy, ZERO, found, cx, cz);
            }
        }
    }

    private void compareInto(Map<Integer, byte[]> sections, int sy, byte[] next, BlockPos[] found, int cx, int cz) {
        byte[] previous = sections.get(sy);
        if (previous == null && found != null) {
            previous = this.snapshot(cx, sy, cz);
        }
        sections.put(sy, next == ZERO ? ZERO : next.clone());
        if (found != null && found[0] == null && previous != null) {
            found[0] = this.source(cx, sy, cz, previous, next);
        }
    }

    /** What the client's light engine holds now, for a section the cache never saw. */
    private byte[] snapshot(int cx, int sy, int cz) {
        DataLayer layer = MC.level.getLightEngine().getLayerListener(LightLayer.BLOCK).getDataLayerData(SectionPos.of(cx, sy, cz));
        return layer == null ? null : layer.getData().clone();
    }

    /**
     * Where a light change came from: of the changed nibbles, the brightest (before or after) is the light source or the
     * spot that was opened. Null when nothing changed or the change looks natural or is yours.
     */
    private BlockPos source(int cx, int sy, int cz, byte[] previous, byte[] next) {
        int best = -1;
        int bestLevel = 0;
        for (int i = 0; i < 2048; i++) {
            int a = previous[i] & 0xFF;
            int b = next[i] & 0xFF;
            if (a == b) {
                continue;
            }
            for (int half = 0; half < 2; half++) {
                int shift = half * 4;
                int oldLevel = a >> shift & 15;
                int newLevel = b >> shift & 15;
                if (oldLevel != newLevel && Math.max(oldLevel, newLevel) > bestLevel) {
                    bestLevel = Math.max(oldLevel, newLevel);
                    best = i * 2 + half;
                }
            }
        }
        if (best < 0 || bestLevel < 4) {
            return null;
        }
        // nibble index = y << 8 | z << 4 | x
        BlockPos pos = new BlockPos((cx << 4) + (best & 15), (sy << 4) + (best >> 8), (cz << 4) + (best >> 4 & 15));
        return this.ignored(pos) || naturalLight(pos) ? null : pos;
    }

    /** Light that changes with nobody there: lava flowing, redstone ore lit by a mob, amethyst, fire, glow berries. */
    private static boolean naturalLight(BlockPos pos) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    BlockState s = MC.level.getBlockState(m.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz));
                    if (s.is(Blocks.LAVA)
                        || s.is(Blocks.REDSTONE_ORE)
                        || s.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                        || s.is(Blocks.FIRE)
                        || s.is(Blocks.AMETHYST_CLUSTER)
                        || s.is(Blocks.LARGE_AMETHYST_BUD)
                        || s.is(Blocks.MEDIUM_AMETHYST_BUD)
                        || s.is(Blocks.SMALL_AMETHYST_BUD)
                        || s.is(Blocks.CAVE_VINES)
                        || s.is(Blocks.CAVE_VINES_PLANT)
                        || s.is(Blocks.SCULK_CATALYST)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- redstone ----

    public void onBlockChange(BlockPos pos, BlockState old, BlockState neu) {
        if (!this.watching() || !this.redstone.get() || pos.getY() > this.maxY.get()) {
            return;
        }
        BlockState which = component(neu) ? neu : component(old) ? old : null;
        if (which == null || this.mine.contains(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4)) || this.ignored(pos)) {
            return;
        }
        this.mark(pos, true, Lang.f("Redstone: %s", which.getBlock().getName().getString()));
    }

    private static boolean component(BlockState state) {
        Block b = state.getBlock();
        return b instanceof RedStoneWireBlock
            || b instanceof DiodeBlock
            || b instanceof RedstoneTorchBlock
            || b instanceof RedstoneLampBlock
            || b instanceof ObserverBlock
            || b instanceof PistonBaseBlock
            || b instanceof PistonHeadBlock
            || b instanceof MovingPistonBlock
            || b instanceof DispenserBlock
            || b instanceof HopperBlock
            || b instanceof NoteBlock
            || b instanceof DaylightDetectorBlock
            || b instanceof LeverBlock
            || b instanceof ButtonBlock
            || b instanceof BasePressurePlateBlock
            || b instanceof TripWireHookBlock
            || b instanceof TargetBlock
            || b instanceof CrafterBlock
            || b instanceof PoweredBlock;
    }

    // ---- marks ----

    private boolean ignored(BlockPos pos) {
        double d = this.near.get();
        return MC.player.position().distanceToSqr(Vec3.atCenterOf(pos)) < d * d;
    }

    private void mark(BlockPos pos, boolean redstone, String what) {
        long now = System.currentTimeMillis();
        // one mark per 4x4x4 cell, so a running clock or a lit tunnel stays one mark that counts up
        long key = BlockPos.asLong(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
        ActivityFinder.Mark m = this.marks.get(key);
        if (m == null) {
            if (this.marks.size() >= MAX_MARKS) {
                Long eldest = this.marks.keySet().iterator().next();
                this.marks.remove(eldest);
            }
            m = new ActivityFinder.Mark(pos.immutable(), redstone, what, now);
            this.marks.put(key, m);
            this.fresh.add(m);
        } else {
            m.count++;
            m.what = what;
            m.last = now;
        }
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
        // chunks you walk through underground are yours: your torches and doors there are not news
        if (MC.player.getY() <= this.maxY.get() + 16.0) {
            ChunkPos c = MC.player.chunkPosition();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (this.mine.size() < 20000) {
                        this.mine.add(ChunkPos.asLong(c.x + dx, c.z + dz));
                    }
                }
            }
        }
        long time = System.currentTimeMillis();
        long keepMs = (long)(this.keep.get() * 60000.0);
        this.marks.values().removeIf(m -> time - m.last > keepMs);
        if (this.ticks % 20L == 0L) {
            this.announce(time);
        }
        if (this.ticks % 5L == 0L) {
            this.rebuildTargets();
        }
    }

    private void announce(long time) {
        this.fresh.removeIf(m -> !this.marks.containsValue(m));
        if (this.fresh.isEmpty()) {
            return;
        }
        ActivityFinder.Mark first = this.fresh.get(0);
        if (this.alerts.get()) {
            String text = Lang.f("%s at %d %d %d", first.what, first.pos.getX(), first.pos.getY(), first.pos.getZ());
            if (this.fresh.size() > 1) {
                text = Lang.f("%s (+%d more)", text, this.fresh.size() - 1);
            }
            if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push(this.name, text, first.redstone ? REDSTONE_COLOR : LIGHT_COLOR);
            } else {
                MC.player.displayClientMessage(Component.literal("[Activity Finder] " + text), false);
            }
        }
        if (this.sound.get() && time - this.lastSound >= 5000L) {
            this.lastSound = time;
            MC.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2F, 0.8F));
        }
        this.fresh.clear();
    }

    private void rebuildTargets() {
        this.targets.clear();
        double max = this.range.get();
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        for (Map.Entry<Long, ActivityFinder.Mark> e : this.marks.entrySet()) {
            ActivityFinder.Mark m = e.getValue();
            if (view.distanceToSqr(Vec3.atCenterOf(m.pos)) <= max * max) {
                this.targets.add(new EspModule.Target(new AABB(m.pos).inflate(0.1), m.redstone ? REDSTONE_COLOR : LIGHT_COLOR, e.getKey(), m.what));
            }
        }
        this.setCount(this.marks.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.labels.get() || this.targets.isEmpty() || MC.options.hideGui || MC.screen != null || MC.player == null) {
            return;
        }
        Vec3 me = MC.player.position();
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        List<EspModule.Target> nearest = new ArrayList<>(this.targets);
        nearest.sort(Comparator.comparingDouble((EspModule.Target t) -> t.box().getCenter().distanceToSqr(view)));
        for (EspModule.Target t : nearest.subList(0, Math.min(16, nearest.size()))) {
            ActivityFinder.Mark m = this.marks.get((Long)t.key());
            if (m != null) {
                String text = (m.count > 1 ? m.what + " x" + m.count : m.what) + " · " + Math.round(Math.sqrt(t.box().getCenter().distanceToSqr(me))) + "m";
                LeakFinder.drawTag(g, new Vec3(t.box().getCenter().x, t.box().maxY + 0.4, t.box().getCenter().z), text, m.redstone ? REDSTONE_COLOR : LIGHT_COLOR);
            }
        }
    }
}
