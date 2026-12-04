package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;

/** Fires a rocket from your hotbar (or offhand) when your elytra flight slows down, the same as right-clicking one yourself. */
public class ElytraBoost extends Module {
    private final Setting.Number minSpeed = this.add(new Setting.Number("Min speed", "Use a rocket when you fly slower than this, in blocks per second", 18.0, 5.0, 40.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds to wait between two rockets", 2.0, 0.5, 6.0));
    private final Setting.Bool forwardOnly = this.add(new Setting.Bool("Only holding forward", "Only boost while you hold the forward key", true));
    private long lastBoost;

    public ElytraBoost() {
        super("Elytra Boost", "Fires a firework rocket from your hotbar when your elytra flight slows down.", Category.MOVEMENT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || MC.screen != null || !p.isFallFlying()) {
            return;
        }
        if ((Boolean)this.forwardOnly.get() && !p.input.hasForwardImpulse()) {
            return;
        }
        long now = System.currentTimeMillis();
        double speed = p.getDeltaMovement().length() * 20.0;
        if (speed >= this.minSpeed.get() || now - this.lastBoost < (long)(this.delay.get() * 1000.0)) {
            return;
        }
        if (p.getOffhandItem().is(Items.FIREWORK_ROCKET)) {
            MC.gameMode.useItem(p, InteractionHand.OFF_HAND);
            this.lastBoost = now;
            return;
        }
        Inventory inv = p.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            if (inv.getItem(slot).is(Items.FIREWORK_ROCKET)) {
                int prev = inv.getSelectedSlot();
                inv.setSelectedSlot(slot);
                MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                inv.setSelectedSlot(prev);
                this.lastBoost = now;
                return;
            }
        }
    }
}
