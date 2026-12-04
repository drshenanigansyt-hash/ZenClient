package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.render.GhostBlocks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Saved copies of the blocks around each stash, so a stash can be looked at later from anywhere. */
final class StashSnapshots {
    private static final int MAX_VOLUME = 160000;
    private static final int MAX_LOADED = 8;
    private static final Set<String> NATURAL = Set.of(
        "stone", "deepslate", "tuff", "granite", "diorite", "andesite", "calcite", "dirt", "coarse_dirt", "rooted_dirt", "grass_block", "podzol",
        "mycelium", "gravel", "sand", "red_sand", "sandstone", "red_sandstone", "clay", "netherrack", "basalt", "smooth_basalt", "blackstone",
        "soul_sand", "soul_soil", "end_stone", "water", "lava", "bedrock", "dripstone_block", "pointed_dripstone", "snow_block", "magma_block",
        "moss_block", "terracotta", "packed_ice", "ice", "powder_snow"
    );
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ZenClient Stash Snapshots");
        t.setDaemon(true);
        return t;
    });
    private final Set<String> onDisk = ConcurrentHashMap.newKeySet();
    private final Map<String, StashSnapshots.Snapshot> loaded = new ConcurrentHashMap<>();
    private final Set<String> loading = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> used = new ConcurrentHashMap<>();
    private String world = "";

    static final class Snapshot {
        final int x0;
        final int y0;
        final int z0;
        final int sx;
        final int sy;
        final int sz;
        final long time;
        final BlockState[] palette;
        // 0 is air, otherwise palette index + 1, laid out x fastest, then z, then y
        final int[] grid;
        List<GhostBlocks.Entry> entries;
        List<AABB> storage;
        List<Integer> storageColors;
        boolean builtHidingNatural;

        Snapshot(int x0, int y0, int z0, int sx, int sy, int sz, long time, BlockState[] palette, int[] grid) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.time = time;
            this.palette = palette;
            this.grid = grid;
        }

        BlockState at(int x, int y, int z) {
            int lx = x - this.x0;
            int ly = y - this.y0;
            int lz = z - this.z0;
            if (lx < 0 || ly < 0 || lz < 0 || lx >= this.sx || ly >= this.sy || lz >= this.sz) {
                return null;
            }

            int v = this.grid[(ly * this.sz + lz) * this.sx + lx];
            return v == 0 ? null : this.palette[v - 1];
        }

        Vec3 centre() {
            return new Vec3(this.x0 + this.sx / 2.0, this.y0 + this.sy / 2.0, this.z0 + this.sz / 2.0);
        }
    }

    private static String fileName(String key) {
        return key.replaceAll("[^A-Za-z0-9._-]", "_") + ".nbt";
    }

    private Path dir() {
        return Config.directory().resolve("stashes").resolve("snapshots").resolve(this.world);
    }

    void useWorld(String world) {
        if (!world.equals(this.world)) {
            this.world = world;
            this.onDisk.clear();
            this.loaded.clear();
            this.loading.clear();
            this.used.clear();
            Path dir = this.dir();
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.list(dir)) {
                    files.forEach(f -> this.onDisk.add(f.getFileName().toString()));
                } catch (IOException var8) {
                }
            }
        }
    }

    boolean has(String key) {
        return this.onDisk.contains(fileName(key));
    }

    /** Copies the blocks around the storage box out of the loaded world and writes them in the background. */
    void capture(String key, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int margin) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            int m = margin;
            int x0;
            int y0;
            int z0;
            int sx;
            int sy;
            int sz;

            while (true) {
                x0 = minX - m;
                z0 = minZ - m;
                y0 = Math.max(level.getMinY(), minY - m);
                sx = maxX + m - x0 + 1;
                sz = maxZ + m - z0 + 1;
                sy = Math.min(level.getMaxY(), maxY + m) - y0 + 1;
                if ((long)sx * sy * sz <= MAX_VOLUME || m <= 2) {
                    break;
                }

                m = Math.max(2, m / 2);
            }

            if ((long)sx * sy * sz > MAX_VOLUME) {
                // Storage spread over a very tall column: keep a slice around its middle
                int keep = Math.max(1, MAX_VOLUME / (sx * sz));
                y0 = (minY + maxY) / 2 - keep / 2;
                sy = keep;
            }

            Map<BlockState, Integer> ids = new LinkedHashMap<>();
            int[] grid = new int[sx * sy * sz];
            MutableBlockPos p = new MutableBlockPos();
            int i = 0;

            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    for (int x = 0; x < sx; x++) {
                        BlockState state = level.getBlockState(p.set(x0 + x, y0 + y, z0 + z));
                        if (!state.isAir()) {
                            grid[i] = ids.computeIfAbsent(state, s -> ids.size() + 1);
                        }

                        i++;
                    }
                }
            }

            BlockState[] palette = ids.keySet().toArray(new BlockState[0]);
            StashSnapshots.Snapshot snap = new StashSnapshots.Snapshot(x0, y0, z0, sx, sy, sz, System.currentTimeMillis(), palette, grid);
            this.loaded.put(key, snap);
            this.trim(key);
            String name = fileName(key);
            this.onDisk.add(name);
            Path file = this.dir().resolve(name);
            this.io.execute(() -> write(file, snap));
        }
    }

    private static void write(Path file, StashSnapshots.Snapshot s) {
        CompoundTag root = new CompoundTag();
        root.putInt("v", 1);
        root.putInt("x0", s.x0);
        root.putInt("y0", s.y0);
        root.putInt("z0", s.z0);
        root.putInt("sx", s.sx);
        root.putInt("sy", s.sy);
        root.putInt("sz", s.sz);
        root.putLong("time", s.time);
        ListTag palette = new ListTag();

        for (BlockState state : s.palette) {
            palette.add(NbtUtils.writeBlockState(state));
        }

        root.put("palette", palette);
        root.putIntArray("grid", s.grid);

        try {
            Files.createDirectories(file.getParent());
            NbtIo.writeCompressed(root, file);
        } catch (IOException var5) {
        }
    }

    private static StashSnapshots.Snapshot read(Path file) throws IOException {
        CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        ListTag list = root.getListOrEmpty("palette");
        BlockState[] palette = new BlockState[list.size()];

        for (int i = 0; i < palette.length; i++) {
            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, list.getCompound(i).orElseGet(CompoundTag::new));
        }

        int sx = root.getIntOr("sx", 0);
        int sy = root.getIntOr("sy", 0);
        int sz = root.getIntOr("sz", 0);
        int[] grid = root.getIntArray("grid").orElse(new int[0]);
        if (grid.length != sx * sy * sz) {
            throw new IOException("bad snapshot size");
        }

        return new StashSnapshots.Snapshot(
            root.getIntOr("x0", 0), root.getIntOr("y0", 0), root.getIntOr("z0", 0), sx, sy, sz, root.getLongOr("time", 0L), palette, grid
        );
    }

    /** The snapshot if it is in memory; otherwise starts reading it and returns null until it is ready. */
    StashSnapshots.Snapshot get(String key) {
        StashSnapshots.Snapshot s = this.loaded.get(key);
        if (s == null && this.has(key) && this.loading.add(key)) {
            Path file = this.dir().resolve(fileName(key));
            String world = this.world;
            this.io.execute(() -> {
                try {
                    StashSnapshots.Snapshot read = read(file);
                    if (world.equals(this.world)) {
                        this.loaded.put(key, read);
                    }
                } catch (IOException | RuntimeException var5) {
                    this.onDisk.remove(fileName(key));
                }
            });
        }

        if (s != null) {
            this.trim(key);
        }

        return s;
    }

    // Drops the snapshots used longest ago, so the ones on screen stay in memory
    private void trim(String keep) {
        this.used.put(keep, System.currentTimeMillis());

        while (this.loaded.size() > MAX_LOADED) {
            String oldest = null;
            long time = Long.MAX_VALUE;

            for (String k : this.loaded.keySet()) {
                long t = this.used.getOrDefault(k, 0L);
                if (!k.equals(keep) && t < time) {
                    time = t;
                    oldest = k;
                }
            }

            if (oldest == null) {
                break;
            }

            this.loaded.remove(oldest);
            this.loading.remove(oldest);
            this.used.remove(oldest);
        }
    }

    void delete(String key) {
        this.loaded.remove(key);
        this.loading.remove(key);
        String name = fileName(key);
        if (this.onDisk.remove(name)) {
            Path file = this.dir().resolve(name);
            this.io.execute(() -> {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException var2) {
                }
            });
        }
    }

    static boolean natural(BlockState state) {
        String p = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return NATURAL.contains(p) || p.endsWith("_ore");
    }

    private static int storageColor(BlockState state) {
        String p = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (p.contains("shulker_box")) {
            return 0xFFC080FF;
        } else if (p.equals("ender_chest")) {
            return 0xFF40FFB0;
        } else {
            return p.contains("chest") ? 0xFFFFA040 : 0;
        }
    }

    /** Ghost models for the blocks drawn as plain models, and boxes for chests and shulker boxes (they have no block model to copy). */
    static void build(StashSnapshots.Snapshot s, boolean hideNatural, Map<BlockState, GhostBlocks.Mesh> meshes) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            if (s.entries == null || s.builtHidingNatural != hideNatural) {
                List<GhostBlocks.Entry> entries = new ArrayList<>();
                List<AABB> storage = new ArrayList<>();
                List<Integer> colors = new ArrayList<>();
                Map<BlockState, Boolean> hidden = new HashMap<>();

                for (int y = 0; y < s.sy; y++) {
                    for (int z = 0; z < s.sz; z++) {
                        for (int x = 0; x < s.sx; x++) {
                            int v = s.grid[(y * s.sz + z) * s.sx + x];
                            if (v != 0) {
                                BlockState state = s.palette[v - 1];
                                if (!hidden.computeIfAbsent(state, st -> hideNatural && natural(st))) {
                                    int wx = s.x0 + x;
                                    int wy = s.y0 + y;
                                    int wz = s.z0 + z;
                                    if (state.getRenderShape() != RenderShape.MODEL) {
                                        int color = state.hasBlockEntity() ? storageColor(state) : 0;
                                        if (color != 0) {
                                            storage.add(new AABB(wx + 0.0625, wy, wz + 0.0625, wx + 0.9375, wy + 0.875, wz + 0.9375));
                                            colors.add(color);
                                        }
                                    } else {
                                        GhostBlocks.Mesh mesh = meshes.computeIfAbsent(state, st -> GhostBlocks.mesh(st, level));
                                        if (!mesh.isEmpty()) {
                                            int sides = 0;

                                            for (Direction d : Direction.values()) {
                                                BlockState n = s.at(wx + d.getStepX(), wy + d.getStepY(), wz + d.getStepZ());
                                                if (n == null || hidden.computeIfAbsent(n, st -> hideNatural && natural(st)) || !n.isSolidRender()) {
                                                    sides |= 1 << d.ordinal();
                                                }
                                            }

                                            if (sides != 0 || !state.isSolidRender()) {
                                                entries.add(new GhostBlocks.Entry(wx, wy, wz, mesh, sides));
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                s.entries = entries;
                s.storage = storage;
                s.storageColors = colors;
                s.builtHidingNatural = hideNatural;
            }
        }
    }
}
