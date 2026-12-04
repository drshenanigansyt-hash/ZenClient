package fr.allan.zenclient.gui;

import fr.allan.zenclient.util.Gear;
import fr.allan.zenclient.util.Lang;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;

public class InvSeeScreen extends Screen {
    private static final int WIDTH = 290;
    private static final int ROW_H = 22;
    private static final EquipmentSlot[] SLOTS = new EquipmentSlot[]{
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };
    private static final String[] LABELS = new String[]{"Head", "Chest", "Legs", "Feet", "Main hand", "Offhand"};
    private final Player target;

    public InvSeeScreen(Player target) {
        super(Component.literal("Inv See"));
        this.target = target;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ItemStack heldContainer() {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
            ItemStack s = this.target.getItemBySlot(slot);
            ItemContainerContents contents = s.get(DataComponents.CONTAINER);
            if (contents != null) {
                return s;
            }
        }

        return ItemStack.EMPTY;
    }

    private int height(boolean container) {
        return 36 + SLOTS.length * 22 + (container ? 70 : 0) + 18;
    }

    private static String enchantLine(ItemStack stack) {
        List<String> parts = new ArrayList<>();

        for (Entry<Holder<Enchantment>> e : stack.getEnchantments().entrySet()) {
            parts.add(Enchantment.getFullname((Holder<Enchantment>)e.getKey(), e.getIntValue()).getString());
        }

        return String.join(", ", parts);
    }

    private String fit(String text, int width) {
        if (this.font.width(text) <= width) {
            return text;
        }

        String dots = "...";

        while (text.length() > 0 && this.font.width(text + dots) > width) {
            text = text.substring(0, text.length() - 1);
        }

        return text + dots;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        ItemStack box = this.heldContainer();
        boolean hasBox = !box.isEmpty();
        int h = Math.min(this.height(hasBox), this.height - 8);
        int x = (this.width - 290) / 2;
        int top = Math.max(4, (this.height - h) / 2);
        Draw.window(g, this.font, t, x, top, 290, h, Lang.t("INV SEE") + "  -  " + this.target.getName().getString());
        boolean inSight = !this.target.isRemoved() && this.minecraft.level != null && this.minecraft.level.players().contains(this.target);
        String state;
        if (!inSight) {
            state = Lang.t("Out of sight: last gear seen");
        } else {
            float hp = this.target.getHealth();
            float abs = this.target.getAbsorptionAmount();
            double dist = this.minecraft.player == null ? 0.0 : this.minecraft.player.distanceTo(this.target);
            state = String.format(Locale.ROOT, "%s %.1f", Lang.t("Health"), hp)
                + (abs > 0.0F ? String.format(Locale.ROOT, " + %.0f", abs) : "")
                + String.format(Locale.ROOT, "   %dm", Math.round(dist));
        }

        boolean totem = this.target.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || this.target.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
        g.drawString(this.font, state, x + 8, top + 23, inSight ? t.headerText : t.textDim);
        String totemText = totem ? Lang.t("Totem in hand") : Lang.t("No totem in hand");
        g.drawString(this.font, totemText, x + 290 - 8 - this.font.width(totemText), top + 23, totem ? -10934 : t.textDim);
        ItemStack hovered = ItemStack.EMPTY;
        int rowsTop = top + 36;

        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = this.target.getItemBySlot(SLOTS[i]);
            int y = rowsTop + i * 22;
            if (i % 2 == 0) {
                g.fill(x + 6, y, x + 290 - 6, y + 22 - 1, t.settingBg);
            }

            g.drawString(this.font, Lang.t(LABELS[i]), x + 10, y + 7, t.textDim);
            int ix = x + 72;
            g.fill(ix - 1, y + 2, ix + 17, y + 20, t.panel);
            if (stack.isEmpty()) {
                g.drawString(this.font, Lang.t("empty"), x + 96, y + 7, t.textDim);
            } else {
                g.renderItem(stack, ix, y + 3);
                g.renderItemDecorations(this.font, stack, ix, y + 3);
                if (mx >= ix && mx < ix + 16 && my >= y + 3 && my < y + 19) {
                    hovered = stack;
                }

                g.drawString(this.font, this.fit(stack.getHoverName().getString(), 120), x + 96, y + 3, t.headerText);
                if (stack.isDamageableItem()) {
                    int left = Gear.usesLeft(stack);
                    int max = stack.getMaxDamage();
                    String uses = left + "/" + max;
                    float part = (float)left / Math.max(1, max);
                    int color = part > 0.5F ? -9508960 : (part > 0.2F ? -10934 : -43674);
                    g.drawString(this.font, uses, x + 290 - 10 - this.font.width(uses), y + 3, color);
                } else if (stack.getCount() > 1) {
                    String count = "x" + stack.getCount();
                    g.drawString(this.font, count, x + 290 - 10 - this.font.width(count), y + 3, t.textDim);
                }

                String ench = enchantLine(stack);
                if (!ench.isEmpty()) {
                    g.drawString(this.font, this.fit(ench, 184), x + 96, y + 12, t.accent);
                }
            }
        }

        int footer = top + h - 13;
        if (hasBox) {
            int gy = rowsTop + SLOTS.length * 22 + 6;
            g.drawString(this.font, this.fit(Lang.t("Inside") + " " + box.getHoverName().getString(), 270), x + 10, gy, t.headerText);
            ItemContainerContents contents = box.get(DataComponents.CONTAINER);
            NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
            contents.copyInto(items);
            int gx = x + 64;

            for (int i = 0; i < 27; i++) {
                int cx = gx + i % 9 * 18;
                int cy = gy + 12 + i / 9 * 18;
                g.fill(cx, cy, cx + 17, cy + 17, t.panel);
                g.fill(cx, cy + 16, cx + 17, cy + 17, t.border);
                ItemStack s = items.get(i);
                if (!s.isEmpty()) {
                    g.renderItem(s, cx, cy);
                    g.renderItemDecorations(this.font, s, cx, cy);
                    if (mx >= cx && mx < cx + 17 && my >= cy && my < cy + 17) {
                        hovered = s;
                    }
                }
            }
        }

        g.drawString(this.font, Lang.t("Hover an item for details   Esc: close"), x + 8, footer, t.textDim);
        super.render(g, mx, my, partialTick);
        if (!hovered.isEmpty()) {
            g.setTooltipForNextFrame(this.font, hovered, mx, my);
        }
    }
}
