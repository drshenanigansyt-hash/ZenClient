package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.Vec3;

/**
 * Spear spacing (Spear Mace kit): a spear reaches further than a sword. When the enemy on your crosshair line is past
 * sword reach but inside your spear's reach, this swaps to the spear, jabs (the spear's own piercing attack, along where
 * you look) and swaps back, so you hit them while they cannot hit you. It never aims: they must already be on your line.
 */
public class SpearPoke extends Module {
    private final Setting.Number charge = this.add(new Setting.Number("Charge", "Attack charge needed, in %", 90.0, 30.0, 100.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private int back = -1;

    public SpearPoke() {
        super("Spear Poke", "Swaps to your spear and jabs enemies just past sword reach, then back to your weapon (Spear Mace kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.back >= 0 && p != null) {
            p.getInventory().setSelectedSlot(this.back);
            this.back = -1;
            return;
        }
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || CombatUtil.busy()) {
            return;
        }
        if (p.getAttackStrengthScale(0.0F) * 100.0F < this.charge.get()) {
            return;
        }
        int spear = CombatUtil.hotbar(s -> s.has(DataComponents.PIERCING_WEAPON));
        if (spear < 0) {
            return;
        }
        ItemStack stack = p.getInventory().getItem(spear);
        AttackRange range = stack.get(DataComponents.ATTACK_RANGE);
        double max = range == null ? 3.0 : range.effectiveMaxRange(p);
        double min = range == null ? 0.0 : range.effectiveMinRange(p);
        double swordReach = p.entityInteractionRange();
        LivingEntity target = CombatUtil.nearestTarget(max + 1.0, (Boolean)this.mobs.get());
        if (target == null) {
            return;
        }
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getViewVector(1.0F).scale(max));
        var hit = target.getBoundingBox().inflate(target.getPickRadius()).clip(eye, end);
        if (hit.isEmpty()) {
            return; // not on your line
        }
        double dist = eye.distanceTo(hit.get());
        if (dist <= swordReach || dist < min || dist > max || !p.hasLineOfSight(target)) {
            return; // in sword reach the sword is better; out of spear reach nothing lands
        }
        int held = p.getInventory().getSelectedSlot();
        p.getInventory().setSelectedSlot(spear);
        PiercingWeapon weapon = stack.get(DataComponents.PIERCING_WEAPON);
        MC.gameMode.piercingAttack(weapon);
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        CombatUtil.acted();
        if (held != spear) {
            this.back = held;
        }
    }
}
