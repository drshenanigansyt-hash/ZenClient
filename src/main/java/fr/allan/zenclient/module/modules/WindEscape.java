package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;

/**
 * Wind charge escape (Mace kits): when you drop low with an enemy on you, a wind charge at your feet blasts you high out
 * of their reach, buying the seconds to eat, pop a totem or come back down with a slam.
 */
public class WindEscape extends Module {
    private final Setting.Number health = this.add(new Setting.Number("Below health", "Escape under this much health (absorption counts)", 8.0, 2.0, 19.0));
    private final Setting.Number range = this.add(new Setting.Number("Enemy range", "Only with an enemy this close, in blocks", 3.5, 2.0, 8.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds between two escapes", 4.0, 1.0, 20.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private long last;

    public WindEscape() {
        super("Wind Escape", "When you are low with an enemy on you, a wind charge at your feet launches you out of reach (Mace kits).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        long now = System.currentTimeMillis();
        if (p == null || MC.gameMode == null || MC.screen != null || !p.onGround() || now - this.last < this.delay.get() * 1000.0 || CombatUtil.busy()) {
            return;
        }
        if (p.getHealth() + p.getAbsorptionAmount() >= this.health.get() || CombatUtil.nearestTarget(this.range.get(), true) == null) {
            return;
        }
        int wind = CombatUtil.hotbarOrRefill(s -> s.is(Items.WIND_CHARGE));
        if (wind < 0 || p.getCooldowns().isOnCooldown(p.getInventory().getItem(wind))) {
            return;
        }
        p.jumpFromGround(); // jump first: the burst then sends you much higher
        CombatUtil.useDown(wind, (Boolean)this.switchBack.get());
        this.last = now;
    }
}
