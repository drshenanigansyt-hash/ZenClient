package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Circle strafing: while you walk at an enemy in front of you in a fight, the left or right key is held and swapped
 * every so often, so you move around them instead of straight in and their aim has to keep chasing you. It stops the
 * moment you stop walking forwards, look away, or they leave the fight range; your own strafe keys always win.
 */
public class AutoStrafe extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Only with the enemy this close, in blocks", 4.5, 2.0, 8.0));
    private final Setting.Number swap = this.add(new Setting.Number("Swap every", "Ticks before switching sides (a little random on top)", 12.0, 4.0, 40.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also around hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private KeyMapping held;
    private int left;

    public AutoStrafe() {
        super("Auto Strafe", "Circles the enemy you fight by holding left or right and switching sides, so their aim has to chase you (Sword, SMP).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void letGo() {
        if (this.held != null) {
            CombatUtil.release(this.held);
            this.held = null;
        }
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.screen != null) {
            this.letGo();
            return;
        }
        boolean ownStrafe = CombatUtil.physicallyDown(MC.options.keyLeft) || CombatUtil.physicallyDown(MC.options.keyRight);
        LivingEntity t = CombatUtil.nearestTarget(this.range.get(), (Boolean)this.mobs.get());
        boolean facing = false;
        if (t != null) {
            Vec3 look = p.getViewVector(1.0F).multiply(1.0, 0.0, 1.0).normalize();
            Vec3 to = t.position().subtract(p.position()).multiply(1.0, 0.0, 1.0).normalize();
            facing = look.dot(to) > 0.7; // within ~45 degrees
        }
        if (t == null || !facing || ownStrafe || !CombatUtil.physicallyDown(MC.options.keyUp) || p.isUsingItem()) {
            this.letGo();
            return;
        }
        if (this.held == null || --this.left <= 0) {
            KeyMapping next = this.held == MC.options.keyLeft ? MC.options.keyRight : MC.options.keyLeft;
            this.letGo();
            this.held = next;
            this.left = this.swap.get().intValue() + ThreadLocalRandom.current().nextInt(0, 6);
        }
        this.held.setDown(true);
    }

    @Override
    public void onDisable() {
        this.letGo();
    }
}
