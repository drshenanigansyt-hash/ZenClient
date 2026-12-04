package fr.allan.zenclient.build;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.state.BlockState;

public final class Schematic {
    public final String name;
    public final List<Schematic.Region> regions = new ArrayList<>();
    public int unknownBlocks;
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int maxZ = Integer.MIN_VALUE;
    private long solidBlocks = -1L;

    public Schematic(String name) {
        this.name = name;
    }

    void add(Schematic.Region region) {
        this.regions.add(region);
        this.minX = Math.min(this.minX, region.minX);
        this.minY = Math.min(this.minY, region.minY);
        this.minZ = Math.min(this.minZ, region.minZ);
        this.maxX = Math.max(this.maxX, region.minX + region.sizeX - 1);
        this.maxY = Math.max(this.maxY, region.minY + region.sizeY - 1);
        this.maxZ = Math.max(this.maxZ, region.minZ + region.sizeZ - 1);
    }

    public int sizeX() {
        return this.regions.isEmpty() ? 0 : this.maxX - this.minX + 1;
    }

    public int sizeY() {
        return this.regions.isEmpty() ? 0 : this.maxY - this.minY + 1;
    }

    public int sizeZ() {
        return this.regions.isEmpty() ? 0 : this.maxZ - this.minZ + 1;
    }

    public int offsetX(Schematic.Region r) {
        return r.minX - this.minX;
    }

    public int offsetY(Schematic.Region r) {
        return r.minY - this.minY;
    }

    public int offsetZ(Schematic.Region r) {
        return r.minZ - this.minZ;
    }

    public long solidBlocks() {
        if (this.solidBlocks < 0L) {
            long count = 0L;

            for (Schematic.Region r : this.regions) {
                for (int id : r.ids) {
                    if (!r.palette[id].isAir()) {
                        count++;
                    }
                }
            }

            this.solidBlocks = count;
        }

        return this.solidBlocks;
    }

    public record Region(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, BlockState[] palette, int[] ids) {
        public BlockState at(int lx, int ly, int lz) {
            return this.palette[this.ids[(ly * this.sizeZ + lz) * this.sizeX + lx]];
        }
    }
}
