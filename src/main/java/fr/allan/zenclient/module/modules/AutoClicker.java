package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.mixin.MinecraftInvoker;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;

public class AutoClicker extends Module {
    private final Setting.Number cps = this.add(new Setting.Number("CPS", "Clicks per second while you hold the attack button (fixed rate, 1-20)", 10.0, 1.0, 20.0));
    private final Setting.Bool weaponOnly = this.add(new Setting.Bool("Weapon only", "Only with a sword, axe, spear, mace or trident in your main hand", true));
    private final Setting.Bool charged = this.add(new Setting.Bool("Charged hits", "Only click once your weapon is charged to 90% (friendly to the 1.9+ combat)", true));

    /** Clicks owed, in clicks (adds CPS/20 each tick). */
    private double owed;

    public AutoClicker() {
        super("Auto Clicker", "Holding the attack button clicks at a fixed rate you choose.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        this.owed = 0.0;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || !MC.isWindowActive() || MC.isPaused()) {
            this.owed = 0.0;
            return;
        }
        if (p.isSpectator() || p.isUsingItem() || Modules.freecam != null && Modules.freecam.isActive()
            || !CombatUtil.physicallyDown(MC.options.keyAttack)) {
            this.owed = 0.0;
            return;
        }
        if (this.weaponOnly.get() && !AimAssist.holdingWeapon(p)) {
            this.owed = 0.0;
            return;
        }
        this.owed = Math.min(this.owed + this.cps.get() / 20.0, 2.0);
        while (this.owed >= 1.0) {
            if (this.charged.get() && p.getAttackStrengthScale(0.0F) < 0.9F) {
                this.owed = Math.min(this.owed, 1.0); // keep one click ready, do not bank a burst
                return;
            }
            this.owed -= 1.0;
            fr.allan.zenclient.late.Access.of(MinecraftInvoker.class, MC).zenclient$startAttack();
        }
    }
}
