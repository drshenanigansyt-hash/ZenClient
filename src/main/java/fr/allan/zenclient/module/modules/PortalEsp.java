package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Nether portals, end portals and end gateways in the loaded chunks, one box per portal (touching portal blocks are
 * joined). Rescans every 3 seconds, a section only when its palette may hold a portal block.
 */
public class PortalEsp extends EspModule {
    private static final int MAX_BLOCKS = 20000;
    private final Setting.Bool nether = this.add(new Setting.Bool("Nether portals", "", true));
    private final Setting.Bool end = this.add(new Setting.Bool("End portals", "End portals and their frames, and end gateways", true));
    private final Setting.Color netherColor = this.add(new Setting.Color("Nether colour", "", 0xFFB04DFF));
    private final Setting.Color endColor = this.add(new Setting.Color("End colour", "", 0xFF4DFFB0));
    private final List<EspModule.Target> found = new ArrayList<>();
    private long ticks;

    public PortalEsp() {
        super("Portal ESP", "Boxes nether portals, end portals and end gateways in the loaded chunks, through walls.");
    }

    private boolean wanted(Block b) {
        return this.nether.get() && b == Blocks.NETHER_PORTAL
            || this.end.get() && (b == Blocks.END_PORTAL || b == Blocks.END_GATEWAY || b == Blocks.END_PORTAL_FRAME);
    }

    @Override
    public void onDisable() {
        this.found.clear();
        this.setCount(0);
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null || ++this.ticks % 60L != 1L) {
            return;
        }
        Set<BlockPos> blocks = new HashSet<>();
        ChunkPos center = MC.player.chunkPosition();
        int r = MC.options.getEffectiveRenderDistance();
        for (int cx = center.x - r; cx <= center.x + r && blocks.size() < MAX_BLOCKS; cx++) {
            for (int cz = center.z - r; cz <= center.z + r && blocks.size() < MAX_BLOCKS; cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    if (s == null || s.hasOnlyAir() || !s.maybeHas(st -> this.wanted(st.getBlock()))) {
                        continue;
                    }
                    int baseY = (chunk.getMinSectionY() + i) << 4;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (this.wanted(s.getBlockState(x, y, z).getBlock())) {
                                    blocks.add(new BlockPos((cx << 4) + x, baseY + y, (cz << 4) + z));
                                }
                            }
                        }
                    }
                }
            }
        }
        // join touching blocks of the same kind into one portal
        this.found.clear();
        Set<BlockPos> done = new HashSet<>();
        for (BlockPos start : blocks) {
            if (!done.add(start)) {
                continue;
            }
            Block kind = MC.level.getBlockState(start).getBlock();
            boolean isNether = kind == Blocks.NETHER_PORTAL;
            AABB box = new AABB(start);
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                box = box.minmax(new AABB(p));
                for (Direction dir : Direction.values()) {
                    BlockPos q = p.relative(dir);
                    if (blocks.contains(q) && (MC.level.getBlockState(q).getBlock() == Blocks.NETHER_PORTAL) == isNether && done.add(q)) {
                        queue.add(q);
                    }
                }
            }
            String label = Lang.t(isNether ? "Nether portal" : kind == Blocks.END_GATEWAY ? "End gateway" : "End portal");
            this.found.add(new EspModule.Target(box, isNether ? this.netherColor.get() : this.endColor.get(), null, label));
        }
        this.setCount(this.found.size());
    }

    @Override
    public void collect(Vec3 camera, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.found);
    }
}
