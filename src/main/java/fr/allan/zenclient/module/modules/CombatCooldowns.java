package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Under the crosshair: your attack charge as a bar, the items in your hotbar that are on cooldown (pearls, chorus,
 * wind charges...) with a shrinking bar each, and a warning when your shield has just been disabled.
 */
public class CombatCooldowns extends Module {
    private final Setting.Bool attack = this.add(new Setting.Bool("Attack charge", "A bar that fills as your next hit charges", true));
    private final Setting.Bool items = this.add(new Setting.Bool("Item cooldowns", "Hotbar items on cooldown, with how long is left", true));
    private final Setting.Bool shield = this.add(new Setting.Bool("Shield warning", "Warn when your shield is disabled (by an axe)", true));

    public CombatCooldowns() {
        super("Combat Cooldowns", "Your attack charge, item cooldowns (pearls, chorus...) and a warning when your shield is disabled, under the crosshair.", Category.HUD);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui || MC.screen != null) {
            return;
        }
        Theme t = ThemeManager.current();
        float delta = tracker.getGameTimeDeltaPartialTick(true);
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + 12;
        HudLayout.push(g, "Combat Cooldowns", cx - 40, y, 80, 40);
        if (this.attack.get()) {
            float charge = MC.player.getAttackStrengthScale(delta);
            if (charge < 1.0F) {
                g.fill(cx - 20, y, cx + 20, y + 2, 0x60FFFFFF);
                g.fill(cx - 20, y, cx - 20 + (int)(40 * charge), y + 2, t.accent);
            }
            y += 5;
        }
        if (this.items.get()) {
            int x = cx - 40;
            for (int i = 0; i < 9; i++) {
                ItemStack stack = MC.player.getInventory().getItem(i);
                if (stack.isEmpty()) {
                    continue;
                }
                float left = MC.player.getCooldowns().getCooldownPercent(stack, delta);
                if (left > 0.0F) {
                    g.pose().pushMatrix();
                    g.pose().translate(x, y);
                    g.pose().scale(0.75F, 0.75F);
                    g.renderItem(stack, 0, 0);
                    g.pose().popMatrix();
                    g.fill(x, y + 13, x + 12, y + 14, 0x60FFFFFF);
                    g.fill(x, y + 13, x + (int)(12 * left), y + 14, 0xFFFFD34D);
                    x += 14;
                }
            }
            y += 16;
        }
        if (this.shield.get()) {
            ItemStack shieldStack = MC.player.getOffhandItem().is(Items.SHIELD) ? MC.player.getOffhandItem() : MC.player.getMainHandItem();
            if (shieldStack.is(Items.SHIELD) && MC.player.getCooldowns().isOnCooldown(shieldStack)) {
                String text = Lang.t("SHIELD DISABLED");
                g.drawString(MC.font, text, cx - MC.font.width(text) / 2, y, 0xFFFF5050, true);
            }
        }
        HudLayout.pop(g);
    }
}
