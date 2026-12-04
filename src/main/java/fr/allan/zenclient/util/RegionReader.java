package fr.allan.zenclient.util;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

/**
 * Reads chunks straight out of a world's region files (r.X.Z.mca), read-only, so a world can be read while the game has it open.
 * Block states stay as names ("minecraft:diamond_ore"), which keeps this usable off the game thread.
 */
public final class RegionReader implements AutoCloseable {
    private static final int MAX_OPEN = 8;
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");
    private final Path dir;
    private final Map<Long, FileChannel> open = new LinkedHashMap<>(16, 0.75F, true);

    public RegionReader(Path regionDir) {
        this.dir = regionDir;
    }

    public Path dir() {
        return this.dir;
    }

    private FileChannel channel(int rx, int rz) throws IOException {
        long key = (long)rx << 32 | rz & 0xFFFFFFFFL;
        FileChannel ch = this.open.get(key);
        if (ch == null) {
            Path file = this.dir.resolve("r." + rx + "." + rz + ".mca");
            if (!Files.isRegularFile(file)) {
                return null;
            }

            ch = FileChannel.open(file, StandardOpenOption.READ);
            this.open.put(key, ch);
            if (this.open.size() > MAX_OPEN) {
                Map.Entry<Long, FileChannel> eldest = this.open.entrySet().iterator().next();
                eldest.getValue().close();
                this.open.remove(eldest.getKey());
            }
        }

        return ch;
    }

    /** The chunk's NBT, or null when the world never generated it. */
    public CompoundTag read(int cx, int cz) throws IOException {
        FileChannel ch = this.channel(cx >> 5, cz >> 5);
        if (ch == null) {
            return null;
        }

        ByteBuffer header = ByteBuffer.allocate(4);
        readFully(ch, header, ((cx & 31) + (cz & 31) * 32) * 4L);
        int location = header.getInt(0);
        if (location == 0) {
            return null;
        }

        long offset = (long)(location >>> 8) * 4096L;
        int sectors = location & 0xFF;
        if (sectors == 0 || offset + 5 > ch.size()) {
            return null;
        }

        ByteBuffer head = ByteBuffer.allocate(5);
        readFully(ch, head, offset);
        int length = head.getInt(0);
        int type = head.get(4);
        byte[] bytes;
        if ((type & 0x80) != 0) {
            // Chunks too big for the region file live in their own c.X.Z.mcc file
            type &= 0x7F;
            Path external = this.dir.resolve("c." + cx + "." + cz + ".mcc");
            if (!Files.isRegularFile(external)) {
                return null;
            }

            bytes = Files.readAllBytes(external);
        } else {
            if (length <= 1 || length > sectors * 4096) {
                return null;
            }

            ByteBuffer body = ByteBuffer.allocate(length - 1);
            readFully(ch, body, offset + 5);
            bytes = body.array();
        }

        RegionFileVersion version = RegionFileVersion.fromId(type);
        if (version == null) {
            throw new IOException("unknown chunk compression " + type);
        }

        try (InputStream in = version.wrap(new ByteArrayInputStream(bytes))) {
            return NbtIo.read(new DataInputStream(new BufferedInputStream(in)), NbtAccounter.unlimitedHeap());
        }
    }

    private static void readFully(FileChannel ch, ByteBuffer buffer, long position) throws IOException {
        while (buffer.hasRemaining()) {
            int n = ch.read(buffer, position + buffer.position());
            if (n < 0) {
                throw new IOException("region file ends early");
            }
        }

        buffer.flip();
    }

    @Override
    public void close() {
        for (FileChannel ch : this.open.values()) {
            try {
                ch.close();
            } catch (IOException var4) {
            }
        }

        this.open.clear();
    }

    /** True when world generation got as far as placing ores and other features in this chunk. */
    public static boolean decorated(CompoundTag chunk) {
        String status = chunk.getStringOr("Status", "");
        return status.equals("minecraft:features")
            || status.equals("minecraft:initialize_light")
            || status.equals("minecraft:light")
            || status.equals("minecraft:spawn")
            || status.equals("minecraft:full");
    }

    /** One 16x16x16 section: block names and, per block (index y*256 + z*16 + x), which name it is. */
    public static final class Section {
        private final int y;
        private final String[] palette;
        private final long[] data;
        private int[] indices;

        Section(int y, String[] palette, long[] data) {
            this.y = y;
            this.palette = palette;
            this.data = data;
        }

        public int y() {
            return this.y;
        }

        public String[] palette() {
            return this.palette;
        }

        // Unpacked on first use: most sections never need it
        public String at(int index) {
            if (this.palette.length == 1) {
                return this.palette[0];
            }

            if (this.indices == null) {
                this.indices = unpack(this.data, this.palette.length);
            }

            return this.palette[this.indices[index]];
        }

        public String at(int x, int y, int z) {
            return this.at((y << 8) | (z << 4) | x);
        }

        /** Which palette entry the block at `index` (y*256 + z*16 + x) is. */
        public int index(int index) {
            if (this.palette.length == 1) {
                return 0;
            }

            if (this.indices == null) {
                this.indices = unpack(this.data, this.palette.length);
            }

            return this.indices[index];
        }
    }

    public static List<Section> sections(CompoundTag chunk) {
        List<Section> out = new ArrayList<>();
        ListTag list = chunk.getListOrEmpty("sections");

        for (int i = 0; i < list.size(); i++) {
            CompoundTag s = list.getCompound(i).orElse(null);
            if (s != null) {
                CompoundTag states = s.getCompoundOrEmpty("block_states");
                ListTag paletteTag = states.getListOrEmpty("palette");
                if (paletteTag.size() > 0) {
                    String[] palette = new String[paletteTag.size()];

                    for (int p = 0; p < palette.length; p++) {
                        palette[p] = paletteTag.getCompound(p).map(t -> t.getStringOr("Name", "minecraft:air")).orElse("minecraft:air");
                    }

                    long[] data = null;
                    if (palette.length > 1) {
                        data = states.getLongArray("data").orElse(null);
                        if (data == null) {
                            continue;
                        }
                    }

                    out.add(new Section(s.getByteOr("Y", (byte)0), palette, data));
                }
            }
        }

        return out;
    }

    // Values are packed into longs without crossing from one long to the next
    private static int[] unpack(long[] data, int paletteSize) {
        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(paletteSize - 1));
        int perLong = 64 / bits;
        if ((4096 + perLong - 1) / perLong != data.length) {
            bits = Math.max(1, data.length * 64 / 4096);
            perLong = 64 / bits;
        }

        long mask = (1L << bits) - 1L;
        int[] out = new int[4096];

        for (int i = 0; i < 4096; i++) {
            int value = (int)(data[i / perLong] >>> (i % perLong) * bits & mask);
            out[i] = value < paletteSize ? value : 0;
        }

        return out;
    }

    public static boolean isAir(String name) {
        return AIR.contains(name);
    }

    /** Every block whose name is in `wanted`, with its position. */
    public static void collect(List<Section> sections, int cx, int cz, Collection<String> wanted, List<Found> out) {
        for (Section s : sections) {
            boolean any = false;

            for (String name : s.palette()) {
                any |= wanted.contains(name);
            }

            if (any) {
                for (int i = 0; i < 4096; i++) {
                    String name = s.at(i);
                    if (wanted.contains(name)) {
                        out.add(new Found((cx << 4) + (i & 15), (s.y() << 4) + (i >> 8), (cz << 4) + (i >> 4 & 15), name));
                    }
                }
            }
        }
    }

    public record Found(int x, int y, int z, String name) {
    }

    /** Structures that start in this chunk: id and the box around all their pieces. */
    public static void structures(CompoundTag chunk, List<Structure> out) {
        CompoundTag starts = chunk.getCompoundOrEmpty("structures").getCompoundOrEmpty("starts");

        for (String key : starts.keySet()) {
            CompoundTag start = starts.getCompoundOrEmpty(key);
            String id = start.getStringOr("id", key);
            if (!id.equals("INVALID")) {
                ListTag children = start.getListOrEmpty("Children");
                int[] box = null;

                for (int i = 0; i < children.size(); i++) {
                    int[] bb = children.getCompound(i).flatMap(c -> c.getIntArray("BB")).orElse(null);
                    if (bb != null && bb.length == 6) {
                        if (box == null) {
                            box = bb.clone();
                        } else {
                            for (int k = 0; k < 3; k++) {
                                box[k] = Math.min(box[k], bb[k]);
                                box[k + 3] = Math.max(box[k + 3], bb[k + 3]);
                            }
                        }
                    }
                }

                if (box != null) {
                    out.add(new Structure(id, box));
                }
            }
        }
    }

    public record Structure(String id, int[] box) {
    }
}
