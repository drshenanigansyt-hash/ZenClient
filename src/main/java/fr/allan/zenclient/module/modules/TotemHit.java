package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Totem hit (sword tech): a popped totem leaves its holder on half a heart with absorption, but the hit that popped it
 * also starts their hurt immunity, so a hit straight after does (almost) nothing. This waits for that immunity to end
 * (their red hurt flash is over) with your attack fully charged, then hits the popped player under your crosshair with
 * the strongest sword or axe in your hotbar and goes back to what you held. It never aims for you.
 */
public class TotemHit extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Only players this close, in blocks", 3.0, 2.0, 3.0));
    private final Setting.Number charge = this.add(new Setting.Number("Charge", "Attack charge needed, in %", 92.0, 50.0, 100.0));
    private final Setting.Number window = this.add(new Setting.Number("Window", "Seconds after the pop to land the hit", 3.0, 1.0, 8.0));
    private final Setting.Bool bestWeapon = this.add(new Setting.Bool("Best weapon", "Hit with the strongest sword or axe in your hotbar", true));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private Player popped;
    private int left;

    public TotemHit() {
        super("Totem Hit", "Right after an enemy's totem pops, lands a fully charged hit the instant their hurt immunity ends (sword tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called when any entity's totem pops (event 35). */
    public void onTotemPop(Entity e) {
        LocalPlayer me = MC.player;
        if (this.isActive() && me != null && e instanceof Player p && CombatUtil.enemy(p) && p.distanceTo(me) <= this.range.get() + 3.0) {
            this.popped = p;
            this.left = (int)(this.window.get() * 20.0);
        }
    }

    static double damage(ItemStack s) {
        ItemAttributeModifiers mods = s.get(DataComponents.ATTRIBUTE_MODIFIERS);
        double total = 0.0;
        if (mods != null) {
            for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
                if (e.attribute().is(Attributes.ATTACK_DAMAGE)) {
                    total += e.modifier().amount();
                }
            }
        }
        return total;
    }

    private int weaponSlot(LocalPlayer p) {
        int best = -1;
        double most = 0.0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if ((s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES)) && damage(s) > most) {
                most = damage(s);
                best = i;
            }
        }
        return best;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.popped == null || p == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (this.left-- <= 0 || !this.popped.isAlive()) {
            this.popped = null;
            return;
        }
        if (CombatUtil.busy() || this.popped.hurtTime > 0 || CombatUtil.aimed() != this.popped || p.distanceTo(this.popped) > this.range.get() + 0.3) {
            return;
        }
        if (p.getAttackStrengthScale(0.0F) * 100.0F < this.charge.get()) {
            return;
        }
        var inv = p.getInventory();
        int held = inv.getSelectedSlot();
        int weapon = this.bestWeapon.get() ? this.weaponSlot(p) : -1;
        if (weapon >= 0) {
            inv.setSelectedSlot(weapon); // same-tick swap: the charge only resets on the next tick, after the hit
        }
        MC.gameMode.attack(p, this.popped);
        p.swing(InteractionHand.MAIN_HAND);
        if (this.switchBack.get() && inv.getSelectedSlot() != held) {
            inv.setSelectedSlot(held);
        }
        CombatUtil.acted();
        this.popped = null;
    }
}
