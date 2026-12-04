package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** The 27 slots of your main inventory on the HUD, so you see what you carry without opening it. */
public class InventoryPreview extends Module {
    private final Setting.Bool hideEmpty = this.add(new Setting.Bool("Hide when empty", "Show nothing while the main inventory is empty", true));

    public InventoryPreview() {
        super("Inventory Preview", "Your main inventory (the 27 slots above the hotbar) shown on the HUD.", Category.HUD);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui) {
            return;
        }
        boolean any = false;
        for (int i = 9; i < 36; i++) {
            any |= !MC.player.getInventory().getItem(i).isEmpty();
        }
        if (!any && this.hideEmpty.get()) {
            return;
        }
        Theme t = ThemeManager.current();
        int w = 9 * 18 + 4;
        int h = 3 * 18 + 4;
        int x = g.guiWidth() - w - 6;
        int y = g.guiHeight() - h - 6;
        HudLayout.push(g, "Inventory Preview", x, y, w, h);
        g.fill(x, y, x + w, y + h, 0xA0101018);
        g.fill(x, y, x + w, y + 1, t.accent);
        for (int i = 0; i < 27; i++) {
            int sx = x + 2 + i % 9 * 18;
            int sy = y + 2 + i / 9 * 18;
            g.fill(sx, sy, sx + 17, sy + 17, 0x30FFFFFF);
            ItemStack stack = MC.player.getInventory().getItem(9 + i);
            if (!stack.isEmpty()) {
                g.renderItem(stack, sx, sy);
                g.renderItemDecorations(MC.font, stack, sx, sy);
            }
        }
        HudLayout.pop(g);
    }
}
