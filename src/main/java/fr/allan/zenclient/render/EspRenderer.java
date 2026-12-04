package fr.allan.zenclient.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.module.modules.EspLook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

public final class EspRenderer {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("zenclient", "pipeline/esp_lines"))
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false)
        .withBlend(BlendFunction.TRANSLUCENT)
        .build();
    private static final RenderType LINES = RenderType.create("zenclient_esp_lines", RenderSetup.builder(PIPELINE).createRenderSetup());
    private static final RenderPipeline DEPTH_PIPELINE = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("zenclient", "pipeline/depth_lines"))
        .withDepthWrite(false)
        .withBlend(BlendFunction.TRANSLUCENT)
        .build();
    private static final RenderType DEPTH_LINES = RenderType.create("zenclient_depth_lines", RenderSetup.builder(DEPTH_PIPELINE).createRenderSetup());
    private static final RenderType FILL = RenderType.create("zenclient_fill", RenderSetup.builder(RenderPipelines.DEBUG_QUADS).createRenderSetup());
    private static final int SELECTION_FILL = 872408668;
    private static final RenderPipeline THROUGH_PIPELINE = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("zenclient", "pipeline/through_walls_fill"))
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withCull(false)
        .build();
    private static final RenderType THROUGH = RenderType.create("zenclient_through_fill", RenderSetup.builder(THROUGH_PIPELINE).createRenderSetup());
    private static final float NEAR = 0.1F;
    private static final float CROSS_BELOW = 4.0F;
    private static final float STROKE_BELOW = 1.5F;
    private static ByteBufferBuilder builder = new ByteBufferBuilder(4194304);
    private static BufferSource BUFFERS = MultiBufferSource.immediate(builder);
    public static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    public static Vec3 lastCameraPos = Vec3.ZERO;
    public static boolean hasView;

    private EspRenderer() {
    }

    public static int alpha(int color, float factor) {
        int a = Math.round((color >>> 24) * Math.max(0.0F, Math.min(1.0F, factor)));
        return a << 24 | color & 16777215;
    }

    public static float[] project(Vec3 world, int guiWidth, int guiHeight) {
        if (!hasView) {
            return null;
        }

        Vector4f v = new Vector4f((float)(world.x - lastCameraPos.x), (float)(world.y - lastCameraPos.y), (float)(world.z - lastCameraPos.z), 1.0F);
        VIEW_PROJECTION.transform(v);
        if (v.w <= 0.05F) {
            return null;
        }

        float ndcX = v.x / v.w;
        float ndcY = v.y / v.w;
        return new float[]{(ndcX * 0.5F + 0.5F) * guiWidth, (1.0F - (ndcY * 0.5F + 0.5F)) * guiHeight};
    }

    public static void reset() {
        try {
            builder.close();
        } catch (RuntimeException var1) {
        }

        builder = new ByteBufferBuilder(4194304);
        BUFFERS = MultiBufferSource.immediate(builder);
    }

    public static void render(Pose pose, Vec3 cameraPos) {
        boolean anyEsp = Modules.ESPS.stream().anyMatch(Module::isActive);
        boolean anyDrawable = Modules.DRAWABLES.stream().anyMatch(WorldDrawable::isActive);
        boolean rings = Modules.jumpCircles != null && Modules.jumpCircles.isActive() || Modules.targetGlow != null && Modules.targetGlow.isActive();
        boolean anyEffect = Modules.cosmetics.isActive() || Modules.ambience.isActive() || rings;
        if (anyEsp || anyDrawable || anyEffect) {
            float tickDelta = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            EspRenderer.Drawer drawer = new EspRenderer.Drawer(pose, cameraPos, 2.0F);
            if (Modules.ambience.isActive()) {
                Modules.ambience.drawSky(drawer, BUFFERS.getBuffer(FILL), tickDelta);
                BUFFERS.endBatch();
            }

            if (Modules.xray.isActive()) {
                Modules.xray.draw(drawer, pose, cameraPos, BUFFERS);
            }

            if (Modules.caveFinder.isActive()) {
                Modules.caveFinder.drawFaces(drawer, BUFFERS.getBuffer(THROUGH));
                BUFFERS.endBatch();
            }

            if (Modules.schematicBuilder.isActive()) {
                GhostBlocks.draw(Modules.schematicBuilder.ghostBlocks(), Modules.schematicBuilder.ghostOpacity(), drawer, pose, cameraPos, BUFFERS);
            }

            if (Modules.stashFinder.isActive()) {
                GhostBlocks.draw(Modules.stashFinder.snapshotGhosts(cameraPos), Modules.stashFinder.snapshotOpacity(), drawer, pose, cameraPos, BUFFERS);
            }

            AABB selection = Modules.schematicBuilder.isActive() ? Modules.schematicBuilder.selectionBox() : null;
            if (selection != null) {
                drawer.fill(BUFFERS.getBuffer(FILL), selection.inflate(0.01), 872408668);
                BUFFERS.endBatch();
            }

            if (Modules.lightOverlay.isActive()) {
                drawer.consumer = BUFFERS.getBuffer(DEPTH_LINES);
                Modules.lightOverlay.drawMarks(drawer);
                BUFFERS.endBatch();
            }

            if (Modules.cosmetics.isActive()) {
                drawer.consumer = BUFFERS.getBuffer(DEPTH_LINES);
                Modules.cosmetics.draw(drawer, tickDelta);
                BUFFERS.endBatch();
            }

            if (rings) {
                drawer.consumer = BUFFERS.getBuffer(DEPTH_LINES);
                if (Modules.jumpCircles.isActive()) {
                    fr.allan.zenclient.util.Safe.run(Modules.jumpCircles, "world drawing", () -> Modules.jumpCircles.draw(drawer, tickDelta));
                }
                if (Modules.targetGlow.isActive()) {
                    fr.allan.zenclient.util.Safe.run(Modules.targetGlow, "world drawing", () -> Modules.targetGlow.draw(drawer, tickDelta));
                }
                BUFFERS.endBatch();
            }

            EspLook look = Modules.espLook;
            look.startFrame();
            EspLook.Style style = look.style();
            boolean gradient = look.gradientTracers();
            List<EspModule> drawn = new ArrayList<>();
            List<List<EspModule.Target>> found = new ArrayList<>();

            for (EspModule esp : Modules.ESPS) {
                if (esp.isActive()) {
                    List<EspModule.Target> targets = new ArrayList<>();
                    long zcPerf = fr.allan.zenclient.util.Perf.start();
                    fr.allan.zenclient.util.Safe.run(esp, "ESP", () -> esp.collect(cameraPos, tickDelta, targets));
                    fr.allan.zenclient.util.Perf.stop(esp.name, zcPerf);
                    if (!esp.isActive()) {
                        continue; // it just failed and switched off
                    }
                    esp.setCount(targets.size());
                    Modules.notifications.onTargets(esp, targets, cameraPos);
                    drawn.add(esp);
                    found.add(targets);
                }
            }

            if (style == EspLook.Style.FILLED || style == EspLook.Style.GLOW) {
                VertexConsumer sheets = BUFFERS.getBuffer(THROUGH);
                float opacity = look.fillOpacity() * (style == EspLook.Style.GLOW ? 0.6F : 1.0F);

                for (int i = 0; i < drawn.size(); i++) {
                    if ((Boolean)drawn.get(i).boxes.get()) {
                        for (EspModule.Target t : found.get(i)) {
                            AABB b = t.box();
                            float radius = (float)(b.getSize() * 0.9) + 0.5F;
                            if (drawer.sizeOnScreen((b.minX + b.maxX) * 0.5, (b.minY + b.maxY) * 0.5, (b.minZ + b.maxZ) * 0.5, radius, 1.0F) >= 0.0F) {
                                drawer.fill(sheets, b, alpha(t.color(), opacity * look.fade(t.key())));
                            }
                        }
                    }
                }

                BUFFERS.endBatch();
            }

            drawer.consumer = BUFFERS.getBuffer(LINES);

            for (int i = 0; i < drawn.size(); i++) {
                EspModule esp = drawn.get(i);
                boolean tracers = Modules.tracers.appliesTo(esp);

                for (EspModule.Target t : found.get(i)) {
                    int color = alpha(t.color(), look.fade(t.key()));
                    if ((Boolean)esp.boxes.get()) {
                        switch (style) {
                            case CORNERS:
                                drawer.corners(t.box(), color);
                                break;
                            case GLOW:
                                drawer.box(t.box(), color);
                                drawer.box(t.box().inflate(0.04), alpha(color, 0.45F));
                                drawer.box(t.box().inflate(0.09), alpha(color, 0.2F));
                                break;
                            default:
                                drawer.box(t.box(), color);
                        }
                    }

                    if (tracers) {
                        if (gradient) {
                            drawer.gradientTracer(t.box().getCenter(), color);
                        } else {
                            drawer.tracer(t.box().getCenter(), color);
                        }
                    }
                }
            }

            for (WorldDrawable drawable : Modules.DRAWABLES) {
                if (drawable.isActive()) {
                    long zcPerf = fr.allan.zenclient.util.Perf.start();
                    fr.allan.zenclient.util.Safe.run((fr.allan.zenclient.module.Module)drawable, "world drawing", () -> drawable.draw(drawer));
                    fr.allan.zenclient.util.Perf.stop(((fr.allan.zenclient.module.Module)drawable).name, zcPerf);
                }
            }

            BUFFERS.endBatch();
        }
    }

    public static final class Drawer {
        private final Pose pose;
        private VertexConsumer consumer;
        public final Vec3 cameraPos;
        public final float lineWidth;
        private final Vec3 tracerStart;
        private final float xx;
        private final float xy;
        private final float xz;
        private final float xw;
        private final float yx;
        private final float yy;
        private final float yz;
        private final float yw;
        private final float wx;
        private final float wy;
        private final float wz;
        private final float ww;
        private final float xNorm;
        private final float yNorm;
        private final float wNorm;
        private final float halfScreenHeight;

        Drawer(Pose pose, Vec3 cameraPos, float lineWidth) {
            this.pose = pose;
            this.cameraPos = cameraPos;
            this.lineWidth = lineWidth;
            Vector3fc forward = Minecraft.getInstance().gameRenderer.getMainCamera().forwardVector();
            this.tracerStart = cameraPos.add(forward.x(), forward.y(), forward.z());
            Matrix4f m = EspRenderer.VIEW_PROJECTION;
            this.xx = m.m00();
            this.xy = m.m10();
            this.xz = m.m20();
            this.xw = m.m30();
            this.yx = m.m01();
            this.yy = m.m11();
            this.yz = m.m21();
            this.yw = m.m31();
            this.wx = m.m03();
            this.wy = m.m13();
            this.wz = m.m23();
            this.ww = m.m33();
            this.xNorm = (float)Math.sqrt(this.xx * this.xx + this.xy * this.xy + this.xz * this.xz);
            this.yNorm = (float)Math.sqrt(this.yx * this.yx + this.yy * this.yy + this.yz * this.yz);
            this.wNorm = (float)Math.sqrt(this.wx * this.wx + this.wy * this.wy + this.wz * this.wz);
            this.halfScreenHeight = Minecraft.getInstance().getWindow().getHeight() * 0.5F;
        }

        public void line(double x1, double y1, double z1, double x2, double y2, double z2, int color) {
            this.line(x1, y1, z1, x2, y2, z2, color, color);
        }

        public void line(double x1, double y1, double z1, double x2, double y2, double z2, int from, int to) {
            float ax = (float)(x1 - this.cameraPos.x);
            float ay = (float)(y1 - this.cameraPos.y);
            float az = (float)(z1 - this.cameraPos.z);
            float bx = (float)(x2 - this.cameraPos.x);
            float by = (float)(y2 - this.cameraPos.y);
            float bz = (float)(z2 - this.cameraPos.z);
            if (EspRenderer.hasView) {
                float aw = this.wx * ax + this.wy * ay + this.wz * az + this.ww;
                float bw = this.wx * bx + this.wy * by + this.wz * bz + this.ww;
                if (aw < 0.1F && bw < 0.1F) {
                    return;
                }

                if (aw < 0.1F) {
                    float t = (0.1F - aw) / (bw - aw);
                    ax += (bx - ax) * t;
                    ay += (by - ay) * t;
                    az += (bz - az) * t;
                } else if (bw < 0.1F) {
                    float t = (0.1F - bw) / (aw - bw);
                    bx += (ax - bx) * t;
                    by += (ay - by) * t;
                    bz += (az - bz) * t;
                }
            }

            float dx = bx - ax;
            float dy = by - ay;
            float dz = bz - az;
            float len = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (!(len < 1.0E-6F)) {
                dx /= len;
                dy /= len;
                dz /= len;
                this.consumer.addVertex(this.pose, ax, ay, az).setColor(from).setNormal(this.pose, dx, dy, dz).setLineWidth(this.lineWidth);
                this.consumer.addVertex(this.pose, bx, by, bz).setColor(to).setNormal(this.pose, dx, dy, dz).setLineWidth(this.lineWidth);
            }
        }

        public void relative(VertexConsumer sheets, float x, float y, float z, int color) {
            sheets.addVertex(this.pose, x, y, z).setColor(color);
        }

        public void tracer(Vec3 target, int color) {
            this.line(this.tracerStart.x, this.tracerStart.y, this.tracerStart.z, target.x, target.y, target.z, color);
        }

        public void gradientTracer(Vec3 target, int color) {
            this.line(this.tracerStart.x, this.tracerStart.y, this.tracerStart.z, target.x, target.y, target.z, EspRenderer.alpha(color, 0.12F), color);
        }

        public void veil(BufferSource buffers, float alpha) {
            if (!(alpha <= 0.0F)) {
                Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
                Vector3fc f = camera.forwardVector();
                Vector3fc u = camera.upVector();
                Vector3fc l = camera.leftVector();
                int color = Math.round(Math.min(1.0F, alpha) * 255.0F) << 24;
                VertexConsumer sheet = buffers.getBuffer(EspRenderer.THROUGH);
                float d = 0.5F;
                float s = 8.0F;
                float[][] corners = new float[][]{{1.0F, 1.0F}, {-1.0F, 1.0F}, {-1.0F, -1.0F}, {1.0F, -1.0F}};

                for (float[] c : corners) {
                    sheet.addVertex(
                            this.pose,
                            f.x() * d + (l.x() * c[0] + u.x() * c[1]) * s,
                            f.y() * d + (l.y() * c[0] + u.y() * c[1]) * s,
                            f.z() * d + (l.z() * c[0] + u.z() * c[1]) * s
                        )
                        .setColor(color);
                }

                buffers.endBatch();
            }
        }

        public void face(VertexConsumer sheets, int x, int y, int z, int side, int color) {
            float x1 = (float)(x - this.cameraPos.x);
            float y1 = (float)(y - this.cameraPos.y);
            float z1 = (float)(z - this.cameraPos.z);
            float x2 = x1 + 1.0F;
            float y2 = y1 + 1.0F;
            float z2 = z1 + 1.0F;

            float[] q = switch (side) {
                case 0 -> new float[]{x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2};
                case 1 -> new float[]{x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1};
                case 2 -> new float[]{x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1};
                case 3 -> new float[]{x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2};
                case 4 -> new float[]{x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1};
                default -> new float[]{x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2};
            };

            for (int i = 0; i < 12; i += 3) {
                sheets.addVertex(this.pose, q[i], q[i + 1], q[i + 2]).setColor(color);
            }
        }

        void fill(VertexConsumer sheets, AABB b, int color) {
            float x1 = (float)(b.minX - this.cameraPos.x);
            float y1 = (float)(b.minY - this.cameraPos.y);
            float z1 = (float)(b.minZ - this.cameraPos.z);
            float x2 = (float)(b.maxX - this.cameraPos.x);
            float y2 = (float)(b.maxY - this.cameraPos.y);
            float z2 = (float)(b.maxZ - this.cameraPos.z);
            float[][] faces = new float[][]{
                {x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2},
                {x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1},
                {x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1},
                {x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2},
                {x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1},
                {x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2}
            };

            for (float[] f : faces) {
                for (int i = 0; i < 12; i += 3) {
                    sheets.addVertex(this.pose, f[i], f[i + 1], f[i + 2]).setColor(color);
                }
            }
        }

        public float sizeOnScreen(double x, double y, double z, float radius, float size) {
            if (!EspRenderer.hasView) {
                return Float.MAX_VALUE;
            } else {
                float cx = (float)(x - this.cameraPos.x);
                float cy = (float)(y - this.cameraPos.y);
                float cz = (float)(z - this.cameraPos.z);
                float w = this.wx * cx + this.wy * cy + this.wz * cz + this.ww;
                if (w < -radius * this.wNorm) {
                    return -1.0F;
                } else {
                    float sx = this.xx * cx + this.xy * cy + this.xz * cz + this.xw;
                    float sy = this.yx * cx + this.yy * cy + this.yz * cz + this.yw;
                    if (!(Math.abs(sx) - w > radius * (this.xNorm + this.wNorm)) && !(Math.abs(sy) - w > radius * (this.yNorm + this.wNorm))) {
                        return w > radius ? size * this.yNorm / w * this.halfScreenHeight : Float.MAX_VALUE;
                    } else {
                        return -1.0F;
                    }
                }
            }
        }

        public void box(AABB b, int color) {
            if (!this.simplified(b, color)) {
                this.edges(b, color);
            }
        }

        public void corners(AABB b, int color) {
            if (!this.simplified(b, color)) {
                double lx = (b.maxX - b.minX) * 0.25;
                double ly = (b.maxY - b.minY) * 0.25;
                double lz = (b.maxZ - b.minZ) * 0.25;

                for (int i = 0; i < 8; i++) {
                    double x = (i & 1) == 0 ? b.minX : b.maxX;
                    double y = (i & 2) == 0 ? b.minY : b.maxY;
                    double z = (i & 4) == 0 ? b.minZ : b.maxZ;
                    double sx = (i & 1) == 0 ? lx : -lx;
                    double sy = (i & 2) == 0 ? ly : -ly;
                    double sz = (i & 4) == 0 ? lz : -lz;
                    this.line(x, y, z, x + sx, y, z, color);
                    this.line(x, y, z, x, y + sy, z, color);
                    this.line(x, y, z, x, y, z + sz, color);
                }
            }
        }

        private boolean simplified(AABB b, int color) {
            if (EspRenderer.hasView) {
                double midX = (b.minX + b.maxX) * 0.5;
                double midY = (b.minY + b.maxY) * 0.5;
                double midZ = (b.minZ + b.maxZ) * 0.5;
                float cx = (float)(midX - this.cameraPos.x);
                float cy = (float)(midY - this.cameraPos.y);
                float cz = (float)(midZ - this.cameraPos.z);
                double sx = b.maxX - b.minX;
                double sy = b.maxY - b.minY;
                double sz = b.maxZ - b.minZ;
                float radius = (float)(Math.sqrt(sx * sx + sy * sy + sz * sz) * 0.5) + 0.5F;
                float w = this.wx * cx + this.wy * cy + this.wz * cz + this.ww;
                if (w < -radius * this.wNorm) {
                    return true;
                }

                float x = this.xx * cx + this.xy * cy + this.xz * cz + this.xw;
                float y = this.yx * cx + this.yy * cy + this.yz * cz + this.yw;
                if (Math.abs(x) - w > radius * (this.xNorm + this.wNorm) || Math.abs(y) - w > radius * (this.yNorm + this.wNorm)) {
                    return true;
                }

                if (w > radius) {
                    float pixels = (float)Math.max(sx, Math.max(sy, sz)) * this.yNorm / w * this.halfScreenHeight;
                    if (pixels < 1.5F) {
                        this.line(midX, b.minY, midZ, midX, b.maxY, midZ, color);
                        return true;
                    }

                    if (pixels < 4.0F) {
                        this.line(b.minX, midY, midZ, b.maxX, midY, midZ, color);
                        this.line(midX, b.minY, midZ, midX, b.maxY, midZ, color);
                        this.line(midX, midY, b.minZ, midX, midY, b.maxZ, color);
                        return true;
                    }
                }
            }

            return false;
        }

        private void edges(AABB b, int color) {
            this.line(b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ, color);
            this.line(b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ, color);
            this.line(b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ, color);
            this.line(b.minX, b.minY, b.maxZ, b.minX, b.minY, b.minZ, color);
            this.line(b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ, color);
            this.line(b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ, color);
            this.line(b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ, color);
            this.line(b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ, color);
            this.line(b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ, color);
            this.line(b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ, color);
            this.line(b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ, color);
            this.line(b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ, color);
        }
    }
}
