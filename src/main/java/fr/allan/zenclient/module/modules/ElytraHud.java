package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** While gliding: speed, height, climb rate, pitch, elytra durability and fireworks left. */
public class ElytraHud extends Module {
    public ElytraHud() {
        super("Elytra HUD", "While you glide: speed, height, climb rate, pitch, elytra durability and fireworks left.", Category.HUD);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui || !MC.player.isFallFlying()) {
            return;
        }
        Vec3 v = MC.player.getDeltaMovement();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{Lang.t("Speed"), String.format("%.1f m/s", v.length() * 20.0)});
        rows.add(new String[]{Lang.t("Height"), String.valueOf(MC.player.getBlockY())});
        rows.add(new String[]{Lang.t("Climb"), String.format("%+.1f m/s", v.y * 20.0)});
        rows.add(new String[]{Lang.t("Pitch"), String.format("%.0f°", -MC.player.getXRot())});
        ItemStack elytra = MC.player.getItemBySlot(EquipmentSlot.CHEST);
        if (elytra.isDamageableItem()) {
            rows.add(new String[]{Lang.t("Elytra"), Math.round(100.0 * (elytra.getMaxDamage() - elytra.getDamageValue()) / elytra.getMaxDamage()) + "%"});
        }
        rows.add(new String[]{Lang.t("Fireworks"), String.valueOf(MC.player.getInventory().countItem(Items.FIREWORK_ROCKET))});
        HudPanel.draw(g, "Elytra HUD", g.guiWidth() / 2 + 100, g.guiHeight() / 2 - 40, Lang.t("Elytra"), rows, 0xFF5CE07A);
    }
}
