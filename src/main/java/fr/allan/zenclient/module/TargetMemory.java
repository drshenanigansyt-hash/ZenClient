package fr.allan.zenclient.module;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class TargetMemory {
    private final Map<BlockPos, EspModule.Target> stored = new HashMap<>();
    private int capacity = 200000;

    public void clear() {
        this.stored.clear();
    }

    public int size() {
        return this.stored.size();
    }

    public void setCapacity(int capacity) {
        this.capacity = Math.max(1, capacity);
    }

    public void merge(Map<BlockPos, EspModule.Target> current, ClientLevel level, int minCx, int maxCx, int minCz, int maxCz, boolean keepMissing, Vec3 camera) {
        if (!keepMissing) {
            this.stored.keySet().removeIf(pos -> {
                int cx = pos.getX() >> 4;
                int cz = pos.getZ() >> 4;
                return cx >= minCx && cx <= maxCx && cz >= minCz && cz <= maxCz && level.getChunkSource().hasChunk(cx, cz) && !current.containsKey(pos);
            });
        }

        this.stored.putAll(current);
        if (this.stored.size() > this.capacity) {
            this.trim(camera);
        }
    }

    private void trim(Vec3 camera) {
        double[] distances = new double[this.stored.size()];
        int i = 0;

        for (BlockPos pos : this.stored.keySet()) {
            distances[i++] = pos.distToCenterSqr(camera);
        }

        Arrays.sort(distances);
        double limit = distances[Math.max(0, this.capacity - this.capacity / 10 - 1)];
        this.stored.keySet().removeIf(posx -> posx.distToCenterSqr(camera) > limit);
    }

    public void addWithin(Vec3 cameraPos, double range, List<EspModule.Target> out) {
        double maxSq = range * range;

        for (Entry<BlockPos, EspModule.Target> e : this.stored.entrySet()) {
            if (e.getKey().distToCenterSqr(cameraPos) <= maxSq) {
                out.add(e.getValue());
            }
        }
    }
}
