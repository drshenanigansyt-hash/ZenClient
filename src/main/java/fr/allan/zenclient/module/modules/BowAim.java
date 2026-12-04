package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

/**
 * Bow aim (UHC): while you draw your bow, eases your aim onto the enemy closest to your crosshair, aiming above them
 * for the arrow's drop (gravity 0.05 and drag 0.99 a tick, at the power your draw gives) and ahead of them for where
 * they will be when it lands. With "Auto release" the arrow goes once the bow is fully drawn and on target. It only
 * helps while you draw (hold right click), and only within "Max angle" of where you already look.
 */
public class BowAim extends Module {
    private final Setting.Number strength = this.add(new Setting.Number("Strength", "How much of the way to the target it turns each tick, in %", 30.0, 1.0, 100.0));
    private final Setting.Number maxSpeed = this.add(new Setting.Number("Max speed", "Degrees it may turn per tick", 6.0, 0.5, 30.0));
    private final Setting.Number maxAngle = this.add(new Setting.Number("Max angle", "Only targets this close to your crosshair, in degrees", 25.0, 5.0, 90.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks", 60.0, 10.0, 120.0));
    private final Setting.Bool release = this.add(new Setting.Bool("Auto release", "Let the arrow go at full draw once it is on target", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));

    public BowAim() {
        super("Bow Aim", "While you draw your bow, aims for the arrow's drop and the enemy's movement, then lets go at full draw (UHC).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Where to aim so an arrow at {@code speed} blocks/tick hits {@code target}: lead for its motion, lift for gravity. */
    static float[] solution(LocalPlayer p, LivingEntity target, double speed) {
        Vec3 eye = p.getEyePosition();
        Vec3 aim = target.getBoundingBox().getCenter();
        Vec3 vel = target.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        double t = 0.0;
        for (int i = 0; i < 3; i++) { // refine flight time with the led position
            double dist = aim.subtract(eye).horizontalDistance();
            t = dist / Math.max(0.1, speed * Math.pow(0.99, dist / Math.max(0.1, speed) / 2.0));
            aim = target.getBoundingBox().getCenter().add(vel.scale(t));
        }
        Vec3 d = aim.subtract(eye);
        float yaw = (float)(Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        return new float[]{yaw, pitchFor(d.horizontalDistance(), d.y, speed)};
    }

    /**
     * Height of a vanilla arrow when it has flown {@code x} blocks sideways, shot at {@code pitch} (Minecraft degrees:
     * negative is up) and {@code speed} blocks/tick: each tick it moves, then slows by 1 % (drag 0.99), then falls 0.05.
     * NaN when it never gets that far.
     */
    public static double heightAt(double x, double pitch, double speed) {
        double rad = Math.toRadians(-pitch);
        double vx = Math.cos(rad) * speed;
        double vy = Math.sin(rad) * speed;
        double px = 0.0;
        double py = 0.0;
        for (int t = 0; t < 400; t++) {
            double nx = px + vx;
            double ny = py + vy;
            if (nx >= x) {
                double f = (x - px) / (nx - px);
                return py + (ny - py) * f;
            }
            px = nx;
            py = ny;
            vx *= 0.99;
            vy = vy * 0.99 - 0.05;
            if (vx < 1.0E-3) {
                break;
            }
        }
        return Double.NaN;
    }

    /** The low (direct) pitch that puts the arrow {@code y} blocks up at {@code x} blocks away; the furthest shot when out of range. */
    public static float pitchFor(double x, double y, double speed) {
        if (x < 0.5) {
            return y > 0.0 ? -89.0F : 89.0F;
        }
        // from straight down (89) up to the furthest-reaching angle (~-42): the arrow arrives higher as the pitch goes up
        double lo = -42.0;
        double hi = 89.0;
        double top = heightAt(x, lo, speed);
        if (Double.isNaN(top) || top < y) {
            return (float)lo; // out of reach: the furthest shot
        }
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2.0;
            double h = heightAt(x, mid, speed);
            if (!Double.isNaN(h) && h >= y) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        return (float)lo;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || MC.screen != null || !p.isUsingItem() || !(p.getUseItem().getItem() instanceof BowItem)) {
            return;
        }
        LivingEntity best = null;
        double bestOff = this.maxAngle.get();
        for (LivingEntity e : MC.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(this.range.get()))) {
            boolean ok = e instanceof Player pl ? CombatUtil.enemy(pl) : (Boolean)this.mobs.get() && CombatUtil.hostile(e);
            if (!ok || !p.hasLineOfSight(e)) {
                continue;
            }
            double off = CombatUtil.offCrosshair(e.getBoundingBox().getCenter());
            if (off < bestOff) {
                bestOff = off;
                best = e;
            }
        }
        if (best == null) {
            return;
        }
        float power = BowItem.getPowerForTime(p.getTicksUsingItem());
        float[] a = solution(p, best, Math.max(0.3, power * 3.0));
        double error = CombatUtil.turnTowards(a[0], a[1], this.strength.get(), this.maxSpeed.get());
        if ((Boolean)this.release.get() && power >= 1.0F && error < 1.5) {
            MC.gameMode.releaseUsingItem(p);
        }
    }
}
