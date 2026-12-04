package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Crossbow (UHC): keeps a loaded crossbow ready and fires it the moment an enemy sits on your crosshair at range, then
 * goes back to your weapon. A loaded crossbow shoots instantly, so it is a free hit while they walk in. When nobody is
 * close, it reloads it (holds use on it for the draw time). It never aims for you.
 */
public class AutoCrossbow extends Module {
    private final Setting.Number min = this.add(new Setting.Number("Min distance", "Only beyond this distance, in blocks", 4.0, 2.0, 10.0));
    private final Setting.Number max = this.add(new Setting.Number("Max distance", "Only within this distance, in blocks", 25.0, 8.0, 60.0));
    private final Setting.Number angle = this.add(new Setting.Number("Max angle", "How close to your crosshair they must be, in degrees", 3.0, 1.0, 10.0));
    private final Setting.Bool reload = this.add(new Setting.Bool("Reload", "Reload the crossbow when no enemy is within 10 blocks", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private int back = -1;
    private int loading = -1;

    public AutoCrossbow() {
        super("Auto Crossbow", "Fires your loaded crossbow at the enemy on your crosshair at range, then back to your weapon; reloads when safe (UHC).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void stopLoading(LocalPlayer p) {
        if (this.loading >= 0) {
            CombatUtil.release(MC.options.keyUse);
            if (p.isUsingItem()) {
                MC.gameMode.releaseUsingItem(p);
            }
            if (this.back >= 0) {
                p.getInventory().setSelectedSlot(this.back);
            }
        }
        this.loading = -1;
        this.back = -1;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null) {
            return;
        }
        var inv = p.getInventory();
        if (this.loading >= 0) {
            ItemStack held = inv.getItem(inv.getSelectedSlot());
            boolean done = CrossbowItem.isCharged(held) || !held.is(Items.CROSSBOW);
            if (done || ++this.loading > 40 || MC.screen != null || CombatUtil.threatNear(8.0)) {
                this.stopLoading(p);
            } else {
                MC.options.keyUse.setDown(true);
            }
            return;
        }
        if (this.back >= 0) {
            inv.setSelectedSlot(this.back); // a tick after the shot
            this.back = -1;
            return;
        }
        if (MC.screen != null || CombatUtil.busy()) {
            return;
        }
        int loaded = CombatUtil.hotbar(s -> s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s));
        if (loaded >= 0) {
            LivingEntity t = CombatUtil.nearestTarget(this.max.get(), (Boolean)this.mobs.get());
            if (t != null && p.distanceTo(t) >= this.min.get() && p.hasLineOfSight(t)
                && CombatUtil.offCrosshair(t.getBoundingBox().getCenter()) <= this.angle.get()) {
                int held = inv.getSelectedSlot();
                inv.setSelectedSlot(loaded);
                MC.gameMode.useItem(p, InteractionHand.MAIN_HAND); // a loaded crossbow fires at once
                CombatUtil.acted();
                if (held != loaded) {
                    this.back = held;
                }
            }
            return;
        }
        // reload when it is calm
        int empty = CombatUtil.hotbar(s -> s.is(Items.CROSSBOW) && !CrossbowItem.isCharged(s));
        boolean arrows = p.getInventory().hasAnyMatching(s -> s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)
            || s.is(Items.FIREWORK_ROCKET));
        if ((Boolean)this.reload.get() && empty >= 0 && arrows && !CombatUtil.threatNear(10.0) && p.onGround()) {
            this.back = inv.getSelectedSlot();
            inv.setSelectedSlot(empty);
            MC.options.keyUse.setDown(true);
            this.loading = 0;
        }
    }

    @Override
    public void onDisable() {
        if (MC.player != null) {
            this.stopLoading(MC.player);
        }
    }
}
