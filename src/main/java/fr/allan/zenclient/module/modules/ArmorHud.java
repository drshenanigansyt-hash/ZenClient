package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public class ArmorHud extends Module {
    private static final EquipmentSlot[] SLOTS = new EquipmentSlot[]{
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
    };
    private static final String[] ROMAN = new String[]{"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};
    private final Setting.Bool armor = this.add(new Setting.Bool("Armour", "Show your armour and held item with what is left of them", true));
    private final Setting.Bool effects = this.add(new Setting.Bool("Effects", "Show your effects with the time left", true));
    private final Setting.Bool glint = this.add(
        new Setting.Bool("Gear glint", "Show the enchantment shimmer on the icons. Shimmering icons are redrawn every frame, which costs FPS", false)
    );
    private final Setting.Number warnBelow = this.add(
        new Setting.Number("Warn below", "Warn once when a piece has less than this percent left", 10.0, 0.0, 50.0)
    );
    private final Set<String> warned = new HashSet<>();

    public ArmorHud() {
        super("Armor HUD", "Your armour with its durability, your effects with their time, and a warning before a piece breaks.", Category.HUD);
    }

    private static int percentLeft(ItemStack stack) {
        return stack.isDamageableItem() ? Math.round(100.0F * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage()) : -1;
    }

    @Override
    public void onTick() {
        if (MC.player != null) {
            int threshold = ((Double)this.warnBelow.get()).intValue();

            for (EquipmentSlot slot : SLOTS) {
                ItemStack stack = MC.player.getItemBySlot(slot);
                int left = percentLeft(stack);
                String var10000 = slot.name();
                String id = var10000 + ":" + stack.getItem();
                if (left < 0 || left >= threshold) {
                    this.warned.remove(id);
                } else if (this.warned.add(id) && Modules.notifications != null) {
                    Modules.notifications.push(this.name, Lang.f("%s is about to break: %d%% left", stack.getHoverName().getString(), left), -41892);
                }
            }
        }
    }

    private static String time(MobEffectInstance effect) {
        if (effect.isInfiniteDuration()) {
            return "**:**";
        }

        int seconds = effect.getDuration() / 20;
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && !MC.options.hideGui) {
            Font font = MC.font;
            Theme t = ThemeManager.current();
            int x = 4;
            int y = Math.max(g.guiHeight() / 2 - 30, Modules.radar.bottomInTopLeft() + 8);
            int height = 0;
            if ((Boolean)this.armor.get()) {
                for (EquipmentSlot slot : SLOTS) {
                    height += MC.player.getItemBySlot(slot).isEmpty() ? 0 : 18;
                }
            }

            if ((Boolean)this.effects.get()) {
                height += 4 + MC.player.getActiveEffects().size() * 10;
            }

            HudLayout.push(g, "Armor HUD", x, y, 90, Math.max(18, height));
            if ((Boolean)this.armor.get()) {
                for (EquipmentSlot slot : SLOTS) {
                    ItemStack stack = MC.player.getItemBySlot(slot);
                    if (!stack.isEmpty()) {
                        ItemStack icon = stack;
                        if (!(Boolean)this.glint.get() && stack.hasFoil()) {
                            icon = stack.copy();
                            icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
                        }

                        g.renderItem(icon, x, y);
                        g.renderItemDecorations(font, stack, x, y);
                        int left = percentLeft(stack);
                        if (left >= 0) {
                            int color = left < this.warnBelow.get() ? -41892 : (left < 40 ? -11684 : -10682502);
                            g.drawString(font, HudText.of(left + "%"), x + 19, y + 4, color);
                        }

                        y += 18;
                    }
                }
            }

            if ((Boolean)this.effects.get()) {
                List<String> lines = new ArrayList<>();

                for (MobEffectInstance effect : MC.player.getActiveEffects()) {
                    int level = effect.getAmplifier();
                    String var10001 = effect.getEffect().value().getDisplayName().getString();
                    lines.add(var10001 + (level > 0 && level < ROMAN.length ? ROMAN[level] : (level > 0 ? " " + (level + 1) : "")) + "  " + time(effect));
                }

                y += 4;

                for (String line : lines) {
                    g.drawString(font, HudText.of(line), x, y, t.text);
                    y += 10;
                }
            }

            HudLayout.pop(g);
        }
    }
}
