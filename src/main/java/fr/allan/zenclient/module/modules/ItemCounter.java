package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** Icons with counts for the consumables PvP players care about. Counted in onTick, drawn from cached icons. */
public class ItemCounter extends Module {
    private static final int N = 8;
    private final Setting.Bool totems = this.add(new Setting.Bool("Totems", "Count totems of undying", true));
    private final Setting.Bool crystals = this.add(new Setting.Bool("Crystals", "Count end crystals", true));
    private final Setting.Bool pearls = this.add(new Setting.Bool("Pearls", "Count ender pearls", true));
    private final Setting.Bool apples = this.add(new Setting.Bool("Golden apples", "Count golden apples (normal and enchanted)", true));
    private final Setting.Bool healing = this.add(new Setting.Bool("Healing potions", "Count splash potions of Healing", true));
    private final Setting.Bool obsidian = this.add(new Setting.Bool("Obsidian", "Count obsidian", true));
    private final Setting.Bool xp = this.add(new Setting.Bool("XP bottles", "Count experience bottles", false));
    private final Setting.Bool hideZero = this.add(new Setting.Bool("Hide zero", "Hide an item when you have none", false));
    private final Setting.Choice<ItemCounter.Layout> layout = this.add(
        new Setting.Choice<>("Layout", "Icons in a row or in a column", ItemCounter.Layout.HORIZONTAL)
    );

    private final ItemStack[] icons = new ItemStack[N];
    private final int[] counts = new int[N];
    private final String[] countText = new String[N];
    private final int[] shownIdx = new int[N];
    private int shownN;

    public ItemCounter() {
        super("Item Counter", "Icons with the number of totems, crystals, pearls, apples, potions and more you carry.", Category.HUD);
        this.icons[0] = new ItemStack(Items.TOTEM_OF_UNDYING);
        this.icons[1] = new ItemStack(Items.END_CRYSTAL);
        this.icons[2] = new ItemStack(Items.ENDER_PEARL);
        this.icons[3] = new ItemStack(Items.GOLDEN_APPLE);
        this.icons[4] = healingIcon();
        this.icons[5] = new ItemStack(Items.OBSIDIAN);
        this.icons[6] = new ItemStack(Items.EXPERIENCE_BOTTLE);
        // slot 7 unused spare
        this.icons[7] = ItemStack.EMPTY;
        for (int i = 0; i < N; i++) {
            this.countText[i] = "0";
        }
    }

    private static ItemStack healingIcon() {
        ItemStack s = new ItemStack(Items.SPLASH_POTION);
        s.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.STRONG_HEALING));
        return s;
    }

    private boolean enabled(int i) {
        return switch (i) {
            case 0 -> this.totems.get();
            case 1 -> this.crystals.get();
            case 2 -> this.pearls.get();
            case 3 -> this.apples.get();
            case 4 -> this.healing.get();
            case 5 -> this.obsidian.get();
            case 6 -> this.xp.get();
            default -> false;
        };
    }

    @Override
    public void onTick() {
        if (MC.player == null) {
            this.shownN = 0;
            return;
        }
        int[] c = this.counts;
        java.util.Arrays.fill(c, 0);
        Inventory inv = MC.player.getInventory();
        int size = inv.getContainerSize();
        for (int s = 0; s < size; s++) {
            ItemStack st = inv.getItem(s);
            if (st.isEmpty()) {
                continue;
            }
            Item it = st.getItem();
            int n = st.getCount();
            if (it == Items.TOTEM_OF_UNDYING) {
                c[0] += n;
            } else if (it == Items.END_CRYSTAL) {
                c[1] += n;
            } else if (it == Items.ENDER_PEARL) {
                c[2] += n;
            } else if (it == Items.GOLDEN_APPLE || it == Items.ENCHANTED_GOLDEN_APPLE) {
                c[3] += n;
            } else if (it == Items.SPLASH_POTION) {
                PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
                if (pc != null && (pc.is(Potions.HEALING) || pc.is(Potions.STRONG_HEALING))) {
                    c[4] += n;
                }
            } else if (it == Items.OBSIDIAN) {
                c[5] += n;
            } else if (it == Items.EXPERIENCE_BOTTLE) {
                c[6] += n;
            }
        }

        boolean hz = this.hideZero.get();
        int k = 0;
        for (int i = 0; i < 7; i++) {
            if (this.enabled(i) && (!hz || c[i] > 0)) {
                this.shownIdx[k++] = i;
                this.countText[i] = Integer.toString(c[i]);
            }
        }
        this.shownN = k;
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || MC.player == null || this.shownN == 0) {
            return;
        }
        Font font = MC.font;
        Theme t = ThemeManager.current();
        boolean horizontal = this.layout.get() == ItemCounter.Layout.HORIZONTAL;
        int cell = 22;
        int w = horizontal ? this.shownN * cell + 4 : 40;
        int h = horizontal ? 32 : this.shownN * 18 + 4;
        int x = 4;
        int y = g.guiHeight() - h - 40;
        HudLayout.push(g, "Item Counter", x, y, w, h);
        Draw.bordered(g, x, y, x + w, y + h, -1442840576, t.border);
        for (int k = 0; k < this.shownN; k++) {
            int i = this.shownIdx[k];
            int color = this.counts[i] == 0 ? 0xFFAA5555 : -1;
            String txt = this.countText[i];
            if (horizontal) {
                int ix = x + 4 + k * cell;
                g.renderItem(this.icons[i], ix, y + 3);
                g.drawString(font, HudText.of(txt), ix + 8 - font.width(HudText.of(txt)) / 2, y + 21, color);
            } else {
                int iy = y + 2 + k * 18;
                g.renderItem(this.icons[i], x + 3, iy);
                g.drawString(font, HudText.of(txt), x + 23, iy + 4, color);
            }
        }
        HudLayout.pop(g);
    }

    public enum Layout {
        HORIZONTAL("Horizontal"),
        VERTICAL("Vertical");

        private final String label;

        Layout(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
