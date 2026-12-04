package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.MapColor.Brightness;

public class ExploredMap extends Module {
    public static final int SAMPLES = 4;
    private static final long SAVE_EVERY_MS = 60000L;
    private final Long2ObjectOpenHashMap<int[]> chunks = new Long2ObjectOpenHashMap();
    private final LongSet dirtyTiles = new LongOpenHashSet();
    private String world = "";
    private String dimension = "";
    private boolean dirty;
    private long lastSave;
    public static final int TILE = 32;

    public ExploredMap() {
        super("Explored Map", "Remembers where you have been; M shows the map of it.", Category.HUD);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    @Override
    public void onDisable() {
        this.save();
        this.chunks.clear();
        this.world = "";
        this.dimension = "";
    }

    private static String clean(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private String worldKey() {
        ServerData server = MC.getCurrentServer();
        if (MC.getSingleplayerServer() != null) {
            return "sp_" + clean(MC.getSingleplayerServer().getWorldData().getLevelName());
        } else {
            return server == null ? "unknown" : "mp_" + clean(server.ip);
        }
    }

    private Path file(String worldKey, String dim) {
        return Config.directory().resolve("maps").resolve(worldKey).resolve(clean(dim) + ".bin");
    }

    private void follow(ClientLevel level) {
        String w = this.worldKey();
        String d = level.dimension().identifier().toString();
        if (!w.equals(this.world) || !d.equals(this.dimension)) {
            this.save();
            this.chunks.clear();
            this.dirtyTiles.clear();
            this.world = w;
            this.dimension = d;
            Path p = this.file(w, d);
            CompletableFuture.<Long2ObjectOpenHashMap>supplyAsync(() -> read(p), Util.backgroundExecutor()).thenAccept(loaded -> MC.execute(() -> {
                if (w.equals(this.world) && d.equals(this.dimension)) {
                    Iterator i$ = loaded.long2ObjectEntrySet().iterator();

                    while (i$.hasNext()) {
                        Entry<int[]> e = (Entry<int[]>)i$.next();
                        if (this.chunks.putIfAbsent(e.getLongKey(), (int[])e.getValue()) == null) {
                            this.markTile(e.getLongKey());
                        }
                    }
                }
            }));
        }
    }

    private static Long2ObjectOpenHashMap<int[]> read(Path p) {
        Long2ObjectOpenHashMap<int[]> out = new Long2ObjectOpenHashMap();
        if (!Files.exists(p)) {
            return out;
        }

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(p))))) {
            int count = in.readInt();

            for (int i = 0; i < count; i++) {
                long key = in.readLong();
                int[] colors = new int[16];

                for (int j = 0; j < colors.length; j++) {
                    colors[j] = in.readInt();
                }

                out.put(key, colors);
            }
        } catch (RuntimeException | IOException var11) {
        }

        return out;
    }

    private void save() {
        if (this.dirty && !this.world.isEmpty()) {
            this.dirty = false;
            this.lastSave = System.currentTimeMillis();
            Path p = this.file(this.world, this.dimension);
            Long2ObjectOpenHashMap<int[]> copy = new Long2ObjectOpenHashMap(this.chunks);
            CompletableFuture.runAsync(() -> {
                try {
                    Files.createDirectories(p.getParent());

                    try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(p))))) {
                        out.writeInt(copy.size());
                        Iterator i$ = copy.long2ObjectEntrySet().iterator();

                        while (i$.hasNext()) {
                            Entry<int[]> e = (Entry<int[]>)i$.next();
                            out.writeLong(e.getLongKey());

                            for (int c : (int[])e.getValue()) {
                                out.writeInt(c);
                            }
                        }
                    }
                } catch (IOException var11) {
                }
            }, Util.backgroundExecutor());
        }
    }

    private void markTile(long chunkKey) {
        int cx = ChunkPos.getX(chunkKey);
        int cz = ChunkPos.getZ(chunkKey);
        this.dirtyTiles.add(ChunkPos.asLong(Math.floorDiv(cx, 32), Math.floorDiv(cz, 32)));
    }

    public void onChunkLoad(ClientLevel level, LevelChunk chunk) {
        if (this.isActive()) {
            this.follow(level);
            boolean ceiling = level.dimensionType().hasCeiling();
            int[] colors = new int[16];
            int step = 4;
            MutableBlockPos pos = new MutableBlockPos();
            int minY = level.getMinY();

            for (int sz = 0; sz < 4; sz++) {
                int previous = Integer.MIN_VALUE;

                for (int sx = 0; sx < 4; sx++) {
                    int x = sx * step + step / 2;
                    int z = sz * step + step / 2;
                    int y = ceiling ? floorUnderRoof(chunk, x, z, minY, pos) : chunk.getHeight(Types.WORLD_SURFACE, x, z);
                    if (y < minY) {
                        colors[sz * 4 + sx] = 0;
                    } else {
                        pos.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
                        BlockState state = chunk.getBlockState(pos);
                        MapColor map = state.getMapColor(level, pos);
                        Brightness b = previous != Integer.MIN_VALUE && y != previous ? (y > previous ? Brightness.HIGH : Brightness.LOW) : Brightness.NORMAL;
                        colors[sz * 4 + sx] = map == MapColor.NONE ? 0 : map.calculateARGBColor(b);
                        previous = y;
                    }
                }
            }

            long key = chunk.getPos().toLong();
            this.chunks.put(key, colors);
            this.markTile(key);
            this.dirty = true;
            if (this.chunks.size() >= 1000) {
                Achievements.unlock(Achievements.CARTOGRAPHER);
            }
        }
    }

    private static int floorUnderRoof(LevelChunk chunk, int x, int z, int minY, MutableBlockPos pos) {
        int worldX = chunk.getPos().getMinBlockX() + x;
        int worldZ = chunk.getPos().getMinBlockZ() + z;
        boolean air = false;

        for (int y = 110; y > minY; y--) {
            pos.set(worldX, y, worldZ);
            boolean empty = chunk.getBlockState(pos).isAir();
            if (!empty && air) {
                return y;
            }

            air = empty;
        }

        return minY - 1;
    }

    @Override
    public void onTick() {
        if (MC.level == null) {
            this.save();
        } else if (this.dirty && System.currentTimeMillis() - this.lastSave > 60000L) {
            this.save();
        }
    }

    public Long2ObjectOpenHashMap<int[]> chunks() {
        return this.chunks;
    }

    public LongSet takeDirtyTiles() {
        LongSet out = new LongOpenHashSet(this.dirtyTiles);
        this.dirtyTiles.clear();
        return out;
    }

    public String dimension() {
        return this.dimension;
    }
}
