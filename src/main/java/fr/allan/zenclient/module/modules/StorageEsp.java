package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.TargetMemory;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public class StorageEsp extends EspModule {
    private final Setting.Bool chests = this.add(new Setting.Bool("Chests", "Chests and trapped chests", true));
    private final Setting.Bool barrels = this.add(new Setting.Bool("Barrels", "Barrels", true));
    private final Setting.Bool shulkers = this.add(new Setting.Bool("Shulker boxes", "Shulker boxes", true));
    private final Setting.Bool enderChests = this.add(new Setting.Bool("Ender chests", "Ender chests", true));
    private final Setting.Bool other = this.add(new Setting.Bool("Other", "Furnaces, hoppers, dispensers, brewing stands", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 96.0, 8.0, 4096.0).curved(2.0));
    private final Setting.Bool remember = this.add(new Setting.Bool("Remember", "Keep chests seen earlier even after their chunk unloads", true));
    private final TargetMemory memory = new TargetMemory();
    private final List<EspModule.Target> cache = new ArrayList<>();
    private long lastScan = -1000000L;
    private int lastSignature;
    private final Setting.Color chestColor = this.add(new Setting.Color("Chest colour", "", -11684));
    private final Setting.Color barrelColor = this.add(new Setting.Color("Barrel colour", "", -26052));
    private final Setting.Color shulkerColor = this.add(new Setting.Color("Shulker colour", "", -1680129));
    private final Setting.Color enderColor = this.add(new Setting.Color("Ender colour", "", -8626945));
    private final Setting.Color otherColor = this.add(new Setting.Color("Other colour", "", -1));

    public StorageEsp() {
        super("Storage ESP", "Highlights storage blocks through walls.");
        this.defaultKey(72);
    }

    private int colorOf(BlockEntity be) {
        if (be instanceof ChestBlockEntity) {
            return this.chests.get() ? (Integer)this.chestColor.get() : 0;
        } else if (be instanceof BarrelBlockEntity) {
            return this.barrels.get() ? (Integer)this.barrelColor.get() : 0;
        } else if (be instanceof ShulkerBoxBlockEntity) {
            return this.shulkers.get() ? (Integer)this.shulkerColor.get() : 0;
        } else if (be instanceof EnderChestBlockEntity) {
            return this.enderChests.get() ? (Integer)this.enderColor.get() : 0;
        } else if (!(be instanceof FurnaceBlockEntity)
            && !(be instanceof HopperBlockEntity)
            && !(be instanceof DispenserBlockEntity)
            && !(be instanceof BrewingStandBlockEntity)) {
            return 0;
        } else {
            return this.other.get() ? (Integer)this.otherColor.get() : 0;
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null) {
            long now = MC.level.getGameTime();
            int signature = (this.chests.get() ? 1 : 0)
                | (this.barrels.get() ? 2 : 0)
                | (this.shulkers.get() ? 4 : 0)
                | (this.enderChests.get() ? 8 : 0)
                | (this.other.get() ? 16 : 0)
                | (this.remember.get() ? 32 : 0)
                | (int)((Double)this.range.get()).doubleValue() << 6;
            int interval = this.range.get() > 320.0 ? 20 : 10;
            if (signature != this.lastSignature || now < this.lastScan || now - this.lastScan >= interval) {
                this.lastSignature = signature;
                this.lastScan = now;
                this.cache.clear();
                this.rescan(cameraPos, this.cache);
            }

            out.addAll(this.cache);
        }
    }

    private void rescan(Vec3 cameraPos, List<EspModule.Target> out) {
        Map<BlockPos, EspModule.Target> current = new HashMap<>();
        int radius = Math.min(34, (int)Math.ceil((Double)this.range.get() / 16.0) + 1);
        ChunkPos center = new ChunkPos(BlockPos.containing(cameraPos));

        for (int cx = center.x - radius; cx <= center.x + radius; cx++) {
            for (int cz = center.z - radius; cz <= center.z + radius; cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk != null) {
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        int color = this.colorOf(be);
                        if (color != 0) {
                            BlockPos pos = be.getBlockPos();
                            VoxelShape shape = be.getBlockState().getShape(MC.level, pos);
                            if (!shape.isEmpty()) {
                                current.put(
                                    pos.immutable(),
                                    new EspModule.Target(shape.bounds().move(pos), color, pos.immutable(), be.getBlockState().getBlock().getName().getString())
                                );
                            }
                        }
                    }
                }
            }
        }

        if ((Boolean)this.remember.get()) {
            this.memory.merge(current, MC.level, center.x - radius, center.x + radius, center.z - radius, center.z + radius, false, cameraPos);
            this.memory.addWithin(cameraPos, (Double)this.range.get(), out);
        } else {
            this.memory.clear();
            double maxSq = (Double)this.range.get() * (Double)this.range.get();

            for (Entry<BlockPos, EspModule.Target> e : current.entrySet()) {
                if (e.getKey().distToCenterSqr(cameraPos) <= maxSq) {
                    out.add(e.getValue());
                }
            }
        }
    }

    @Override
    public void onReload() {
        this.memory.clear();
        this.cache.clear();
        this.lastScan = -1000000L;
    }
}
