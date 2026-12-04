package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.vertex.PoseStack.Pose;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.render.GhostBlocks;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class XRay extends Module {
    private final Setting.Number darkness = this.add(
        new Setting.Number("Darken the rest", "How dark everything else gets, so the blocks stand out", 0.6, 0.0, 0.95)
    );
    private final Setting.Number maxBlocks = this.add(
        new Setting.Number("Max blocks", "Most blocks drawn at once, the nearest ones", 3000.0, 100.0, 50000.0).curved(2.0)
    );
    private final Map<BlockState, GhostBlocks.Mesh> meshes = new HashMap<>();
    private List<GhostBlocks.Entry> entries = List.of();
    private Vec3 builtAt = Vec3.ZERO;
    private long builtTick = Long.MIN_VALUE;

    public XRay() {
        super("X-Ray", "Shows the blocks chosen in Block Search as solid blocks through every wall, and darkens the rest.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        Modules.blockSearch.setActive(true);
    }

    @Override
    public void onReload() {
        this.meshes.clear();
        this.entries = List.of();
        this.builtTick = Long.MIN_VALUE;
    }

    private void rebuild(Vec3 camera) {
        List<EspModule.Target> targets = new ArrayList<>();
        Modules.blockSearch.collect(camera, 0.0F, targets);

        record Found(BlockPos pos, BlockState state, double distSq) {
        }

        List<Found> found = new ArrayList<>();

        for (EspModule.Target t : targets) {
            if (t.key() instanceof BlockPos pos) {
                BlockState state = MC.level.getBlockState(pos);
                if (!state.isAir()) {
                    found.add(new Found(pos, state, pos.distToCenterSqr(camera)));
                }
            }
        }

        found.sort(Comparator.comparingDouble(Found::distSq));
        List<Found> nearest = found.subList(0, Math.min(found.size(), ((Double)this.maxBlocks.get()).intValue()));
        List<GhostBlocks.Entry> list = new ArrayList<>(nearest.size());

        for (int i = nearest.size() - 1; i >= 0; i--) {
            Found f = nearest.get(i);
            GhostBlocks.Mesh mesh = this.meshes.computeIfAbsent(f.state, s -> GhostBlocks.mesh(s, MC.level));
            if (!mesh.isEmpty()) {
                list.add(new GhostBlocks.Entry(f.pos.getX(), f.pos.getY(), f.pos.getZ(), mesh, 63));
            }
        }

        this.entries = list;
        this.builtAt = camera;
        this.builtTick = MC.level.getGameTime();
    }

    public void draw(EspRenderer.Drawer drawer, Pose pose, Vec3 camera, BufferSource buffers) {
        if (MC.level != null) {
            long now = MC.level.getGameTime();
            if (now < this.builtTick || now - this.builtTick >= 10L || camera.distanceToSqr(this.builtAt) > 4.0) {
                this.rebuild(camera);
            }

            drawer.veil(buffers, ((Double)this.darkness.get()).floatValue());
            GhostBlocks.drawThroughWalls(this.entries, drawer, pose, camera, buffers);
        }
    }
}
