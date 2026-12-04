package fr.allan.zenclient.module;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class ChunkQueue {
    private final ArrayDeque<Long> queue = new ArrayDeque<>();
    private final LongOpenHashSet queued = new LongOpenHashSet();
    private final Long2LongOpenHashMap lastScan = new Long2LongOpenHashMap();
    private int[] offsets = new int[0];
    private int offsetRadius = -1;

    private void buildOffsets(int radius) {
        List<int[]> list = new ArrayList<>();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                list.add(new int[]{dx, dz, dx * dx + dz * dz});
            }
        }

        list.sort((a, b) -> Integer.compare(a[2], b[2]));
        this.offsets = new int[list.size() * 2];

        for (int i = 0; i < list.size(); i++) {
            this.offsets[i * 2] = list.get(i)[0];
            this.offsets[i * 2 + 1] = list.get(i)[1];
        }

        this.offsetRadius = radius;
    }

    public void refill(ClientLevel level, int cx, int cz, int radius, long now, long interval) {
        if (radius != this.offsetRadius) {
            this.buildOffsets(radius);
        }

        for (int i = 0; i < this.offsets.length; i += 2) {
            int x = cx + this.offsets[i];
            int z = cz + this.offsets[i + 1];
            long key = ChunkPos.asLong(x, z);
            if (!this.queued.contains(key)) {
                long last = this.lastScan.getOrDefault(key, Long.MIN_VALUE);
                if ((last == Long.MIN_VALUE || now - last >= interval) && level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) {
                    this.queue.add(key);
                    this.queued.add(key);
                }
            }
        }
    }

    public boolean isEmpty() {
        return this.queue.isEmpty();
    }

    public long poll() {
        long key = this.queue.poll();
        this.queued.remove(key);
        return key;
    }

    public boolean seen(long key) {
        return this.lastScan.containsKey(key);
    }

    public void scanned(long key, long now) {
        this.lastScan.put(key, now);
        if (this.lastScan.size() > 200000) {
            this.lastScan.long2LongEntrySet().removeIf(e -> now - e.getLongValue() > 12000L);
        }
    }

    public void dropQueue() {
        this.queue.clear();
        this.queued.clear();
    }

    public void rescanAll() {
        this.lastScan.clear();
    }

    public void clear() {
        this.queue.clear();
        this.queued.clear();
        this.lastScan.clear();
    }
}
