package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class ItemEsp extends EspModule {
    private static final int MAX_LABELS = 60;
    private final Setting.ItemList filter = this.add(new Setting.ItemList("Only these items", "Click to choose the items to show. None picked: every item"));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 64.0, 8.0, 1024.0).curved(2.0));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the name and count above each item", true));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -1680129));
    private String parsedFilter;
    private String[] words = new String[0];

    public ItemEsp() {
        super("Item ESP", "Highlights items on the ground through walls, with their name and count.");
    }

    private boolean wanted(ItemStack stack) {
        String text = String.join(",", this.filter.paths());
        if (!text.equals(this.parsedFilter)) {
            this.parsedFilter = text;
            this.words = text.isEmpty() ? new String[0] : text.split(",");
        }

        if (this.words.length == 0) {
            return true;
        }

        // the picked items exactly (picking Diamond does not also show diamond tools)
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();

        for (String word : this.words) {
            if (!word.isEmpty() && id.equals(word)) {
                return true;
            }
        }

        return false;
    }

    private List<ItemEntity> visibleItems(Vec3 cameraPos) {
        List<ItemEntity> items = new ArrayList<>();
        if (MC.level == null) {
            return items;
        }

        double maxSq = (Double)this.range.get() * (Double)this.range.get();

        for (Entity e : MC.level.entitiesForRendering()) {
            if (e instanceof ItemEntity item && e.distanceToSqr(cameraPos) <= maxSq && this.wanted(item.getItem())) {
                items.add(item);
            }
        }

        items.sort(Comparator.comparingDouble(itemx -> itemx.distanceToSqr(cameraPos)));
        return items;
    }

    private static String label(ItemEntity item) {
        ItemStack stack = item.getItem();
        String var10000 = stack.getHoverName().getString();
        return var10000 + (stack.getCount() > 1 ? " x" + stack.getCount() : "");
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        for (ItemEntity item : this.visibleItems(cameraPos)) {
            double dx = item.xOld + (item.getX() - item.xOld) * tickDelta - item.getX();
            double dy = item.yOld + (item.getY() - item.yOld) * tickDelta - item.getY();
            double dz = item.zOld + (item.getZ() - item.zOld) * tickDelta - item.getZ();
            out.add(new EspModule.Target(item.getBoundingBox().move(dx, dy, dz).inflate(0.1), (Integer)this.color.get(), item.getUUID(), label(item)));
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.labels.get() && MC.level != null && MC.player != null && !MC.options.hideGui && MC.screen == null) {
            float tickDelta = tracker.getGameTimeDeltaPartialTick(false);
            List<ItemEntity> items = this.visibleItems(EspRenderer.lastCameraPos);
            List<ItemEntity> nearest = items.subList(0, Math.min(60, items.size()));
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (int i = nearest.size() - 1; i >= 0; i--) {
                ItemEntity item = nearest.get(i);
                double x = item.xOld + (item.getX() - item.xOld) * tickDelta;
                double y = item.yOld + (item.getY() - item.yOld) * tickDelta;
                double z = item.zOld + (item.getZ() - item.zOld) * tickDelta;
                float[] screen = EspRenderer.project(new Vec3(x, y + 0.75, z), g.guiWidth(), g.guiHeight());
                if (screen != null) {
                    String text = label(item);
                    int w = font.width(text);
                    g.pose().pushMatrix();
                    g.pose().translate(screen[0], screen[1]);
                    g.pose().scale(0.8F, 0.8F);
                    g.fill(-w / 2 - 3, -2, w / 2 + 3, 9, -1341124584);
                    g.fill(-w / 2 - 3, 9, w / 2 + 3, 10, (Integer)this.color.get());
                    g.drawString(font, text, -w / 2, 0, t.headerText);
                    g.pose().popMatrix();
                }
            }
        }
    }
}
