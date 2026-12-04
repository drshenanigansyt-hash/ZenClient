package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Warns once per item when worn armour or what you hold drops under a durability percentage, and says whether the item
 * has Mending. Checked once a second; the optional HUD list is rebuilt there too.
 */
public class MendingReminder extends Module {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private final Setting.Number warnAt = this.add(new Setting.Number("Warn at %", "Warn when an item's durability falls under this percentage", 15.0, 1.0, 90.0));
    private final Setting.Bool plain = this.add(new Setting.Bool("Also unenchanted", "Also warn about items with no enchantments at all", false));
    private final Setting.Bool hud = this.add(new Setting.Bool("HUD list", "List the items under the threshold on screen", true));
    private final Map<EquipmentSlot, String> warned = new EnumMap<>(EquipmentSlot.class);
    private final List<String> lines = new ArrayList<>();
    private final List<Boolean> mendingFlags = new ArrayList<>();
    private int tick;

    public MendingReminder() {
        super("Mending Reminder", "Warns when armour or the item in your hand is nearly broken, and tells you if it has Mending.", Category.UTILITY);
    }

    @Override
    public void onDisable() {
        this.warned.clear();
        this.lines.clear();
        this.mendingFlags.clear();
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null) {
            this.warned.clear();
            this.lines.clear();
            this.mendingFlags.clear();
            return;
        }
        if (++this.tick % 20 != 0) {
            return;
        }
        var mending = MC.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
        double limit = this.warnAt.get();
        this.lines.clear();
        this.mendingFlags.clear();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack s = p.getItemBySlot(slot);
            int max = s.isEmpty() ? 0 : s.getMaxDamage();
            if (max <= 0 || !s.isDamageableItem()) {
                this.warned.remove(slot);
                continue;
            }
            double pct = (max - s.getDamageValue()) * 100.0 / max;
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            if (pct >= limit || !this.plain.get() && !s.isEnchanted()) {
                if (pct >= limit + 5.0) {
                    this.warned.remove(slot);
                }
                continue;
            }
            boolean has = EnchantmentHelper.getItemEnchantmentLevel(mending, s) > 0;
            this.lines.add(s.getHoverName().getString() + " " + (int)Math.ceil(pct) + "%" + (has ? " (" + Lang.t("Mending") + ")" : ""));
            this.mendingFlags.add(has);
            if (!id.equals(this.warned.get(slot))) {
                this.warned.put(slot, id);
                String text = Lang.f("%s is at %s%%", s.getHoverName().getString(), String.valueOf((int)Math.ceil(pct)))
                    + " - " + Lang.t(has ? "it has Mending: keep XP orbs coming" : "no Mending: repair or replace it");
                if (Modules.notifications != null && Modules.notifications.isActive()) {
                    Modules.notifications.push("Mending Reminder", text, 0xFFFFB347);
                } else {
                    p.displayClientMessage(Component.literal("[Mending Reminder] " + text), true);
                }
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || !this.hud.get() || MC.player == null || MC.options.hideGui || this.lines.isEmpty()) {
            return;
        }
        int x = 6;
        int y = 70;
        HudLayout.push(g, "Mending Reminder", x, y, 120, 10 * this.lines.size());
        for (int i = 0; i < this.lines.size() && i < this.mendingFlags.size(); i++) {
            g.drawString(MC.font, this.lines.get(i), x, y + i * 10, this.mendingFlags.get(i) ? 0xFF7CFC7C : 0xFFFF6A5A, true);
        }
        HudLayout.pop(g);
    }
}
