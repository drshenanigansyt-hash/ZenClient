package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

public class CaveFinder extends Module {
    private static final long SCAN_BUDGET_NANOS = 1500000L;
    private static final int RESCAN_TICKS = 40;
    private static final Direction[] SIDES = Direction.values();
    private final Setting.Number radius = this.add(new Setting.Number("Radius", "How far around you caves are looked for (blocks)", 24.0, 8.0, 64.0));
    private final Setting.Number maxFaces = this.add(
        new Setting.Number("Max faces", "Most cave walls drawn at once, the nearest ones. High values cost FPS", 30000.0, 1000.0, 200000.0).curved(2.0)
    );
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -10696449));
    private long[] shownPositions = new long[0];
    private byte[] shownSides = new byte[0];
    private final LongArrayList positions = new LongArrayList();
    private final ByteArrayList sides = new ByteArrayList();
    private boolean scanning;
    private int timer;
    private int cursor;
    private int size;
    private BlockPos center = BlockPos.ZERO;

    public CaveFinder() {
        super("Cave Finder", "Shows the caves around you through the rock.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        this.timer = 40;
    }

    @Override
    public void onReload() {
        this.shownPositions = new long[0];
        this.shownSides = new byte[0];
        this.scanning = false;
        this.timer = 40;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            if (!this.scanning) {
                if (++this.timer < 40) {
                    return;
                }

                this.timer = 0;
                this.scanning = true;
                this.center = MC.player.blockPosition();
                this.size = ((Double)this.radius.get()).intValue() * 2 + 1;
                this.cursor = 0;
                this.positions.clear();
                this.sides.clear();
            }

            this.scanSome();
        }
    }

    private boolean caveAir(BlockPos pos, BlockState state) {
        return state.isAir() && state.getFluidState().isEmpty() && MC.level.getBrightness(LightLayer.SKY, pos) == 0;
    }

    private void scanSome() {
        int r = this.size / 2;
        int total = this.size * this.size * this.size;
        int limit = ((Double)this.maxFaces.get()).intValue() * 4;
        long deadline = System.nanoTime() + 1500000L;
        MutableBlockPos pos = new MutableBlockPos();
        MutableBlockPos next = new MutableBlockPos();

        while (this.cursor < total && this.positions.size() < limit) {
            int x = this.cursor % this.size;
            int z = this.cursor / this.size % this.size;
            int y = this.cursor / this.size / this.size;
            this.cursor++;
            pos.set(this.center.getX() - r + x, this.center.getY() - r + y, this.center.getZ() - r + z);
            if (!MC.level.isOutsideBuildHeight(pos) && this.caveAir(pos, MC.level.getBlockState(pos))) {
                for (int side = 0; side < 6; side++) {
                    next.setWithOffset(pos, SIDES[side]);
                    if (MC.level.getBlockState(next).isSolidRender()) {
                        this.positions.add(next.asLong());
                        this.sides.add((byte)SIDES[side].getOpposite().ordinal());
                    }
                }

                if ((this.cursor & 0xFF) == 0 && System.nanoTime() >= deadline) {
                    return;
                }
            }
        }

        this.publish();
    }

    private void publish() {
        this.scanning = false;
        int max = ((Double)this.maxFaces.get()).intValue();
        long[] p = this.positions.toLongArray();
        byte[] s = this.sides.toByteArray();
        if (p.length > max) {
            double[] distances = new double[p.length];

            for (int i = 0; i < p.length; i++) {
                distances[i] = BlockPos.of(p[i]).distSqr(this.center);
            }

            double[] sorted = (double[])distances.clone();
            Arrays.sort(sorted);
            double farthest = sorted[max - 1];
            LongArrayList keptPositions = new LongArrayList(max);
            ByteArrayList keptSides = new ByteArrayList(max);

            for (int i = 0; i < p.length && keptPositions.size() < max; i++) {
                if (distances[i] <= farthest) {
                    keptPositions.add(p[i]);
                    keptSides.add(s[i]);
                }
            }

            p = keptPositions.toLongArray();
            s = keptSides.toByteArray();
        }

        this.shownPositions = p;
        this.shownSides = s;
        this.positions.clear();
        this.sides.clear();
    }

    @Override
    public String info() {
        return String.valueOf(this.shownPositions.length);
    }

    public void drawFaces(EspRenderer.Drawer drawer, VertexConsumer sheets) {
        int tint = 805306368 | (Integer)this.color.get() & 16777215;

        for (int i = 0; i < this.shownPositions.length; i++) {
            long p = this.shownPositions[i];
            int x = BlockPos.getX(p);
            int y = BlockPos.getY(p);
            int z = BlockPos.getZ(p);
            if (!(drawer.sizeOnScreen(x + 0.5, y + 0.5, z + 0.5, 0.9F, 1.0F) < 0.0F)) {
                drawer.face(sheets, x, y, z, this.shownSides[i], tint);
            }
        }
    }

    public int faceCount() {
        return this.shownPositions.length;
    }
}
