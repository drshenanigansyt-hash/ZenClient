package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

/**
 * SMP escape: out of totems and nearly dead with an enemy on you, an ender pearl goes the other way (away from them,
 * a little up for distance), to heal and come back. The head really turns for the throw, then goes back a tick later.
 */
public class PearlEscape extends Module {
    private final Setting.Number health = this.add(new Setting.Number("Below health", "Escape under this much health (absorption counts)", 6.0, 2.0, 16.0));
    private final Setting.Number range = this.add(new Setting.Number("Enemy range", "Only with an enemy this close, in blocks", 5.0, 2.0, 10.0));
    private final Setting.Bool noTotems = this.add(new Setting.Bool("Only without totems", "Only once you have no totem left (a totem saves you anyway)", true));
    private final Setting.Number pitch = this.add(new Setting.Number("Throw angle", "How far up the pearl is thrown, in degrees above level (20-30 goes furthest)", 25.0, 0.0, 60.0));
    private float restoreYaw = Float.NaN;
    private float restorePitch;
    private int back = -1;
    private long last;

    public PearlEscape() {
        super("Pearl Escape", "Out of totems and nearly dead with an enemy on you: throws a pearl away from them to get out (SMP).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private static boolean hasTotem(LocalPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                return true;
            }
        }
        return p.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null) {
            return;
        }
        if (!Float.isNaN(this.restoreYaw)) {
            // put the head and the slot back a tick after the throw
            p.setYRot(this.restoreYaw);
            p.setXRot(this.restorePitch);
            if (this.back >= 0) {
                p.getInventory().setSelectedSlot(this.back);
            }
            this.restoreYaw = Float.NaN;
            this.back = -1;
            return;
        }
        long now = System.currentTimeMillis();
        if (MC.screen != null || now - this.last < 3000L || CombatUtil.busy()) {
            return;
        }
        if (p.getHealth() + p.getAbsorptionAmount() >= this.health.get() || (Boolean)this.noTotems.get() && hasTotem(p)) {
            return;
        }
        LivingEntity enemy = CombatUtil.nearestTarget(this.range.get(), true);
        int pearl = CombatUtil.hotbarOrRefill(s -> s.is(Items.ENDER_PEARL));
        if (enemy == null || pearl < 0 || p.getCooldowns().isOnCooldown(p.getInventory().getItem(pearl))) {
            return;
        }
        // facing away from the enemy
        double dx = p.getX() - enemy.getX();
        double dz = p.getZ() - enemy.getZ();
        float away = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        this.restoreYaw = p.getYRot();
        this.restorePitch = p.getXRot();
        this.back = p.getInventory().getSelectedSlot();
        p.setYRot(away);
        p.setXRot(-this.pitch.get().floatValue());
        p.getInventory().setSelectedSlot(pearl);
        MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
        this.last = now;
    }
}
