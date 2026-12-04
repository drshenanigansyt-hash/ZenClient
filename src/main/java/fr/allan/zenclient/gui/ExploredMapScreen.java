package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.ExploredMap;
import fr.allan.zenclient.module.modules.Waypoints;
import fr.allan.zenclient.util.Lang;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;

public class ExploredMapScreen extends Screen {
    private static final int TILE_PX = 128;
    private static final int[] ZOOMS = new int[]{1, 2, 4, 8, 16, 32};
    private static final Identifier EMPTY = Identifier.fromNamespaceAndPath("zenclient", "map/empty");
    private final Screen parent;
    private final ExploredMap map;
    private final Long2ObjectOpenHashMap<Identifier> tiles = new Long2ObjectOpenHashMap();
    private double centerX;
    private double centerZ;
    private int zoomIndex = 3;

    public ExploredMapScreen(Screen parent, ExploredMap map) {
        super(Component.literal("Map"));
        this.parent = parent;
        this.map = map;
    }

    @Override
    protected void init() {
        if (this.minecraft.player != null && this.tiles.isEmpty()) {
            this.centerX = this.minecraft.player.getX();
            this.centerZ = this.minecraft.player.getZ();
        }
    }

    private int chunkPx() {
        return ZOOMS[this.zoomIndex];
    }

    private Identifier tile(long key) {
        Identifier id = (Identifier)this.tiles.get(key);
        if (id != null) {
            return id;
        } else {
            id = Identifier.fromNamespaceAndPath("zenclient", "map/tile_" + Long.toHexString(key));
            NativeImage image = new NativeImage(128, 128, true);
            if (!this.paint(image, key)) {
                image.close();
                this.tiles.put(key, EMPTY);
                return EMPTY;
            } else {
                String name = id.toString();
                this.minecraft.getTextureManager().register(id, new DynamicTexture(() -> name, image));
                this.tiles.put(key, id);
                return id;
            }
        }
    }

    private boolean paint(NativeImage image, long tileKey) {
        boolean any = false;
        int tx = ChunkPos.getX(tileKey) * 32;
        int tz = ChunkPos.getZ(tileKey) * 32;
        Long2ObjectOpenHashMap<int[]> chunks = this.map.chunks();
        int n = 4;

        for (int cz = 0; cz < 32; cz++) {
            for (int cx = 0; cx < 32; cx++) {
                int[] colors = (int[])chunks.get(ChunkPos.asLong(tx + cx, tz + cz));
                any |= colors != null;

                for (int sz = 0; sz < n; sz++) {
                    for (int sx = 0; sx < n; sx++) {
                        image.setPixel(cx * n + sx, cz * n + sz, colors == null ? 0 : colors[sz * n + sx]);
                    }
                }
            }
        }

        return any;
    }

    private void refresh() {
        LongSet dirty = this.map.takeDirtyTiles();
        LongIterator var2 = dirty.iterator();

        while (var2.hasNext()) {
            long key = var2.next();
            Identifier id = (Identifier)this.tiles.get(key);
            if (id == EMPTY) {
                this.tiles.remove(key);
            } else if (id != null && this.minecraft.getTextureManager().getTexture(id) instanceof DynamicTexture texture && texture.getPixels() != null) {
                this.paint(texture.getPixels(), key);
                texture.upload();
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        this.refresh();
        g.fill(0, 0, this.width, this.height, -16316916);
        int px = this.chunkPx();
        int tileScreen = 32 * px;
        double left = this.centerX - this.width / 2.0 * 16.0 / px;
        double top = this.centerZ - this.height / 2.0 * 16.0 / px;
        int firstTileX = (int)Math.floor(left / 16.0 / 32.0);
        int firstTileZ = (int)Math.floor(top / 16.0 / 32.0);
        int tilesX = this.width / tileScreen + 2;
        int tilesZ = this.height / tileScreen + 2;

        for (int tz = firstTileZ; tz < firstTileZ + tilesZ; tz++) {
            for (int tx = firstTileX; tx < firstTileX + tilesX; tx++) {
                int sx = (int)Math.round((tx * 32 * 16 - left) * px / 16.0);
                int sy = (int)Math.round((tz * 32 * 16 - top) * px / 16.0);
                Identifier id = this.tile(ChunkPos.asLong(tx, tz));
                if (id != EMPTY) {
                    g.blit(RenderPipelines.GUI_TEXTURED, id, sx, sy, 0.0F, 0.0F, tileScreen, tileScreen, 128, 128, 128, 128);
                }
            }
        }

        if (Modules.chunkCache != null && Modules.chunkCache.isActive()) {
            Long2IntMap marks = Modules.chunkCache.mapMarkers(this.map.dimension());
            for (Long2IntMap.Entry e : marks.long2IntEntrySet()) {
                double worldX = ChunkPos.getX(e.getLongKey()) * 16 + 8;
                double worldZ = ChunkPos.getZ(e.getLongKey()) * 16 + 8;
                int cxs = (int)Math.round((worldX - left) * px / 16.0);
                int czs = (int)Math.round((worldZ - top) * px / 16.0);
                if (cxs >= -4 && czs >= -4 && cxs <= this.width + 4 && czs <= this.height + 4) {
                    g.fill(cxs - 2, czs - 2, cxs + 2, czs + 2, 0xCC000000);
                    g.fill(cxs - 1, czs - 1, cxs + 1, czs + 1, e.getIntValue() | 0xFF000000);
                }
            }
        }

        if (Modules.waypoints != null) {
            for (Waypoints.Waypoint w : Modules.waypoints.all()) {
                if (w.dimension.equals(this.map.dimension())) {
                    int wx = (int)Math.round((w.x - left) * px / 16.0);
                    int wz = (int)Math.round((w.z - top) * px / 16.0);
                    g.fill(wx - 2, wz - 2, wx + 3, wz + 3, w.color | 0xFF000000);
                    g.drawString(this.font, w.name, wx + 5, wz - 4, w.color | 0xFF000000);
                }
            }
        }

        if (this.minecraft.player != null) {
            int ux = (int)Math.round((this.minecraft.player.getX() - left) * px / 16.0);
            int uz = (int)Math.round((this.minecraft.player.getZ() - top) * px / 16.0);
            double yaw = Math.toRadians(this.minecraft.player.getYRot());

            for (int i = 0; i <= 6; i++) {
                int ax = ux - (int)Math.round(Math.sin(yaw) * i);
                int az = uz + (int)Math.round(Math.cos(yaw) * i);
                g.fill(ax - 1, az - 1, ax + 2, az + 2, i == 6 ? t.accent2 | 0xFF000000 : -1);
            }
        }

        Draw.gradientV(g, 0, 0, this.width, 22, -536870912, 0);
        String title = Lang.f("MAP  -  %s  -  %d chunks", this.map.dimension(), this.map.chunks().size());
        g.drawString(this.font, title, 8, 6, t.accent | 0xFF000000);
        int bx = (int)Math.floor(left + mx * 16.0 / px);
        int bz = (int)Math.floor(top + my * 16.0 / px);
        String where = "X " + bx + "  Z " + bz;
        g.drawString(this.font, where, this.width - 8 - this.font.width(where), 6, t.text);
        g.drawString(this.font, Lang.t("Drag: move   Wheel: zoom   Space: back to you   Esc: close"), 8, this.height - 12, t.textDim | 0xFF000000);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        this.centerX = this.centerX - dx * 16.0 / this.chunkPx();
        this.centerZ = this.centerZ - dy * 16.0 / this.chunkPx();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        this.zoomIndex = Math.max(0, Math.min(ZOOMS.length - 1, this.zoomIndex + (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 32 && this.minecraft.player != null) {
            this.centerX = this.minecraft.player.getX();
            this.centerZ = this.minecraft.player.getZ();
            return true;
        } else {
            return super.keyPressed(event);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        ObjectIterator var1 = this.tiles.values().iterator();

        while (var1.hasNext()) {
            Identifier id = (Identifier)var1.next();
            if (id != EMPTY) {
                this.minecraft.getTextureManager().release(id);
            }
        }

        this.tiles.clear();
        super.removed();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}
