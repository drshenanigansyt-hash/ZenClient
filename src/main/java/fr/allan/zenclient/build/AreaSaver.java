package fr.allan.zenclient.build;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class AreaSaver {
    public final ClientLevel level;
    public final int sizeX;
    public final int sizeY;
    public final int sizeZ;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int[] ids;
    private final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Integer> indexes = new HashMap<>();
    private int cursor;
    private long solid;
    private boolean unloaded;

    public AreaSaver(ClientLevel level, BlockPos a, BlockPos b) {
        this.level = level;
        this.minX = Math.min(a.getX(), b.getX());
        this.minY = Math.min(a.getY(), b.getY());
        this.minZ = Math.min(a.getZ(), b.getZ());
        this.sizeX = Math.abs(a.getX() - b.getX()) + 1;
        this.sizeY = Math.abs(a.getY() - b.getY()) + 1;
        this.sizeZ = Math.abs(a.getZ() - b.getZ()) + 1;
        this.ids = new int[this.sizeX * this.sizeY * this.sizeZ];
        this.palette.add(Blocks.AIR.defaultBlockState());
        this.indexes.put(Blocks.AIR.defaultBlockState(), 0);
    }

    public static long room() {
        Runtime runtime = Runtime.getRuntime();
        long free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
        return Math.min(2147483639L, free / 2L / 4L);
    }

    public int percent() {
        return this.ids.length == 0 ? 100 : (int)(this.cursor * 100L / this.ids.length);
    }

    public long solidBlocks() {
        return this.solid;
    }

    public boolean hadUnloadedParts() {
        return this.unloaded;
    }

    public boolean step(long nanos) {
        long deadline = System.nanoTime() + nanos;
        MutableBlockPos pos = new MutableBlockPos();

        while (this.cursor < this.ids.length) {
            int x = this.cursor % this.sizeX;
            int z = this.cursor / this.sizeX % this.sizeZ;
            int y = this.cursor / this.sizeX / this.sizeZ;

            while (x < this.sizeX) {
                BlockState state = this.level.getBlockState(pos.set(this.minX + x, this.minY + y, this.minZ + z));
                if (state.isAir()) {
                    this.unloaded = this.unloaded | (state.is(Blocks.VOID_AIR) && !this.level.isOutsideBuildHeight(pos));
                } else {
                    Integer id = this.indexes.get(state);
                    if (id == null) {
                        id = this.palette.size();
                        this.palette.add(state);
                        this.indexes.put(state, id);
                    }

                    this.ids[this.cursor] = id;
                    this.solid++;
                }

                x++;
                this.cursor++;
            }

            if (System.nanoTime() >= deadline) {
                break;
            }
        }

        return this.cursor >= this.ids.length;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static CompoundTag xyz(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    private static String cleanName(String name) {
        String clean = name.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        if (clean.toLowerCase().endsWith(".litematic")) {
            clean = clean.substring(0, clean.length() - 10);
        }

        return clean.isEmpty() ? "area" : clean;
    }

    public Path save(Path folder, String name, String author) {
        ListTag paletteTag = new ListTag();

        for (BlockState state : this.palette) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Name", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            if (!state.getProperties().isEmpty()) {
                CompoundTag properties = new CompoundTag();

                for (Property<?> property : state.getProperties()) {
                    properties.putString(property.getName(), valueName(state, property));
                }

                entry.put("Properties", properties);
            }

            paletteTag.add(entry);
        }

        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(this.palette.size() - 1));
        long[] packed = new long[(int)(((long)this.ids.length * bits + 63L) / 64L)];

        for (int i = 0; i < this.ids.length; i++) {
            long start = (long)i * bits;
            int index = (int)(start >>> 6);
            int offset = (int)(start & 63L);
            packed[index] |= (long)this.ids[i] << offset;
            if (offset + bits > 64) {
                packed[index + 1] = packed[index + 1] | (long)this.ids[i] >>> 64 - offset;
            }
        }

        String clean = cleanName(name);
        long now = System.currentTimeMillis();
        CompoundTag region = new CompoundTag();
        region.put("Position", xyz(0, 0, 0));
        region.put("Size", xyz(this.sizeX, this.sizeY, this.sizeZ));
        region.put("BlockStatePalette", paletteTag);
        region.putLongArray("BlockStates", packed);
        region.put("TileEntities", new ListTag());
        region.put("Entities", new ListTag());
        region.put("PendingBlockTicks", new ListTag());
        region.put("PendingFluidTicks", new ListTag());
        CompoundTag regions = new CompoundTag();
        regions.put(clean, region);
        CompoundTag metadata = new CompoundTag();
        metadata.putString("Name", clean);
        metadata.putString("Author", author);
        metadata.putString("Description", "");
        metadata.putInt("RegionCount", 1);
        metadata.putInt("TotalVolume", this.ids.length);
        metadata.putInt("TotalBlocks", (int)this.solid);
        metadata.putLong("TimeCreated", now);
        metadata.putLong("TimeModified", now);
        metadata.put("EnclosingSize", xyz(this.sizeX, this.sizeY, this.sizeZ));
        CompoundTag root = new CompoundTag();
        root.putInt("MinecraftDataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        root.putInt("Version", 6);
        root.put("Metadata", metadata);
        root.put("Regions", regions);

        try {
            Files.createDirectories(folder);
            Path file = folder.resolve(clean + ".litematic");

            for (int n = 2; Files.exists(file); n++) {
                file = folder.resolve(clean + "_" + n + ".litematic");
            }

            NbtIo.writeCompressed(root, file);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
