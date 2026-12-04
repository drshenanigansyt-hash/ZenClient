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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class RevealProbe extends EspModule {
    private static final Set<Block> FILLERS = Set.of(
        Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE,
        Blocks.BASALT, Blocks.BLACKSTONE
    );
    private static final Set<String> VALUABLE = Set.of("diamond_block", "emerald_block", "gold_block", "iron_block", "netherite_block", "budding_amethyst");
    private static final int MAX_MEMORY = 50000;
    private final Setting.Bool remember = this.add(
        new Setting.Bool("Remember", "Keep every valuable block the server reveals (ores, storage, spawners), saved per server, and mark it when it is hidden again", true)
    );
    private final Setting.Bool showAll = this.add(
        new Setting.Bool("Show all remembered", "Also mark remembered blocks the game shows right now, not only hidden or unloaded ones", false)
    );
    private final Setting.Number range = this.add(new Setting.Number("Range", "Mark remembered blocks up to this far from the camera (blocks), so Freecam shows them anywhere", 96.0, 16.0, 1024.0).curved(2.0));
    private final Setting.Bool decoys = this.add(
        new Setting.Bool("Spot decoy ores", "Watch loaded chunks for ores the world never makes (wrong height, far too many): a sign the server sends fake ones", true)
    );
    private final Setting.Action report = this.add(new Setting.Action("Report", "Tell in chat how this server hides and reveals blocks, from what was seen so far", this::report));
    private final Setting.Action resetStats = this.add(new Setting.Action("Reset report", "Start the report over", this::resetStats));
    private final Setting.Action forget = this.add(new Setting.Action("Forget all", "Clear the remembered blocks of this server", this::forgetAll));
    private final Map<String, RevealProbe.Memory> memory = new LinkedHashMap<>();
    private final Map<String, List<RevealProbe.Memory>> byChunk = new HashMap<>();
    private final ArrayDeque<long[]> own = new ArrayDeque<>();
    private final ArrayDeque<Long> pendingChunks = new ArrayDeque<>();
    private final List<Float> nearDistances = new ArrayList<>();
    private final Map<String, Integer> decoyKinds = new LinkedHashMap<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private int reveals;
    private int fromMining;
    private int fromNear;
    private int withSight;
    private int exposed;
    private int decoyCorrections;
    private int rehidden;
    private int decoyHeight;
    private int crowdedSections;
    private int sectionsChecked;
    private String loadedWorld = "";
    private boolean dirty;
    private long ticks;

    public RevealProbe() {
        super("Reveal Probe", "Learns how the server hides blocks: when it shows the real ones, whether it sends decoy ores, and remembers every valuable block it reveals.");
    }

    private static final class Memory {
        final String dimension;
        final BlockPos pos;
        final Block block;
        boolean counted;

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

    private static boolean valuable(BlockState state) {
        String p = path(state.getBlock());
        return ore(state) || state.hasBlockEntity() || VALUABLE.contains(p) || p.startsWith("raw_") && p.endsWith("_block");
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    private static String chunkKey(String dimension, int cx, int cz) {
        return dimension + "|" + cx + "|" + cz;
    }

    private Path file() {
        return Config.directory().resolve("reveals").resolve(this.loadedWorld + ".json");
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
            this.dirty = false;
            Path f = this.file();
            if (Files.exists(f)) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        Identifier id = Identifier.tryParse(o.get("b").getAsString());
                        if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                            this.put(o.get("d").getAsString(), BlockPos.of(o.get("p").getAsLong()), BuiltInRegistries.BLOCK.getValue(id));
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

            for (RevealProbe.Memory m : this.memory.values()) {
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

    private void put(String dimension, BlockPos pos, Block block) {
        String k = dimension + "|" + pos.asLong();
        RevealProbe.Memory old = this.memory.get(k);
        if (old == null || old.block != block) {
            if (old != null) {
                this.byChunk.get(chunkKey(dimension, pos.getX() >> 4, pos.getZ() >> 4)).remove(old);
            } else if (this.memory.size() >= MAX_MEMORY) {
                return;
            }

            RevealProbe.Memory m = new RevealProbe.Memory(dimension, pos, block);
            this.memory.put(k, m);
            this.byChunk.computeIfAbsent(chunkKey(dimension, pos.getX() >> 4, pos.getZ() >> 4), c -> new ArrayList<>()).add(m);
            this.dirty = true;
        }
    }

    private void forgetAll() {
        this.ensureLoaded();
        this.memory.clear();
        this.byChunk.clear();
        this.targets.clear();
        this.dirty = true;
        this.save();
    }

    private void resetStats() {
        this.reveals = this.fromMining = this.fromNear = this.withSight = this.exposed = 0;
        this.decoyCorrections = this.rehidden = this.decoyHeight = this.crowdedSections = this.sectionsChecked = 0;
        this.nearDistances.clear();
        this.decoyKinds.clear();
    }

    public void onOwnChange(BlockPos pos) {
        if (this.isActive()) {
            this.own.add(new long[]{pos.asLong(), System.currentTimeMillis()});
        }
    }

    private boolean nearOwnChange(BlockPos pos, long now) {
        while (!this.own.isEmpty() && now - this.own.peekFirst()[1] > 3000L) {
            this.own.pollFirst();
        }

        for (long[] o : this.own) {
            BlockPos p = BlockPos.of(o[0]);
            if (Math.abs(p.getX() - pos.getX()) <= 3 && Math.abs(p.getY() - pos.getY()) <= 3 && Math.abs(p.getZ() - pos.getZ()) <= 3) {
                return true;
            }
        }

        return false;
    }

    // Called before the client applies a block update, so `old` is what the server first sent
    public void onBlockChange(BlockPos pos, BlockState old, BlockState neu) {
        if (this.isActive() && MC.player != null && MC.level != null && old != neu) {
            if (!old.isAir() && !neu.isAir() && old.getBlock() != neu.getBlock() && old.getFluidState().isEmpty() && neu.getFluidState().isEmpty()) {
                boolean fromFiller = FILLERS.contains(old.getBlock());
                boolean decoy = ore(old) && FILLERS.contains(neu.getBlock());
                if (fromFiller || decoy) {
                    this.ensureLoaded();
                    this.reveals++;
                    if (decoy) {
                        this.decoyCorrections++;
                    }

                    if (this.nearOwnChange(pos, System.currentTimeMillis())) {
                        this.fromMining++;
                    } else {
                        this.fromNear++;
                        Vec3 eye = MC.player.getEyePosition();
                        Vec3 centre = Vec3.atCenterOf(pos);
                        if (this.nearDistances.size() < 5000) {
                            this.nearDistances.add((float)eye.distanceTo(centre));
                        }

                        BlockHitResult hit = MC.level.clip(new ClipContext(eye, centre, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, MC.player));
                        if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)) {
                            this.withSight++;
                        }
                    }

                    if (this.touchesAir(pos)) {
                        this.exposed++;
                    }

                    if (fromFiller && valuable(neu) && this.remember.get()) {
                        this.put(this.dimension(), pos.immutable(), neu.getBlock());
                    }
                }
            }
        }
    }

    private boolean touchesAir(BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (!MC.level.getBlockState(pos.relative(d)).isSolidRender()) {
                return true;
            }
        }

        return false;
    }

    public void onChunkLoad(LevelChunk chunk) {
        if (this.isActive()) {
            this.pendingChunks.add(chunk.getPos().toLong());
        }
    }

    private void checkChunk(LevelChunk chunk) {
        ChunkPos cp = chunk.getPos();
        String dim = this.dimension();
        List<RevealProbe.Memory> remembered = this.byChunk.get(chunkKey(dim, cp.x, cp.z));
        if (remembered != null) {
            for (RevealProbe.Memory m : remembered) {
                if (!m.counted && chunk.getBlockState(m.pos).getBlock() != m.block) {
                    m.counted = true;
                    this.rehidden++;
                }
            }
        }

        if (this.decoys.get()) {
            boolean overworld = MC.level.dimension() == Level.OVERWORLD;
            LevelChunkSection[] sections = chunk.getSections();

            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection section = sections[i];
                if (!section.hasOnlyAir() && section.maybeHas(RevealProbe::ore)) {
                    int baseY = SectionPos.sectionToBlockCoord(MC.level.getSectionYFromSectionIndex(i));
                    int ores = 0;
                    int solid = 0;

                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                BlockState s = section.getBlockState(x, y, z);
                                if (!s.isAir()) {
                                    solid++;
                                    if (ore(s)) {
                                        ores++;
                                        String p = path(s.getBlock());
                                        int wy = baseY + y;
                                        boolean impossible = p.contains("diamond") && wy > 16
                                            || p.startsWith("deepslate_") && wy > 8
                                            || overworld && (p.startsWith("nether_") || p.equals("ancient_debris"));
                                        if (impossible) {
                                            this.decoyHeight++;
                                            this.decoyKinds.merge(s.getBlock().getName().getString(), 1, Integer::sum);
                                        }
                                    }
                                }
                            }
                        }
                    }

                    this.sectionsChecked++;
                    // Real ore is a few percent of the rock at most; decoy engines fill hidden rock with it
                    if (ores >= 300 && ores >= solid * 0.15) {
                        this.crowdedSections++;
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
        this.own.clear();
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            this.ticks++;
            long deadline = System.nanoTime() + 500000L;
            int done = 0;

            while (!this.pendingChunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
                long pos = this.pendingChunks.poll();
                LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
                if (chunk != null) {
                    this.checkChunk(chunk);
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
        // From the camera, not the body, so a Freecam flight shows what was remembered along the way
        Vec3 me = MC.gameRenderer.getMainCamera().position();
        int shown = 0;

        for (RevealProbe.Memory m : this.memory.values()) {
            if (m.dimension.equals(dim) && Vec3.atCenterOf(m.pos).distanceToSqr(me) <= max * max) {
                boolean loaded = MC.level.getChunkSource().getChunk(m.pos.getX() >> 4, m.pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
                if (this.showAll.get() || !loaded || MC.level.getBlockState(m.pos).getBlock() != m.block) {
                    this.targets.add(new EspModule.Target(new AABB(m.pos).inflate(0.03), colorOf(m.block), m, m.block.getName().getString()));
                    shown++;
                }
            }
        }

        this.setCount(shown);
    }

    private static int colorOf(Block block) {
        String p = path(block);
        if (p.contains("diamond")) {
            return 0xFF4AEAFF;
        } else if (p.contains("emerald")) {
            return 0xFF4AFF7A;
        } else if (p.contains("gold")) {
            return 0xFFFFD24A;
        } else if (p.contains("debris") || p.contains("netherite")) {
            return 0xFFB06A4A;
        } else if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
            return 0xFFB86BFF;
        } else {
            return block.defaultBlockState().hasBlockEntity() ? 0xFFFF9A3C : 0xFFE0E0E0;
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && !this.targets.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.gameRenderer.getMainCamera().position();
            List<EspModule.Target> nearest = new ArrayList<>(this.targets);
            nearest.sort(Comparator.comparingDouble(t -> t.box().getCenter().distanceToSqr(me)));

            for (EspModule.Target t : nearest.subList(0, Math.min(16, nearest.size()))) {
                LeakFinder.drawTag(g, new Vec3(t.box().getCenter().x, t.box().maxY + 0.3, t.box().getCenter().z), t.label(), t.color());
            }
        }
    }

    private void report() {
        if (MC.player != null) {
            this.ensureLoaded();
            List<String> lines = new ArrayList<>();
            lines.add(Lang.f("Reveals seen: %d (%d around blocks you broke or placed, %d from coming closer)", this.reveals, this.fromMining, this.fromNear));
            if (this.fromNear > 0) {
                List<Float> sorted = new ArrayList<>(this.nearDistances);
                Collections.sort(sorted);
                float typical = sorted.get(sorted.size() / 2);
                float far = sorted.get(Math.min(sorted.size() - 1, (int)(sorted.size() * 0.9)));
                int sight = Math.round(100.0F * this.withSight / this.fromNear);
                lines.add(Lang.f("Coming closer: blocks showed at about %d blocks, up to %d; %d%% were in your line of sight", Math.round(typical), Math.round(far), sight));
                if (sight >= 75) {
                    lines.add(Lang.f("It reveals what you can see: blocks show once you have a clear line of sight, up to about %d blocks.", Math.round(far)));
                } else {
                    lines.add(Lang.f("It reveals everything within about %d blocks, seen or not: passing that close to a spot is enough.", Math.round(far)));
                }
            } else if (this.fromMining > 0) {
                lines.add(Lang.t("It only reveals the blocks around the ones you break or place."));
            } else {
                lines.add(Lang.t("Nothing revealed yet: go underground near hidden blocks (or mine a little) with this module on, then ask again."));
            }

            if (this.reveals > 0) {
                lines.add(Lang.f("%d%% of revealed blocks touched air", Math.round(100.0F * this.exposed / this.reveals)));
            }

            if (this.decoyHeight + this.crowdedSections > 0) {
                List<String> kinds = new ArrayList<>();
                this.decoyKinds.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(3).forEach(e -> kinds.add(e.getKey()));
                lines.add(
                    Lang.f(
                        "Decoy ores: %d ores where the world never makes them (%s) and %d sections packed with ores. Only trust ores that touch air or were revealed.",
                        this.decoyHeight,
                        kinds.isEmpty() ? "-" : String.join(", ", kinds),
                        this.crowdedSections
                    )
                );
            } else if (this.sectionsChecked > 0) {
                lines.add(Lang.f("No decoy ores in %d sections with ores: hidden blocks come as plain stone.", this.sectionsChecked));
            }

            if (this.decoyCorrections > 0) {
                lines.add(Lang.f("%d decoy ores turned into stone when the server revealed them.", this.decoyCorrections));
            }

            if (this.rehidden > 0) {
                lines.add(Lang.f("%d remembered blocks were hidden again after their chunk reloaded (still marked from memory).", this.rehidden));
            }

            lines.add(Lang.f("Remembered: %d valuable blocks on this server.", this.memory.size()));

            for (String line : lines) {
                MC.player.displayClientMessage(Component.literal("[Reveal Probe] " + line), false);
            }
        }
    }
}
