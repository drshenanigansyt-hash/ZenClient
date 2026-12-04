package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.SeedStructures;
import fr.allan.zenclient.util.WorldKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Finds structures in the chunks the server has sent, by blocks only they are made of (a trial spawner or vault,
 * reinforced deepslate, end portal frames, a bell...) or by a mix of their blocks in one chunk (rails with fences or
 * cobwebs for a mineshaft, a spawner in mossy cobblestone for a dungeon). Hits of one kind in chunks close together are
 * one structure. Each chunk is read once (rechecked after a minute), ~1 ms per tick, sections without any of these blocks
 * skipped by their palette. It only knows what the server shows: underground structures a server hides stay hidden
 * (Seed World marks them from the seed instead).
 */
public class StructureDetector extends EspModule {
    private record Need(int[] blocks, int min) {
    }

    private static final class Kind {
        final String name;
        final String hint;
        final int color;
        final boolean on;
        // chunks between two hits that still count as the same structure
        final int spread;
        final int[] markers;
        final List<StructureDetector.Need> needs;
        Setting.Bool enabled;

        Kind(String name, String hint, int color, boolean on, int spread, int[] markers, List<StructureDetector.Need> needs) {
            this.name = name;
            this.hint = hint;
            this.color = color;
            this.on = on;
            this.spread = spread;
            this.markers = markers;
            this.needs = needs;
        }

        boolean matches(int[] count) {
            for (int m : this.markers) {
                if (count[m] > 0) {
                    return true;
                }
            }
            if (this.needs.isEmpty()) {
                return false;
            }
            for (StructureDetector.Need need : this.needs) {
                int total = 0;
                for (int b : need.blocks()) {
                    total += count[b];
                }
                if (total < need.min()) {
                    return false;
                }
            }
            return true;
        }

        /** Around every block of this kind found in the chunk. */
        AABB box(int[] count, int[] bounds) {
            int[] out = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (int m : this.markers) {
                grow(out, count, bounds, m);
            }
            for (StructureDetector.Need need : this.needs) {
                for (int b : need.blocks()) {
                    grow(out, count, bounds, b);
                }
            }
            return new AABB(out[0], out[1], out[2], out[3] + 1, out[4] + 1, out[5] + 1);
        }

        private static void grow(int[] out, int[] count, int[] bounds, int b) {
            if (count[b] > 0) {
                for (int i = 0; i < 3; i++) {
                    out[i] = Math.min(out[i], bounds[b * 6 + i]);
                    out[i + 3] = Math.max(out[i + 3], bounds[b * 6 + i + 3]);
                }
            }
        }
    }

    private record Hit(int kind, int cx, int cz, AABB box) {
    }

    private record Found(int kind, AABB box, Set<Long> chunks) {
    }

    // every block any kind looks at, and its slot in the per-chunk counts
    private static final Map<Block, Integer> INDEX = new LinkedHashMap<>();
    private static final List<StructureDetector.Kind> KINDS = new ArrayList<>();
    private static final Predicate<BlockState> SIGNATURE;

    static {
        kind("Trial Chamber", "Trial spawners and vaults, or lots of tuff bricks with waxed copper", 0xFFE0A050, true, 4,
            ids("trial_spawner", "vault"),
            need(40, "tuff_bricks", "chiseled_tuff", "chiseled_tuff_bricks", "polished_tuff", "waxed_copper_block", "waxed_cut_copper",
                "waxed_copper_grate", "waxed_oxidized_cut_copper", "waxed_oxidized_copper_grate", "waxed_weathered_cut_copper", "waxed_exposed_cut_copper"));
        kind("Ancient City", "Reinforced deepslate, or deepslate tiles with soul lanterns, grey wool or shriekers", 0xFF3FB8B0, true, 8,
            ids("reinforced_deepslate"),
            need(60, "deepslate_tiles", "cracked_deepslate_tiles", "deepslate_tile_stairs", "deepslate_tile_slab", "deepslate_tile_wall", "polished_deepslate", "deepslate_bricks"),
            need(2, "soul_lantern", "gray_wool", "gray_carpet", "sculk_shrieker"));
        kind("Stronghold", "End portal frames or infested stone bricks, or stone bricks with iron bars and doors", 0xFF9AD15A, true, 6,
            ids("end_portal_frame", "infested_stone_bricks", "infested_mossy_stone_bricks", "infested_cracked_stone_bricks"),
            need(60, "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"),
            need(2, "iron_bars", "iron_door"));
        kind("Mineshaft", "Rails with wooden fences or cobwebs", 0xFFB08850, false, 6, ids(),
            need(4, "rail"), need(3, "oak_fence", "dark_oak_fence", "cobweb"));
        kind("Dungeon", "A mob spawner in mossy cobblestone", 0xFFC8C8C8, true, 1, ids(),
            need(1, "spawner"), need(4, "mossy_cobblestone"));
        kind("Desert Pyramid", "Blue and orange terracotta with chiseled or cut sandstone", 0xFFF0D080, true, 2, ids(),
            need(1, "blue_terracotta"), need(4, "orange_terracotta"), need(4, "chiseled_sandstone", "cut_sandstone"));
        kind("Jungle Temple", "Chiseled stone bricks and mossy cobblestone with its trap parts", 0xFF60C060, true, 2, ids(),
            need(1, "chiseled_stone_bricks"), need(12, "mossy_cobblestone"), need(1, "tripwire_hook", "dispenser", "sticky_piston", "lever"));
        kind("Ocean Monument", "Wet sponges, or prismarine bricks, dark prismarine and sea lanterns", 0xFF40D0C0, true, 4,
            ids("wet_sponge"), need(20, "prismarine_bricks", "dark_prismarine", "sea_lantern"));
        kind("Woodland Mansion", "Lots of dark oak planks with dark oak logs and cobblestone (a dark oak base looks the same)", 0xFF8A6040, true, 6, ids(),
            need(40, "dark_oak_planks"), need(10, "dark_oak_log"), need(20, "cobblestone"));
        kind("Pillager Outpost", "Dark oak logs, birch planks and cobblestone together", 0xFF9AA0A6, true, 2, ids(),
            need(8, "dark_oak_log"), need(12, "birch_planks"), need(8, "cobblestone"));
        kind("Village", "A village bell", 0xFFFFD040, false, 6, ids("bell"));
        kind("Trail Ruins", "Suspicious gravel with mud bricks or terracotta", 0xFFD08060, true, 3, ids(),
            need(1, "suspicious_gravel"), need(4, "mud_bricks", "terracotta"));
        kind("Ruined Portal", "Crying obsidian with obsidian", 0xFFA060FF, false, 1, ids(),
            need(1, "crying_obsidian"), need(3, "obsidian"));
        kind("Geode", "Budding amethyst, or amethyst with calcite", 0xFFC080FF, false, 1,
            ids("budding_amethyst"), need(10, "amethyst_block"), need(10, "calcite"));
        kind("Fossil", "Bone blocks together", 0xFFF0F0E0, false, 1, ids(), need(8, "bone_block"));
        kind("Nether Fortress", "Nether bricks with nether brick fences", 0xFFC04848, true, 6, ids(),
            need(30, "nether_bricks", "nether_brick_fence", "nether_brick_stairs"), need(2, "nether_brick_fence"));
        kind("Bastion Remnant", "Gilded blackstone, or lots of polished blackstone bricks", 0xFFD0A030, true, 4,
            ids("gilded_blackstone"),
            need(40, "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone_brick_stairs",
                "polished_blackstone_brick_slab", "polished_blackstone_brick_wall"));
        kind("End City", "Purpur with end stone bricks, or the end ship's dragon head", 0xFFD080D0, true, 4,
            ids("dragon_wall_head", "dragon_head"),
            need(20, "purpur_block", "purpur_pillar", "purpur_stairs", "purpur_slab"), need(4, "end_stone_bricks"));
        SIGNATURE = state -> INDEX.containsKey(state.getBlock());
    }

    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Show structures up to this far (blocks)", 1024.0, 64.0, 8192.0).curved(2.0)
    );
    private final Setting.Bool fromSeed = this.add(
        new Setting.Bool(
            "From the seed",
            "Also mark where the world seed (Seed Predictor's Seed) puts them, even ones the server hides. Worked out from the placement rules and biomes without terrain, so a few may not really be there",
            true
        )
    );
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name each structure above it", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a new one turns up", true));
    private final Setting.Action rescan = this.add(new Setting.Action("Rescan", "Read every loaded chunk again", this::rescanAll));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear every structure found", this::forgetAll));
    private final ChunkQueue chunks = new ChunkQueue();
    private final Map<Long, List<StructureDetector.Hit>> hits = new HashMap<>();
    private final List<StructureDetector.Found> found = new ArrayList<>();
    private final Map<Integer, Set<Long>> announced = new HashMap<>();
    private final List<StructureDetector.Found> fresh = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private boolean dirty;
    private long ticks;
    private String context = "";
    // seed side: worked out on its own thread, read by the game thread
    private static final Map<String, Integer> SEED_Y = Map.ofEntries(
        Map.entry("Trial Chamber", -30), Map.entry("Ancient City", -51), Map.entry("Stronghold", 20), Map.entry("Mineshaft", 20),
        Map.entry("Desert Pyramid", 64), Map.entry("Jungle Temple", 70), Map.entry("Ocean Monument", 45), Map.entry("Woodland Mansion", 70),
        Map.entry("Pillager Outpost", 70), Map.entry("Village", 70), Map.entry("Trail Ruins", 55), Map.entry("Ruined Portal", 64),
        Map.entry("Nether Fortress", 70), Map.entry("Bastion Remnant", 50), Map.entry("End City", 65)
    );
    private final java.util.concurrent.ExecutorService seedThread = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ZenClient structures from seed");
        t.setDaemon(true);
        return t;
    });
    private volatile List<SeedStructures.Spot> seedSpots = List.of();
    private volatile boolean seedBusy;
    private SeedStructures seedStructures;
    private String seedFor = "";
    private int seedX = Integer.MIN_VALUE;
    private int seedZ;
    private boolean seedFailed;

    public StructureDetector() {
        super(
            "Structure Detector",
            "Finds the structures you pick in the chunks around you by the blocks they are made of, and marks them. Underground ones a server hides stay hidden."
        );
        for (StructureDetector.Kind k : KINDS) {
            k.enabled = this.add(new Setting.Bool(k.name, k.hint, k.on));
        }
    }

    private static int[] ids(String... ids) {
        List<Integer> out = new ArrayList<>();
        for (String id : ids) {
            Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id));
            // an id this version does not have reads as air: left out
            if (block != Blocks.AIR) {
                out.add(INDEX.computeIfAbsent(block, b -> INDEX.size()));
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    private static StructureDetector.Need need(int min, String... ids) {
        return new StructureDetector.Need(ids(ids), min);
    }

    private static void kind(String name, String hint, int color, boolean on, int spread, int[] markers, StructureDetector.Need... needs) {
        KINDS.add(new StructureDetector.Kind(name, hint, color, on, spread, markers, List.of(needs)));
    }

    private void rescanAll() {
        this.chunks.rescanAll();
    }

    private void forgetAll() {
        this.hits.clear();
        this.found.clear();
        this.announced.clear();
        this.fresh.clear();
        this.targets.clear();
        this.chunks.clear();
        this.setCount(0);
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
            this.forgetAll();
        }
        ChunkPos center = MC.player.chunkPosition();
        if (this.ticks % 20L == 0L && this.chunks.isEmpty()) {
            this.chunks.refill(MC.level, center.x, center.z, Math.min(32, MC.options.getEffectiveRenderDistance() + 1), this.ticks, 1200L);
        }
        long deadline = System.nanoTime() + 1_000_000L;
        int done = 0;
        while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
            long pos = this.chunks.poll();
            LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
            if (chunk != null) {
                this.scan(chunk);
                this.chunks.scanned(pos, this.ticks);
                done++;
            }
        }
        if (this.ticks % 40L == 0L) {
            this.updateSeed(center);
        }
        if (this.ticks % 10L == 0L) {
            if (this.dirty) {
                this.dirty = false;
                this.group();
            }
            this.rebuildTargets();
        }
        if (this.ticks % 40L == 0L) {
            this.announce();
        }
    }

    private void scan(LevelChunk chunk) {
        int n = INDEX.size();
        int[] count = new int[n];
        int[] bounds = new int[n * 6];
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir() || !section.getStates().maybeHas(SIGNATURE)) {
                continue;
            }
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        Integer b = INDEX.get(section.getBlockState(x, y, z).getBlock());
                        if (b != null) {
                            int bx = baseX + x;
                            int by = baseY + y;
                            int bz = baseZ + z;
                            int o = b * 6;
                            if (count[b]++ == 0) {
                                bounds[o] = bx;
                                bounds[o + 1] = by;
                                bounds[o + 2] = bz;
                                bounds[o + 3] = bx;
                                bounds[o + 4] = by;
                                bounds[o + 5] = bz;
                            } else {
                                bounds[o] = Math.min(bounds[o], bx);
                                bounds[o + 1] = Math.min(bounds[o + 1], by);
                                bounds[o + 2] = Math.min(bounds[o + 2], bz);
                                bounds[o + 3] = Math.max(bounds[o + 3], bx);
                                bounds[o + 4] = Math.max(bounds[o + 4], by);
                                bounds[o + 5] = Math.max(bounds[o + 5], bz);
                            }
                        }
                    }
                }
            }
        }
        List<StructureDetector.Hit> inChunk = new ArrayList<>();
        for (int k = 0; k < KINDS.size(); k++) {
            StructureDetector.Kind kind = KINDS.get(k);
            if (kind.matches(count)) {
                inChunk.add(new StructureDetector.Hit(k, chunk.getPos().x, chunk.getPos().z, kind.box(count, bounds)));
            }
        }
        long key = chunk.getPos().toLong();
        if (inChunk.isEmpty()) {
            this.dirty |= this.hits.remove(key) != null;
        } else {
            this.hits.put(key, inChunk);
            this.dirty = true;
        }
    }

    /** Recomputes the seed's structures around you when the seed or dimension changes or you moved 4 chunks. */
    private void updateSeed(ChunkPos center) {
        java.util.OptionalLong seed = this.fromSeed.get() && Modules.seedPredictor != null ? Modules.seedPredictor.seedValue() : java.util.OptionalLong.empty();
        if (seed.isEmpty()) {
            this.seedSpots = List.of();
            this.seedFor = "";
            return;
        }
        String key = seed.getAsLong() + "|" + MC.level.dimension().identifier();
        if (!key.equals(this.seedFor)) {
            this.seedFor = key;
            this.seedStructures = null;
            this.seedSpots = List.of();
            this.seedX = Integer.MIN_VALUE;
            this.seedFailed = false;
        }
        if (this.seedBusy || this.seedFailed || Math.max(Math.abs(center.x - this.seedX), Math.abs(center.z - this.seedZ)) < 4) {
            return;
        }
        this.seedX = center.x;
        this.seedZ = center.z;
        this.seedBusy = true;
        long value = seed.getAsLong();
        var level = MC.level.dimension();
        int radius = (int)Math.min(64.0, (Double)this.range.get() / 16.0 + 1.0);
        int cx = center.x;
        int cz = center.z;
        this.seedThread.execute(() -> {
            try {
                if (this.seedStructures == null) {
                    this.seedStructures = SeedStructures.create(value, level);
                }
                this.seedSpots = this.seedStructures == null ? List.of() : this.seedStructures.around(cx, cz, radius);
            } catch (Throwable e) {
                this.seedFailed = true;
                this.seedSpots = List.of();
                MC.execute(() -> {
                    if (MC.player != null) {
                        MC.player.displayClientMessage(Component.literal("[Structure Detector] " + Lang.f("Could not work out the seed's structures: %s", String.valueOf(e))), false);
                    }
                });
            } finally {
                this.seedBusy = false;
            }
        });
    }

    private static int kindFor(String id) {
        String name = id.startsWith("village_") ? "Village"
            : id.startsWith("ruined_portal") ? "Ruined Portal"
            : id.startsWith("mineshaft") ? "Mineshaft"
            : switch (id) {
                case "trial_chambers" -> "Trial Chamber";
                case "ancient_city" -> "Ancient City";
                case "stronghold" -> "Stronghold";
                case "desert_pyramid" -> "Desert Pyramid";
                case "jungle_pyramid" -> "Jungle Temple";
                case "monument" -> "Ocean Monument";
                case "mansion" -> "Woodland Mansion";
                case "pillager_outpost" -> "Pillager Outpost";
                case "trail_ruins" -> "Trail Ruins";
                case "fortress" -> "Nether Fortress";
                case "bastion_remnant" -> "Bastion Remnant";
                case "end_city" -> "End City";
                default -> null;
            };
        for (int i = 0; name != null && i < KINDS.size(); i++) {
            if (KINDS.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** Joins hits of one kind whose chunks are within its spread of each other into one structure. */
    private void group() {
        this.found.clear();
        Map<Integer, List<StructureDetector.Hit>> byKind = new HashMap<>();
        for (List<StructureDetector.Hit> list : this.hits.values()) {
            for (StructureDetector.Hit h : list) {
                byKind.computeIfAbsent(h.kind(), k -> new ArrayList<>()).add(h);
            }
        }
        for (Map.Entry<Integer, List<StructureDetector.Hit>> e : byKind.entrySet()) {
            List<StructureDetector.Hit> list = e.getValue();
            int spread = KINDS.get(e.getKey()).spread;
            int[] parent = new int[list.size()];
            for (int i = 0; i < parent.length; i++) {
                parent[i] = i;
            }
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    StructureDetector.Hit a = list.get(i);
                    StructureDetector.Hit b = list.get(j);
                    if (Math.max(Math.abs(a.cx() - b.cx()), Math.abs(a.cz() - b.cz())) <= spread) {
                        parent[root(parent, i)] = root(parent, j);
                    }
                }
            }
            Map<Integer, List<StructureDetector.Hit>> groups = new HashMap<>();
            for (int i = 0; i < list.size(); i++) {
                groups.computeIfAbsent(root(parent, i), r -> new ArrayList<>()).add(list.get(i));
            }
            for (List<StructureDetector.Hit> g : groups.values()) {
                AABB box = g.get(0).box();
                Set<Long> chunkKeys = new HashSet<>();
                for (StructureDetector.Hit h : g) {
                    box = box.minmax(h.box());
                    chunkKeys.add(ChunkPos.asLong(h.cx(), h.cz()));
                }
                StructureDetector.Found f = new StructureDetector.Found(e.getKey(), box, chunkKeys);
                this.found.add(f);
                // a structure is new when none of its chunks belonged to one already announced
                Set<Long> seen = this.announced.computeIfAbsent(e.getKey(), k -> new HashSet<>());
                boolean known = false;
                for (long c : chunkKeys) {
                    known |= seen.contains(c);
                }
                seen.addAll(chunkKeys);
                if (!known) {
                    this.fresh.add(f);
                }
            }
        }
    }

    private static int root(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private void rebuildTargets() {
        this.targets.clear();
        double max = (Double)this.range.get();
        Vec3 view = MC.gameRenderer.getMainCamera().position();
        for (StructureDetector.Found f : this.found) {
            StructureDetector.Kind kind = KINDS.get(f.kind());
            if (kind.enabled.get() && f.box().getCenter().distanceToSqr(view) <= max * max) {
                this.targets.add(new EspModule.Target(f.box(), kind.color, f, Lang.t(kind.name)));
            }
        }
        // seed spots, unless the same kind was already seen there
        for (SeedStructures.Spot s : this.seedSpots) {
            int k = kindFor(s.id());
            if (k < 0) {
                continue;
            }
            StructureDetector.Kind kind = KINDS.get(k);
            if (!kind.enabled.get()) {
                continue;
            }
            boolean seen = false;
            for (StructureDetector.Found f : this.found) {
                if (f.kind() == k) {
                    for (long c : f.chunks()) {
                        seen |= Math.max(Math.abs(ChunkPos.getX(c) - s.chunkX()), Math.abs(ChunkPos.getZ(c) - s.chunkZ())) <= kind.spread + 2;
                    }
                }
            }
            int y = SEED_Y.getOrDefault(kind.name, 64);
            AABB box = new AABB(s.chunkX() * 16, y - 4, s.chunkZ() * 16, s.chunkX() * 16 + 16, y + 12, s.chunkZ() * 16 + 16);
            if (!seen && box.getCenter().distanceToSqr(view) <= max * max) {
                this.targets.add(new EspModule.Target(box, kind.color, s, Lang.t(kind.name) + " (" + Lang.t("seed") + ")"));
            }
        }
        this.setCount(this.targets.size());
    }

    private void announce() {
        List<StructureDetector.Found> show = new ArrayList<>();
        for (StructureDetector.Found f : this.fresh) {
            if (KINDS.get(f.kind()).enabled.get()) {
                show.add(f);
            }
        }
        this.fresh.clear();
        if (show.isEmpty() || !this.alerts.get() || MC.player == null) {
            return;
        }
        StructureDetector.Found first = show.get(0);
        StructureDetector.Kind kind = KINDS.get(first.kind());
        Vec3 c = first.box().getCenter();
        String text = Lang.f("%s found at %d %d %d", Lang.t(kind.name), (int)Math.floor(c.x), (int)Math.floor(c.y), (int)Math.floor(c.z));
        if (show.size() > 1) {
            text = Lang.f("%s (+%d more)", text, show.size() - 1);
        }
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Structure Detector", text, kind.color);
        } else {
            MC.player.displayClientMessage(Component.literal("[Structure Detector] " + text), false);
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !this.targets.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();
            Vec3 view = MC.gameRenderer.getMainCamera().position();
            List<EspModule.Target> nearest = new ArrayList<>(this.targets);
            nearest.sort(Comparator.comparingDouble(t -> t.box().getCenter().distanceToSqr(view)));
            for (EspModule.Target t : nearest.subList(0, Math.min(16, nearest.size()))) {
                Vec3 c = t.box().getCenter();
                String text = t.label() + " · " + Math.round(Math.sqrt(c.distanceToSqr(me))) + "m";
                LeakFinder.drawTag(g, new Vec3(c.x, t.box().maxY + 0.6, c.z), text, t.color());
            }
        }
    }
}
