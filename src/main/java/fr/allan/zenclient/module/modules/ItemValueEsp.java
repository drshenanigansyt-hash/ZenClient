package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Dropped items labelled with what they are worth at AH prices (PriceBook: learnt by the Auction Flipper and AH Price
 * Tracker), shulker boxes with everything inside. Coloured by worth; cheap ones can be hidden.
 */
public class ItemValueEsp extends EspModule {
    private final Setting.Text minimum = this.add(new Setting.Text("Min value", "Only items worth at least this much (e.g. 10K)", "1K"));
    private final Setting.Bool unknown = this.add(new Setting.Bool("Unpriced items", "Also show items it has no AH price for yet", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks around you", 64.0, 8.0, 256.0));
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final List<Object[]> tags = new ArrayList<>();
    private long ticks;

    public ItemValueEsp() {
        super("Item Value ESP", "Dropped items labelled with what they are worth at AH prices, shulker boxes with all their contents.");
    }

    /** "10K", "1.5M", "2b", "500" → the number; 0 when it can't be read. */
    static double amount(String text) {
        String t = text.trim().toLowerCase(java.util.Locale.ROOT).replace("$", "").replace(",", "").replace(" ", "");
        if (t.isEmpty()) return 0;
        double mult = switch (t.charAt(t.length() - 1)) {
            case 'k' -> 1e3;
            case 'm' -> 1e6;
            case 'b' -> 1e9;
            case 't' -> 1e12;
            default -> 1;
        };
        try {
            return Double.parseDouble(mult == 1 ? t : t.substring(0, t.length() - 1)) * mult;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static int tier(double v) {
        return v >= 1_000_000 ? 0xFFFF4DE0 : v >= 100_000 ? 0xFFFFC23D : v >= 10_000 ? 0xFF5CE07A : 0xFFBFC7D5;
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || ++this.ticks % 5L != 0L) return;
        this.targets.clear();
        this.tags.clear();
        double min = amount(this.minimum.get());
        AABB around = MC.player.getBoundingBox().inflate((Double)this.range.get());
        List<ItemEntity> items = MC.level.getEntitiesOfClass(ItemEntity.class, around);
        items.sort(Comparator.comparingDouble(i -> i.distanceToSqr(MC.player)));
        for (ItemEntity item : items) {
            int[] missing = {0};
            double value = PriceBook.value(item.getItem(), missing);
            boolean priced = value > 0;
            if (priced ? value < min : !this.unknown.get()) continue;
            int color = priced ? tier(value) : 0xFF8890A0;
            String what = item.getItem().getCount() + " " + item.getItem().getHoverName().getString();
            String text = priced ? FlipText.format(value) + (missing[0] > 0 ? "+" : "") + " · " + what : "? · " + what;
            this.targets.add(new EspModule.Target(item.getBoundingBox().inflate(0.1), color, item.getUUID(), null));
            this.tags.add(new Object[]{item.position().add(0, 0.6, 0), text, color});
        }
        this.setCount(this.targets.size());
    }

    @Override
    public void onDisable() {
        this.targets.clear();
        this.tags.clear();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || MC.screen != null) return;
        int n = 0;
        for (Object[] t : this.tags) {
            if (n++ >= 30) break;
            LeakFinder.drawTag(g, (Vec3)t[0], (String)t[1], (Integer)t[2]);
        }
    }
}
