package fr.allan.zenclient.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

public final class GhostBlocks {
    private static final RenderType TYPE = RenderType.create(
        "zenclient_ghost_blocks",
        RenderSetup.builder(RenderPipelines.TRANSLUCENT_MOVING_BLOCK)
            .useLightmap()
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS, RenderTypes.MOVING_BLOCK_SAMPLER)
            .createRenderSetup()
    );
    private static final RenderPipeline THROUGH_WALLS_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("zenclient", "pipeline/xray_blocks"))
        .withVertexShader("core/rendertype_translucent_moving_block")
        .withFragmentShader("core/rendertype_translucent_moving_block")
        .withSampler("Sampler0")
        .withSampler("Sampler2")
        .withBlend(BlendFunction.TRANSLUCENT)
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false)
        .withVertexFormat(DefaultVertexFormat.BLOCK, Mode.QUADS)
        .build();
    private static final RenderType THROUGH_WALLS = RenderType.create(
        "zenclient_xray_blocks",
        RenderSetup.builder(THROUGH_WALLS_PIPELINE)
            .useLightmap()
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS, RenderTypes.MOVING_BLOCK_SAMPLER)
            .createRenderSetup()
    );
    private static final float MIN_PIXELS = 3.0F;
    private static final Direction[] SIDES = Direction.values();

    private GhostBlocks() {
    }

    public static GhostBlocks.Mesh mesh(BlockState state, ClientLevel level) {
        GhostBlocks.Mesh mesh = new GhostBlocks.Mesh();
        Minecraft mc = Minecraft.getInstance();
        List<BlockModelPart> parts = state.getRenderShape() == RenderShape.MODEL
            ? mc.getBlockRenderer().getBlockModel(state).collectParts(RandomSource.create(42L))
            : List.of();

        for (int side = 0; side < 7; side++) {
            Direction direction = side < 6 ? SIDES[side] : null;
            List<BakedQuad> list = new ArrayList<>();

            for (BlockModelPart part : parts) {
                list.addAll(part.getQuads(direction));
            }

            mesh.quads[side] = list.toArray(new BakedQuad[0]);
            mesh.colors[side] = new int[list.size()];

            for (int i = 0; i < list.size(); i++) {
                BakedQuad quad = list.get(i);
                int tint = quad.isTinted() ? mc.getBlockColors().getColor(state, (BlockAndTintGetter)null, (BlockPos)null, quad.tintIndex()) : -1;
                float shade = level.getShade(quad.direction(), quad.shade());
                int r = (int)((tint >> 16 & 0xFF) * shade);
                int g = (int)((tint >> 8 & 0xFF) * shade);
                int b = (int)((tint & 0xFF) * shade);
                mesh.colors[side][i] = r << 16 | g << 8 | b;
            }

            mesh.empty = mesh.empty & list.isEmpty();
        }

        return mesh;
    }

    static void draw(List<GhostBlocks.Entry> entries, float opacity, EspRenderer.Drawer drawer, Pose pose, Vec3 camera, BufferSource buffers) {
        drawEntries(entries, opacity, TYPE, true, drawer, pose, camera, buffers);
    }

    public static void drawThroughWalls(List<GhostBlocks.Entry> entries, EspRenderer.Drawer drawer, Pose pose, Vec3 camera, BufferSource buffers) {
        drawEntries(entries, 1.0F, THROUGH_WALLS, false, drawer, pose, camera, buffers);
    }

    private static void drawEntries(
        List<GhostBlocks.Entry> entries,
        float opacity,
        RenderType type,
        boolean onlyEmpty,
        EspRenderer.Drawer drawer,
        Pose pose,
        Vec3 camera,
        BufferSource buffers
    ) {
        ClientLevel level = Minecraft.getInstance().level;
        if (!entries.isEmpty() && level != null) {
            VertexConsumer consumer = buffers.getBuffer(type);
            float[] turn = new float[9];
            Matrix4f m = pose.pose();
            turn[0] = m.m00();
            turn[1] = m.m10();
            turn[2] = m.m20();
            turn[3] = m.m01();
            turn[4] = m.m11();
            turn[5] = m.m21();
            turn[6] = m.m02();
            turn[7] = m.m12();
            turn[8] = m.m22();
            int alpha = Math.max(0, Math.min(255, Math.round(opacity * 255.0F))) << 24;
            MutableBlockPos pos = new MutableBlockPos();

            for (GhostBlocks.Entry e : entries) {
                if (!(drawer.sizeOnScreen(e.x + 0.5, e.y + 0.5, e.z + 0.5, 0.9F, 1.0F) < 3.0F)
                    && (!onlyEmpty || level.getBlockState(pos.set(e.x, e.y, e.z)).canBeReplaced())) {
                    float tx = (float)(e.x - camera.x);
                    float ty = (float)(e.y - camera.y);
                    float tz = (float)(e.z - camera.z);
                    GhostBlocks.Mesh mesh = e.mesh;
                    if ((e.sides & 1) != 0 && camera.y < e.y) {
                        emit(consumer, mesh, 0, alpha, tx, ty, tz, turn);
                    }

                    if ((e.sides & 2) != 0 && camera.y > e.y + 1) {
                        emit(consumer, mesh, 1, alpha, tx, ty, tz, turn);
                    }

                    if ((e.sides & 4) != 0 && camera.z < e.z) {
                        emit(consumer, mesh, 2, alpha, tx, ty, tz, turn);
                    }

                    if ((e.sides & 8) != 0 && camera.z > e.z + 1) {
                        emit(consumer, mesh, 3, alpha, tx, ty, tz, turn);
                    }

                    if ((e.sides & 16) != 0 && camera.x < e.x) {
                        emit(consumer, mesh, 4, alpha, tx, ty, tz, turn);
                    }

                    if ((e.sides & 32) != 0 && camera.x > e.x + 1) {
                        emit(consumer, mesh, 5, alpha, tx, ty, tz, turn);
                    }

                    emit(consumer, mesh, 6, alpha, tx, ty, tz, turn);
                }
            }

            buffers.endBatch();
        }
    }

    private static void emit(VertexConsumer consumer, GhostBlocks.Mesh mesh, int side, int alpha, float tx, float ty, float tz, float[] t) {
        BakedQuad[] quads = mesh.quads[side];
        int[] colors = mesh.colors[side];

        for (int i = 0; i < quads.length; i++) {
            BakedQuad quad = quads[i];
            int color = alpha | colors[i];
            Vector3fc n = quad.direction().getUnitVec3f();
            float nx = t[0] * n.x() + t[1] * n.y() + t[2] * n.z();
            float ny = t[3] * n.x() + t[4] * n.y() + t[5] * n.z();
            float nz = t[6] * n.x() + t[7] * n.y() + t[8] * n.z();

            for (int v = 0; v < 4; v++) {
                Vector3fc p = quad.position(v);
                float x = p.x() + tx;
                float y = p.y() + ty;
                float z = p.z() + tz;
                long uv = quad.packedUV(v);
                consumer.addVertex(
                    t[0] * x + t[1] * y + t[2] * z,
                    t[3] * x + t[4] * y + t[5] * z,
                    t[6] * x + t[7] * y + t[8] * z,
                    color,
                    UVPair.unpackU(uv),
                    UVPair.unpackV(uv),
                    OverlayTexture.NO_OVERLAY,
                    15728880,
                    nx,
                    ny,
                    nz
                );
            }
        }
    }

    public record Entry(int x, int y, int z, GhostBlocks.Mesh mesh, int sides) {
    }

    public static final class Mesh {
        private final BakedQuad[][] quads = new BakedQuad[7][];
        private final int[][] colors = new int[7][];
        private boolean empty = true;

        public boolean isEmpty() {
            return this.empty;
        }
    }
}
