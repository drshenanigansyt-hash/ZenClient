package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.phys.Vec3;

/**
 * When the player under your crosshair holds up a shield that faces you, swaps to your axe, hits once (in 1.21.11 any
 * axe hit disables a shield for 5 seconds, charged or not) and swaps straight back to your weapon in the same tick, so
 * your next sword hit lands on an open player. It never aims for you, and does nothing when you are behind them (a
 * shield only blocks hits from the front, so your sword already goes through).
 */
public class ShieldBreaker extends Module {
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to your weapon after the hit", true));
    private final Setting.Number charge = this.add(new Setting.Number("Charge", "Attack charge needed before the axe hit, in % (0 = at once: any axe hit disables the shield)", 0.0, 0.0, 100.0));
    private final Setting.Number reach = this.add(new Setting.Number("Reach", "Only within this distance, in blocks", 3.0, 2.0, 3.0));
    private int wait;

    public ShieldBreaker() {
        super("Shield Breaker", "Swaps to your axe and hits when the player you aim at blocks with a shield, disabling it for 5 seconds.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** A raised shield only stops hits coming from in front of its holder. */
    static boolean facing(Player target, LocalPlayer me) {
        Vec3 look = target.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
        Vec3 toMe = me.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
        return look.lengthSqr() > 1.0E-4 && toMe.lengthSqr() > 1.0E-4 && look.normalize().dot(toMe.normalize()) > 0.0;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        if (CombatUtil.busy()) {
            return;
        }
        Player target = CombatUtil.aimed();
        if (target == null || !target.isBlocking() || p.distanceTo(target) > this.reach.get() + 0.3 || !facing(target, p)) {
            return;
        }
        int axe = CombatUtil.hotbarOrRefill(s -> s.getItem() instanceof AxeItem);
        if (axe < 0) {
            return;
        }
        var inv = p.getInventory();
        int held = inv.getSelectedSlot();
        if (this.charge.get() > 0.0 && held != axe) {
            inv.setSelectedSlot(axe); // charge wanted: hold the axe until it is up
            return;
        }
        if (held == axe && p.getAttackStrengthScale(0.0F) * 100.0F < this.charge.get()) {
            return;
        }
        inv.setSelectedSlot(axe);
        MC.gameMode.attack(p, target); // sends the slot change first, so the server sees the axe
        p.swing(InteractionHand.MAIN_HAND);
        if ((Boolean)this.switchBack.get() && held != axe) {
            inv.setSelectedSlot(held);
        }
        CombatUtil.acted();
        this.wait = 6; // the shield is down now: no second swap for it
    }
}
