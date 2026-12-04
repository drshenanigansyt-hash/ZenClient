package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;

/**
 * Double hand (crystal / SMP tech): a totem only saves you if it is in a hand, and after a pop the offhand is empty
 * until a new one is swapped in. When you are low with an enemy around, this puts a totem in your main hand too (the
 * hotbar slot that holds one), so a double pop (two blasts in a row) leaves you alive. Back to your weapon once you are
 * out of danger.
 */
public class DoubleHand extends Module {
    private final Setting.Number health = this.add(new Setting.Number("Below health", "Hold a second totem under this much health (absorption counts)", 8.0, 2.0, 19.0));
    private final Setting.Number range = this.add(new Setting.Number("Enemy range", "Only with an enemy this close, in blocks", 8.0, 2.0, 16.0));
    private int back = -1;

    public DoubleHand() {
        super("Double Hand", "When you are low with an enemy around, holds a totem in your main hand too, so a double pop does not kill you (Crystal, SMP tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.screen != null) {
            return;
        }
        float hp = p.getHealth() + p.getAbsorptionAmount();
        boolean danger = hp < this.health.get() && CombatUtil.threatNear(this.range.get());
        var inv = p.getInventory();
        if (danger) {
            if (p.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || p.isUsingItem()) {
                return; // already doubled, or eating a gapple: let it finish
            }
            int totem = CombatUtil.hotbarOrRefill(s -> s.is(Items.TOTEM_OF_UNDYING));
            if (totem >= 0) {
                if (this.back < 0) {
                    this.back = inv.getSelectedSlot();
                }
                inv.setSelectedSlot(totem);
            }
        } else if (this.back >= 0 && hp >= this.health.get() + 4.0) {
            inv.setSelectedSlot(this.back); // safe again: back to the weapon
            this.back = -1;
        }
    }

    @Override
    public void onDisable() {
        if (this.back >= 0 && MC.player != null) {
            MC.player.getInventory().setSelectedSlot(this.back);
        }
        this.back = -1;
    }
}
