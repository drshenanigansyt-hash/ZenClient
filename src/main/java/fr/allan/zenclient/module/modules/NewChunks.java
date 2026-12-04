package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

public class NewChunks extends Module implements WorldDrawable {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 256.0, 32.0, 1024.0).curved(2.0));
    private final Setting.Bool showOld = this.add(new Setting.Bool("Show old chunks", "Also mark the chunks that were already loaded before", false));
    private final Setting.Color newColor = this.add(new Setting.Color("New colour", "", -41860));
    private final Setting.Color oldColor = this.add(new Setting.Color("Old colour", "", -10682448));
    private final LongOpenHashSet newChunks = new LongOpenHashSet();
    private final LongOpenHashSet oldChunks = new LongOpenHashSet();

    public NewChunks() {
        super("New Chunks", "Marks the chunks being generated right now, to tell where nobody has been from where somebody went.", Category.RENDER);
    }

    @Override
    public void onReload() {
        this.newChunks.clear();
        this.oldChunks.clear();
    }

    private static boolean flowing(FluidState fluid) {
        return !fluid.isEmpty() && !fluid.isSource();
    }

    public void onChunkLoad(LevelChunk chunk) {
        if (this.isActive()) {
            for (LevelChunkSection section : chunk.getSections()) {
                if (!section.hasOnlyAir() && section.maybeHas(state -> flowing(state.getFluidState()))) {
                    this.oldChunks.add(chunk.getPos().toLong());
                    return;
                }
            }
        }
    }

    public void onBlockUpdate(BlockPos pos, BlockState state) {
        if (this.isActive() && flowing(state.getFluidState())) {
            long key = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
            if (!this.oldChunks.contains(key)) {
                this.newChunks.add(key);
            }
        }
    }

    @Override
    public String info() {
        return String.valueOf(this.newChunks.size());
    }

    public boolean isNew(int chunkX, int chunkZ) {
        return this.newChunks.contains(ChunkPos.asLong(chunkX, chunkZ));
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        double y = Math.floor(drawer.cameraPos.y) - 1.0;
        double maxSq = (Double)this.range.get() * (Double)this.range.get();
        drawSquares(drawer, this.newChunks, y, maxSq, (Integer)this.newColor.get());
        if ((Boolean)this.showOld.get()) {
            drawSquares(drawer, this.oldChunks, y, maxSq, (Integer)this.oldColor.get());
        }
    }

    private static void drawSquares(EspRenderer.Drawer drawer, LongOpenHashSet chunks, double y, double maxSq, int color) {
        LongIterator var7 = chunks.iterator();

        while (var7.hasNext()) {
            long key = var7.next();
            double x1 = ChunkPos.getX(key) * 16.0;
            double z1 = ChunkPos.getZ(key) * 16.0;
            double dx = x1 + 8.0 - drawer.cameraPos.x;
            double dz = z1 + 8.0 - drawer.cameraPos.z;
            if (!(dx * dx + dz * dz > maxSq)) {
                double x2 = x1 + 16.0;
                double z2 = z1 + 16.0;
                drawer.line(x1, y, z1, x2, y, z1, color);
                drawer.line(x2, y, z1, x2, y, z2, color);
                drawer.line(x2, y, z2, x1, y, z2, color);
                drawer.line(x1, y, z2, x1, y, z1, color);
            }
        }
    }
}
