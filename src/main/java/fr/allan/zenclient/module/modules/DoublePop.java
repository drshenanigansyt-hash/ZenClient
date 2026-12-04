package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Double pop (crystal tech): a totem only saves one death, and the next one has to be swapped into the offhand. The
 * instant an enemy's totem pops (the server's totem event, the green burst), a second crystal goes down by their feet
 * and pops (the Hit Crystal combo, obsidian first if needed), landing before their next totem is in hand: two totems
 * gone, or a kill. Works with Hit Crystal switched off too.
 */
public class DoublePop extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Only on enemies this close, in blocks", 6.0, 3.0, 8.0));
    private LivingEntity popped;
    private int left;

    public DoublePop() {
        super("Double Pop", "The instant an enemy's totem pops, a second crystal lands before their next totem is in hand (Crystal tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called by the entity-event hook when any entity's totem pops (event 35). */
    public void onTotemPop(Entity e) {
        LocalPlayer me = MC.player;
        if (!this.isActive() || me == null || !(e instanceof Player p) || !CombatUtil.enemy(p) || p.distanceTo(me) > this.range.get()) {
            return;
        }
        this.popped = p;
        this.left = 6; // try for the next few ticks: the window before their new totem lasts about that long
    }

    @Override
    public void onTick() {
        HitCrystal hc = Modules.hitCrystal;
        if (hc == null) {
            return;
        }
        if (this.popped != null && this.left-- > 0) {
            if (!hc.busy() && hc.arm(this.popped)) {
                this.popped = null;
            }
        } else {
            this.popped = null;
        }
        if (!hc.isActive() && hc.busy()) {
            hc.onTick(); // Hit Crystal off: drive its combo from here
        }
    }
}
