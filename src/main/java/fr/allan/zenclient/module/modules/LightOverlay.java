package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

public class LightOverlay extends Module {
    private static final long SCAN_BUDGET_NANOS = 1000000L;
    private static final int RESCAN_TICKS = 10;
    private final Setting.Number radius = this.add(new Setting.Number("Radius", "How far around you blocks are checked", 16.0, 4.0, 48.0));
    private final Setting.Number height = this.add(new Setting.Number("Height", "How many blocks above and below you are checked", 8.0, 2.0, 32.0));
    private LongArrayList always = new LongArrayList();
    private LongArrayList atNight = new LongArrayList();
    private final LongArrayList scanAlways = new LongArrayList();
    private final LongArrayList scanNight = new LongArrayList();
    private boolean scanning;
    private int timer;
    private int cursor;
    private int sizeXZ;
    private int sizeY;
    private BlockPos center = BlockPos.ZERO;

    public LightOverlay() {
        super("Light Overlay", "Marks where monsters can appear around you: red at any time, yellow only at night.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        this.timer = 10;
    }

    @Override
    public void onReload() {
        this.always = new LongArrayList();
        this.atNight = new LongArrayList();
        this.scanning = false;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            if (!this.scanning) {
                if (++this.timer < 10) {
                    return;
                }

                this.timer = 0;
                this.scanning = true;
                this.center = MC.player.blockPosition();
                this.sizeXZ = ((Double)this.radius.get()).intValue() * 2 + 1;
                this.sizeY = ((Double)this.height.get()).intValue() * 2 + 1;
                this.cursor = 0;
                this.scanAlways.clear();
                this.scanNight.clear();
            }

            MutableBlockPos feet = new MutableBlockPos();
            MutableBlockPos below = new MutableBlockPos();
            int total = this.sizeXZ * this.sizeXZ * this.sizeY;
            long deadline = System.nanoTime() + 1000000L;

            while (this.cursor < total) {
                int x = this.cursor % this.sizeXZ;
                int z = this.cursor / this.sizeXZ % this.sizeXZ;
                int y = this.cursor / this.sizeXZ / this.sizeXZ;
                this.cursor++;
                feet.set(this.center.getX() - this.sizeXZ / 2 + x, this.center.getY() - this.sizeY / 2 + y, this.center.getZ() - this.sizeXZ / 2 + z);
                if (this.spawnable(feet, below)) {
                    (MC.level.getBrightness(LightLayer.SKY, feet) > 7 ? this.scanNight : this.scanAlways).add(feet.asLong());
                }

                if ((this.cursor & 127) == 0 && System.nanoTime() >= deadline) {
                    return;
                }
            }

            this.always = new LongArrayList(this.scanAlways);
            this.atNight = new LongArrayList(this.scanNight);
            this.scanning = false;
        }
    }

    private boolean spawnable(BlockPos feet, MutableBlockPos below) {
        BlockState here = MC.level.getBlockState(feet);
        if (here.getCollisionShape(MC.level, feet).isEmpty() && here.getFluidState().isEmpty()) {
            BlockState head = MC.level.getBlockState(feet.above());
            if (head.getCollisionShape(MC.level, feet.above()).isEmpty() && head.getFluidState().isEmpty()) {
                below.setWithOffset(feet, 0, -1, 0);
                return !MC.level.getBlockState(below).isValidSpawn(MC.level, below, EntityType.ZOMBIE)
                    ? false
                    : MC.level.getBrightness(LightLayer.BLOCK, feet) == 0;
            } else {
                return false;
            }
        } else {
            return false;
        }
    }

    @Override
    public String info() {
        return String.valueOf(this.always.size() + this.atNight.size());
    }

    public void drawMarks(EspRenderer.Drawer drawer) {
        cross(drawer, this.always, -49088);
        cross(drawer, this.atNight, -12224);
    }

    private static void cross(EspRenderer.Drawer drawer, LongArrayList spots, int color) {
        for (int i = 0; i < spots.size(); i++) {
            long p = spots.getLong(i);
            double x = BlockPos.getX(p);
            double y = BlockPos.getY(p) + 0.02;
            double z = BlockPos.getZ(p);
            drawer.line(x + 0.2, y, z + 0.2, x + 0.8, y, z + 0.8, color);
            drawer.line(x + 0.8, y, z + 0.2, x + 0.2, y, z + 0.8, color);
        }
    }
}
