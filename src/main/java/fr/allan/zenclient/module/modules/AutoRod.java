package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * UHC rod combo: when the enemy you are looking at is a few blocks away (too far to hit, close enough for the bobber),
 * casts your fishing rod at them (the bobber knocks them back and cancels their sprint), reels it in when it hooks or
 * misses, and goes back to your sword. It only throws where you already look: no aiming for you.
 */
public class AutoRod extends Module {
    private final Setting.Number min = this.add(new Setting.Number("Min distance", "Only beyond this distance (closer, the sword is better), in blocks", 3.5, 2.0, 6.0));
    private final Setting.Number max = this.add(new Setting.Number("Max distance", "Only within this distance, in blocks", 8.0, 4.0, 16.0));
    private final Setting.Number angle = this.add(new Setting.Number("Max angle", "How close to your crosshair they must be, in degrees", 8.0, 2.0, 30.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two casts", 30.0, 10.0, 100.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private int cast = -1;
    private int weapon = -1;
    private int wait;

    public AutoRod() {
        super("Auto Rod", "Casts your fishing rod at the enemy you look at when they are a few blocks away, then back to your sword (UHC kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void reel(LocalPlayer p) {
        if (p.fishing != null && p.getMainHandItem().is(Items.FISHING_ROD)) {
            MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        }
        if (this.weapon >= 0) {
            p.getInventory().setSelectedSlot(this.weapon);
        }
        this.cast = -1;
        this.weapon = -1;
        this.wait = this.delay.get().intValue();
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (this.cast >= 0) {
            this.cast++;
            // the bobber is out: reel in once it hooked someone, or it has flown long enough
            boolean hooked = p.fishing != null && p.fishing.getHookedIn() != null;
            if (hooked || this.cast > 10 || p.fishing == null && this.cast > 2 || MC.screen != null) {
                this.reel(p);
            }
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        if (MC.screen != null || CombatUtil.busy() || p.fishing != null) {
            return;
        }
        LivingEntity target = CombatUtil.nearestTarget(this.max.get(), (Boolean)this.mobs.get());
        if (target == null || p.distanceTo(target) < this.min.get() || !p.hasLineOfSight(target)) {
            return;
        }
        Vec3 to = target.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize();
        double off = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, p.getViewVector(1.0F).dot(to)))));
        if (off > this.angle.get()) {
            return;
        }
        int rod = CombatUtil.hotbarOrRefill(s -> s.is(Items.FISHING_ROD));
        if (rod < 0) {
            return;
        }
        this.weapon = p.getInventory().getSelectedSlot();
        p.getInventory().setSelectedSlot(rod);
        MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
        this.cast = 0;
    }

    @Override
    public void onDisable() {
        if (MC.player != null && this.cast >= 0) {
            this.reel(MC.player);
        }
        this.cast = -1;
    }
}
