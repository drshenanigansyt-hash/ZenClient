package fr.allan.zenclient.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;

public final class PosScanner {
    private final int minY;
    private final int maxX;
    private final int maxY;
    private final int minZ;
    private final int maxZ;
    private final MutableBlockPos cursor = new MutableBlockPos();
    private int x;
    private int y;
    private int z;
    private int visited;

    public PosScanner(BlockPos centre, int radius, int verticalRadius, int worldMinY, int worldMaxY) {
        this.x = centre.getX() - radius;
        this.maxX = centre.getX() + radius;
        this.minY = Math.max(worldMinY, centre.getY() - verticalRadius);
        this.maxY = Math.min(worldMaxY, centre.getY() + verticalRadius);
        this.minZ = centre.getZ() - radius;
        this.maxZ = centre.getZ() + radius;
        this.y = this.minY;
        this.z = this.minZ;
        if (this.minY > this.maxY) {
            this.x = this.maxX + 1;
        }
    }

    public boolean step(long deadlineNanos, PosScanner.Visitor visitor) {
        while (this.x <= this.maxX) {
            visitor.visit(this.cursor.set(this.x, this.y, this.z));
            if (++this.y > this.maxY) {
                this.y = this.minY;
                if (++this.z > this.maxZ) {
                    this.z = this.minZ;
                    this.x++;
                }
            }

            if ((++this.visited & 63) == 0 && System.nanoTime() >= deadlineNanos) {
                return this.x > this.maxX;
            }
        }

        return true;
    }

    public interface Visitor {
        void visit(MutableBlockPos mutableBlockPos);
    }
}
