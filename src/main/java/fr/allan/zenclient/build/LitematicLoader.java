package fr.allan.zenclient.build;

import java.io.IOException;
import java.nio.file.Path;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class LitematicLoader {
    private LitematicLoader() {
    }

    private static long room() {
        Runtime runtime = Runtime.getRuntime();
        long free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
        return Math.min(2147483639L, free / 2L / 4L);
    }

    public static Schematic load(Path path) throws IOException {
        CompoundTag root = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
        long room = room();
        String fileName = path.getFileName().toString();
        Schematic schematic = new Schematic(fileName.endsWith(".litematic") ? fileName.substring(0, fileName.length() - 10) : fileName);
        CompoundTag regions = root.getCompoundOrEmpty("Regions");
        if (regions.keySet().isEmpty()) {
            throw new IOException("This file has no regions: is it really a .litematic file?");
        }

        for (String regionName : regions.keySet()) {
            CompoundTag r = regions.getCompoundOrEmpty(regionName);
            CompoundTag pos = r.getCompoundOrEmpty("Position");
            CompoundTag size = r.getCompoundOrEmpty("Size");
            int sx = size.getIntOr("x", 0);
            int sy = size.getIntOr("y", 0);
            int sz = size.getIntOr("z", 0);
            int ax = Math.abs(sx);
            int ay = Math.abs(sy);
            int az = Math.abs(sz);
            if (ax != 0 && ay != 0 && az != 0) {
                long volume = (long)ax * ay * az;
                if (volume > room) {
                    throw new IOException("Region \"" + regionName + "\" is too big for the memory given to the game: " + ax + " x " + ay + " x " + az);
                }

                room -= volume;
                int minX = pos.getIntOr("x", 0) + (sx < 0 ? sx + 1 : 0);
                int minY = pos.getIntOr("y", 0) + (sy < 0 ? sy + 1 : 0);
                int minZ = pos.getIntOr("z", 0) + (sz < 0 ? sz + 1 : 0);
                ListTag paletteTag = r.getListOrEmpty("BlockStatePalette");
                BlockState[] palette = new BlockState[Math.max(1, paletteTag.size())];

                for (int i = 0; i < paletteTag.size(); i++) {
                    palette[i] = parseState(paletteTag.getCompoundOrEmpty(i), schematic);
                }

                if (paletteTag.isEmpty()) {
                    palette[0] = Blocks.AIR.defaultBlockState();
                }

                long[] packed = r.getLongArray("BlockStates").orElse(new long[0]);
                int[] ids = unpack(packed, palette.length, ax * ay * az);
                schematic.add(new Schematic.Region(minX, minY, minZ, ax, ay, az, palette, ids));
            }
        }

        if (schematic.regions.isEmpty()) {
            throw new IOException("This file holds no blocks");
        } else {
            return schematic;
        }
    }

    static int[] unpack(long[] packed, int paletteSize, int count) {
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(paletteSize - 1));
        long mask = (1L << bits) - 1L;
        int[] ids = new int[count];

        for (int i = 0; i < count; i++) {
            long start = (long)i * bits;
            int index = (int)(start >>> 6);
            int endIndex = (int)((long)(i + 1) * bits - 1L >>> 6);
            int offset = (int)(start & 63L);
            if (index >= packed.length) {
                break;
            }

            long value;
            if (index == endIndex) {
                value = packed[index] >>> offset & mask;
            } else {
                long high = endIndex < packed.length ? packed[endIndex] : 0L;
                value = (packed[index] >>> offset | high << 64 - offset) & mask;
            }

            ids[i] = (int)Math.min(value, paletteSize - 1);
        }

        return ids;
    }

    private static BlockState parseState(CompoundTag tag, Schematic schematic) {
        String name = tag.getStringOr("Name", "minecraft:air");
        Identifier id = Identifier.tryParse(name);
        if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
            Block block = BuiltInRegistries.BLOCK.getValue(id);
            BlockState state = block.defaultBlockState();
            CompoundTag properties = tag.getCompoundOrEmpty("Properties");

            for (String key : properties.keySet()) {
                Property<?> property = block.getStateDefinition().getProperty(key);
                if (property != null) {
                    state = withProperty(state, property, properties.getStringOr(key, ""));
                }
            }

            return state;
        } else {
            schematic.unknownBlocks++;
            return Blocks.AIR.defaultBlockState();
        }
    }

    private static <T extends Comparable<T>> BlockState withProperty(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }
}
