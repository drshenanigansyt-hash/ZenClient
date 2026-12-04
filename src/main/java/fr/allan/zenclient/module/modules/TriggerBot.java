package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.mixin.MinecraftInvoker;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

public class TriggerBot extends Module {
    private final Setting.Number cooldown = this.add(
        new Setting.Number("Cooldown", "Attack once the weapon is charged to this percent (100 = fully charged)", 100.0, 50.0, 100.0)
    );
    private final Setting.Bool players = this.add(new Setting.Bool("Players", "Attack players", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hit hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool ignoreTeam = this.add(new Setting.Bool("Ignore team", "Never attack players on your scoreboard team", true));
    private final Setting.Bool weaponOnly = this.add(new Setting.Bool("Weapon only", "Only with a sword, axe, spear, mace or trident in your main hand", true));
    private final Setting.Bool requireKey = this.add(new Setting.Bool("Hold attack key", "Only attack while the attack button is held down", false));
    private final Setting.Bool critsOnly = this.add(new Setting.Bool("Crits only", "In the air, wait for the fall so the hit is a critical (x1.5); with Crit Jump on, it also waits for the jump", false));

    /** Crits only: false while a critical is still coming (going up, or about to jump), true when the hit should go now. */
    private boolean critReady(LocalPlayer p) {
        if (!(Boolean)this.critsOnly.get() || CritJump.critBlocked(p)) {
            return true;
        }
        if (!p.onGround()) {
            return p.getDeltaMovement().y < 0.0 && p.fallDistance > 0.0; // on the way down
        }
        return Modules.critJump == null || !Modules.critJump.isActive(); // standing: Crit Jump will jump first
    }

    public TriggerBot() {
        super("Trigger Bot", "Attacks the moment your weapon is charged and your crosshair is on a target.", Category.COMBAT);
        this.restoreOnLoad = false;
        this.defaultKey(90);
    }

    public void onFrame() {
        if (this.isActive()) {
            LocalPlayer player = MC.player;
            if (player != null && MC.level != null && MC.gameMode != null && MC.screen == null && MC.isWindowActive() && !MC.isPaused()) {
                if (!player.isSpectator() && !player.isUsingItem()) {
                    if (Modules.freecam == null || !Modules.freecam.isActive()) {
                        if (MC.hitResult instanceof EntityHitResult hit && this.canAttack(hit.getEntity(), player)) {
                            if (!(Boolean)this.requireKey.get() || MC.options.keyAttack.isDown()) {
                                if (!(Boolean)this.weaponOnly.get() || AimAssist.holdingWeapon(player)) {
                                    if (!(player.getAttackStrengthScale(0.0F) * 100.0F < ((Double)this.cooldown.get()).floatValue()) && this.critReady(player)) {
                                        fr.allan.zenclient.late.Access.of(MinecraftInvoker.class, MC).zenclient$startAttack();
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean canAttack(Entity entity, LocalPlayer self) {
        if (entity != self && entity.isAlive() && !entity.isSpectator() && !entity.isInvisibleTo(self)) {
            boolean typeOk = entity instanceof Player ? (Boolean)this.players.get() : fr.allan.zenclient.module.CombatUtil.hostile(entity) && (Boolean)this.mobs.get();
            return typeOk && (!(Boolean)this.ignoreTeam.get() || !fr.allan.zenclient.module.CombatUtil.teammate(entity)) && !fr.allan.zenclient.util.Friends.is(entity);
        } else {
            return false;
        }
    }
}
