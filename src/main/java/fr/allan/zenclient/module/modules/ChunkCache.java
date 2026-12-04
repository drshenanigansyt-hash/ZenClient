package fr.allan.zenclient.module.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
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
 * Keeps every "notable" block of every chunk the server streams to the client (chests, shulkers, spawners, ores,
 * valuable blocks, base markers), saved per server. Flying a 2b2t / 6b6t highway with this on builds a lasting map of
 * the bases and stashes you passed, marked even after their chunks unload. This is the honest way to "keep more than
 * the game shows": the server will not send more than it does, but nothing it sends has to be thrown away when a chunk
 * leaves render distance. Reveal Probe only keeps what the server *reveals* from filler; this keeps everything notable
 * it ever sent.
 */
public class ChunkCache extends EspModule {
    // Blocks that are faked by anti-xray / appear everywhere naturally: never a sign of a base on their own
    private static final Set<Block> FILLERS = Set.of(
        Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.GRANITE, Blocks.DIORITE,
        Blocks.ANDESITE, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.DIRT, Blocks.GRAVEL, Blocks.SAND, Blocks.WATER, Blocks.LAVA,
        Blocks.BEDROCK, Blocks.CALCITE, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK
    );
    private static final Set<String> VALUABLE = Set.of(
        "diamond_block", "emerald_block", "gold_block", "iron_block", "netherite_block", "budding_amethyst", "beacon",
        "respawn_anchor", "lodestone", "enchanting_table", "conduit", "end_portal_frame", "spawner", "trial_spawner", "vault"
    );
    private static final int MAX_MEMORY = 150000;
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Mark remembered blocks up to this far from the camera (blocks), so Freecam shows what you flew past", 256.0, 32.0, 2048.0).curved(2.0)
    );
    private final Setting.Bool showLoaded = this.add(
        new Setting.Bool("Show loaded too", "Also mark remembered blocks in chunks the game has loaded right now, not only the unloaded ones", false)
    );
    private final Setting.Bool storageOnly = this.add(
        new Setting.Bool("Storage only", "Remember only block entities (chests, shulkers, spawners, furnaces...), not ores and mineral blocks", false)
    );
    private final Setting.Number maxShown = this.add(
        new Setting.Number("Max marks", "Most blocks marked at once, the nearest ones", 4000.0, 200.0, 40000.0).curved(2.0)
    );
    private final Setting.Action report = this.add(new Setting.Action("Report", "Tell in chat how much is remembered on this server", this::report));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear the remembered blocks of this server", this::forgetAll));

    private final Map<String, ChunkCache.Memory> memory = new LinkedHashMap<>();
    private final Map<String, List<ChunkCache.Memory>> byChunk = new HashMap<>();
    // Per dimension, one colour per chunk (the best find in it) for the Explored Map's base-marker layer
    private final Map<String, Long2IntOpenHashMap> mapColors = new HashMap<>();
    private final Map<String, Long2IntOpenHashMap> mapRanks = new HashMap<>();
    private final ArrayDeque<Long> pendingChunks = new ArrayDeque<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String loadedWorld = "";
    private boolean dirty;
    private long ticks;
    private int capturedThisSession;

    public ChunkCache() {
        super("Chunk Memory", "Remembers every chest, shulker, spawner, ore and base marker from every chunk the server streams, saved per server, and marks them even after the chunk unloads.");
    }

    private static final class Memory {
        final String dimension;
        final BlockPos pos;
        final Block block;

        Memory(String dimension, BlockPos pos, Block block) {
            this.dimension = dimension;
            this.pos = pos;
            this.block = block;
        }
    }

    private static String path(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    private static boolean ore(BlockState state) {
        String p = path(state.getBlock());
        return p.endsWith("_ore") || p.equals("ancient_debris");
    }

    private boolean notable(BlockState state) {
        if (state.isAir() || FILLERS.contains(state.getBlock())) {
            return false;
        }
        if (state.hasBlockEntity()) {
            return true;
        }
        if (this.storageOnly.get()) {
            return false;
        }
        String p = path(state.getBlock());
        return ore(state) || VALUABLE.contains(p) || p.startsWith("raw_") && p.endsWith("_block");
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    private static String chunkKey(String dimension, int cx, int cz) {
        return dimension + "|" + cx + "|" + cz;
    }

    private Path file() {
        return Config.directory().resolve("chunkcache").resolve(this.loadedWorld + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            if (this.dirty) {
                this.save();
            }

            this.loadedWorld = key;
            this.memory.clear();
            this.byChunk.clear();
            this.mapColors.clear();
            this.mapRanks.clear();
            this.pendingChunks.clear();
            this.targets.clear();
            this.dirty = false;
            Path f = this.file();
            if (Files.exists(f)) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        Identifier id = Identifier.tryParse(o.get("b").getAsString());
                        if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                            this.put(o.get("d").getAsString(), BlockPos.of(o.get("p").getAsLong()), BuiltInRegistries.BLOCK.getValue(id), false);
                        }
                    }
                } catch (RuntimeException | IOException var6) {
                    this.memory.clear();
                    this.byChunk.clear();
                }
            }
        }
    }

    private void save() {
        if (!this.loadedWorld.isEmpty()) {
            JsonArray array = new JsonArray();

            for (ChunkCache.Memory m : this.memory.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("d", m.dimension);
                o.addProperty("p", m.pos.asLong());
                o.addProperty("b", BuiltInRegistries.BLOCK.getKey(m.block).toString());
                array.add(o);
            }

            try {
                Files.createDirectories(this.file().getParent());
                Files.writeString(this.file(), array.toString());
            } catch (IOException var4) {
            }

            this.dirty = false;
        }
    }

    private void put(String dimension, BlockPos pos, Block block, boolean fresh) {
        String k = dimension + "|" + pos.asLong();
        ChunkCache.Memory old = this.memory.get(k);
        if (old == null || old.block != block) {
            if (old != null) {
                List<ChunkCache.Memory> list = this.byChunk.get(chunkKey(dimension, pos.getX() >> 4, pos.getZ() >> 4));
                if (list != null) {
                    list.remove(old);
                }
            } else {
                while (this.memory.size() >= MAX_MEMORY) {
                    this.evictEldest();
                }
            }

            ChunkCache.Memory m = new ChunkCache.Memory(dimension, pos, block);
            this.memory.put(k, m);
            this.byChunk.computeIfAbsent(chunkKey(dimension, pos.getX() >> 4, pos.getZ() >> 4), c -> new ArrayList<>()).add(m);
            this.dirty = true;
            this.mark(dimension, pos.getX() >> 4, pos.getZ() >> 4, block);
            if (fresh) {
                this.capturedThisSession++;
            }
        }
    }

    // Keep the highest-ranked find per chunk, for the map's base-marker dots
    private void mark(String dimension, int cx, int cz, Block block) {
        long key = ChunkPos.asLong(cx, cz);
        Long2IntOpenHashMap ranks = this.mapRanks.computeIfAbsent(dimension, d -> defaultMap());
        int r = rank(block);
        if (r > ranks.get(key)) {
            ranks.put(key, r);
            this.mapColors.computeIfAbsent(dimension, d -> defaultMap()).put(key, colorOf(block));
        }
    }

    private static Long2IntOpenHashMap defaultMap() {
        Long2IntOpenHashMap m = new Long2IntOpenHashMap();
        m.defaultReturnValue(0);
        return m;
    }

    private static int rank(Block block) {
        String p = path(block);
        if (p.contains("shulker_box")) {
            return 5;
        } else if (p.contains("chest") || p.equals("barrel")) {
            return 4;
        } else if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
            return 3;
        } else {
            return block.defaultBlockState().hasBlockEntity() ? 2 : 1;
        }
    }

    /** One colour per chunk (ARGB) that has a remembered find in this dimension, for the Explored Map overlay. */
    public Long2IntMap mapMarkers(String dimension) {
        this.ensureLoaded();
        return this.mapColors.getOrDefault(dimension, defaultMap());
    }

    // LinkedHashMap keeps insertion order, so the first entry is the oldest remembered block
    private void evictEldest() {
        Iterator<ChunkCache.Memory> it = this.memory.values().iterator();
        if (it.hasNext()) {
            ChunkCache.Memory m = it.next();
            it.remove();
            List<ChunkCache.Memory> list = this.byChunk.get(chunkKey(m.dimension, m.pos.getX() >> 4, m.pos.getZ() >> 4));
            if (list != null) {
                list.remove(m);
            }
        }
    }

    private void forgetAll() {
        this.ensureLoaded();
        this.memory.clear();
        this.byChunk.clear();
        this.mapColors.clear();
        this.mapRanks.clear();
        this.targets.clear();
        this.dirty = true;
        this.save();
    }

    public void onChunkLoad(LevelChunk chunk) {
        if (this.isActive()) {
            this.pendingChunks.add(chunk.getPos().toLong());
        }
    }

    private void scanChunk(LevelChunk chunk) {
        String dim = this.dimension();
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (!section.hasOnlyAir() && section.maybeHas(this::notable)) {
                int baseY = SectionPos.sectionToBlockCoord(MC.level.getSectionYFromSectionIndex(i));

                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            BlockState s = section.getBlockState(x, y, z);
                            if (this.notable(s)) {
                                this.put(dim, new BlockPos(baseX + x, baseY + y, baseZ + z), s.getBlock(), true);
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public void onDisable() {
        if (this.dirty) {
            this.save();
        }

        this.pendingChunks.clear();
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            this.ticks++;
            long deadline = System.nanoTime() + 1000000L;
            int done = 0;

            while (!this.pendingChunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
                long pos = this.pendingChunks.poll();
                LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
                if (chunk != null) {
                    this.scanChunk(chunk);
                    done++;
                }
            }

            if (this.ticks % 10L == 0L) {
                this.rebuildTargets();
            }

            if (this.ticks % 200L == 0L && this.dirty) {
                this.save();
            }
        } else if (this.dirty) {
            this.save();
        }
    }

    private void rebuildTargets() {
        this.targets.clear();
        String dim = this.dimension();
        double max = this.range.get();
        int cap = ((Double)this.maxShown.get()).intValue();
        // From the camera, not the body, so a Freecam flight shows what was remembered along the way
        Vec3 me = MC.gameRenderer.getMainCamera().position();
        boolean all = this.showLoaded.get();

        for (ChunkCache.Memory m : this.memory.values()) {
            if (this.targets.size() >= cap) {
                break;
            }
            if (m.dimension.equals(dim) && Vec3.atCenterOf(m.pos).distanceToSqr(me) <= max * max) {
                boolean loaded = MC.level.getChunkSource().getChunk(m.pos.getX() >> 4, m.pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
                if (all || !loaded) {
                    this.targets.add(new EspModule.Target(new AABB(m.pos).inflate(0.03), colorOf(m.block), m, m.block.getName().getString()));
                }
            }
        }

        this.setCount(this.targets.size());
    }

    private static int colorOf(Block block) {
        String p = path(block);
        if (p.contains("shulker_box")) {
            return 0xFFC080FF;
        } else if (p.equals("ender_chest")) {
            return 0xFF40FFB0;
        } else if (p.contains("chest") || p.equals("barrel")) {
            return 0xFFFFA040;
        } else if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
            return 0xFFB86BFF;
        } else if (p.contains("diamond")) {
            return 0xFF4AEAFF;
        } else if (p.contains("emerald")) {
            return 0xFF4AFF7A;
        } else if (p.contains("gold")) {
            return 0xFFFFD24A;
        } else if (p.contains("debris") || p.contains("netherite")) {
            return 0xFFB06A4A;
        } else {
            return block.defaultBlockState().hasBlockEntity() ? 0xFFFF9A3C : 0xFFE0E0E0;
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    private void report() {
        if (MC.player != null) {
            this.ensureLoaded();
            MC.player.displayClientMessage(
                Component.literal(Lang.f("[Chunk Memory] %d blocks remembered on this server (%d captured this session).", this.memory.size(), this.capturedThisSession)),
                false
            );
        }
    }
}
