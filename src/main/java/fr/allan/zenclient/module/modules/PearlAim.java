package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Pearl aim (pearl tech): from one key, works out the pitch that drops an ender pearl at the feet of the enemy under your
 * crosshair (or the closest one in front of you), turns your head there over a few ticks (a real turn, you see it), throws
 * as soon as you are on it and leaves the head where it ended. Started from its key in Controls or /zen pearlaim.
 * The flight is vanilla's: 1.5 blocks a tick at launch, drag 0.99 and gravity 0.03 a tick; it takes the flat arc when
 * that one is clear of blocks, else the high lob.
 */
public class PearlAim extends Module {
    private static PearlAim instance;
    private final Setting.Number turnSpeed = this.add(new Setting.Number("Turn speed", "Max degrees your head turns per tick to aim the pearl", 40.0, 5.0, 180.0));
    private final Setting.Bool landBeside = this.add(new Setting.Bool("Land beside", "Aim one block short of them (towards you) so you do not land in their hole", false));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held after the throw", true));
    private Player target;
    private int ticks;
    private boolean running;
    private boolean autoOn;

    public PearlAim() {
        super("Pearl Aim", "Aims and throws an ender pearl to land at the feet of the enemy in front of you, from one key (pearl tech).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    public static PearlAim get() {
        return instance;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Pearl Aim] " + Lang.t(text)), true);
        }
    }

    /** Starts the aim. Returns false (and says why when {@code tell}) when it cannot. */
    public boolean start(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.running) {
            return false;
        }
        if (CombatUtil.hotbar(s -> s.is(Items.ENDER_PEARL)) < 0) {
            if (tell) {
                this.say("No ender pearl in your hotbar");
            }
            return false;
        }
        Player t = CombatUtil.aimed();
        if (t == null) {
            Player near = CombatUtil.nearestEnemy(60.0);
            if (near != null && CombatUtil.offCrosshair(near.position()) < 35.0) {
                t = near;
            }
        }
        if (t == null) {
            if (tell) {
                this.say("No enemy in front of you");
            }
            return false;
        }
        if (this.solve(p, t) == null) {
            if (tell) {
                this.say("Out of pearl range, or blocks in the way");
            }
            return false;
        }
        this.target = t;
        this.ticks = 0;
        this.running = true;
        if (!this.isActive()) {
            this.autoOn = true;
            this.setActive(true);
        }
        return true;
    }

    private void finish() {
        this.running = false;
        this.target = null;
        if (this.autoOn) {
            this.autoOn = false;
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        if (this.running) {
            this.autoOn = false;
            this.finish();
        }
    }

    /** Height of a thrown pearl above its launch point when it has gone {@code d} blocks sideways, or NaN if it never does. */
    static double heightAt(double pitchDeg, double d) {
        double rad = Math.toRadians(pitchDeg);
        double vh = 1.5 * Math.cos(rad);
        double vy = -1.5 * Math.sin(rad);
        if (vh <= 1.0E-4) {
            return Double.NaN;
        }
        double h = 0.0;
        double y = 0.0;
        for (int i = 0; i < 400; i++) {
            double nh = h + vh;
            double ny = y + vy;
            if (nh >= d) {
                return y + (ny - y) * ((d - h) / vh);
            }
            h = nh;
            y = ny;
            vh *= 0.99;
            vy = vy * 0.99 - 0.03;
            if (vy < 0.0 && y < -150.0) {
                return Double.NaN;
            }
        }
        return Double.NaN;
    }

    /** True when the flight to {@code d} sideways at this pitch hits no block on the way. */
    private static boolean clear(LocalPlayer p, Vec3 origin, double yaw, double pitchDeg, double d) {
        double ry = Math.toRadians(yaw);
        double rp = Math.toRadians(pitchDeg);
        double dirX = -Math.sin(ry);
        double dirZ = Math.cos(ry);
        double vh = 1.5 * Math.cos(rp);
        double vy = -1.5 * Math.sin(rp);
        double h = 0.0;
        Vec3 a = origin;
        for (int i = 0; i < 400 && h < d; i++) {
            h += vh;
            Vec3 b = new Vec3(origin.x + dirX * h, a.y + vy, origin.z + dirZ * h);
            var hit = MC.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.BLOCK) {
                double hd = Math.hypot(hit.getLocation().x - origin.x, hit.getLocation().z - origin.z);
                return hd >= d - 1.0;
            }
            a = b;
            vh *= 0.99;
            vy = vy * 0.99 - 0.03;
        }
        return true;
    }

    /** {yaw, pitch} that lands a pearl at the target's feet (flat arc first), or null when no clear arc exists. */
    private float[] solve(LocalPlayer p, Player t) {
        Vec3 land = t.position();
        if (this.landBeside.get()) {
            Vec3 back = new Vec3(p.getX() - land.x, 0.0, p.getZ() - land.z);
            if (back.lengthSqr() > 1.0E-4) {
                land = land.add(back.normalize());
            }
        }
        Vec3 origin = p.getEyePosition().add(0.0, -0.1, 0.0); // a thrown pearl starts a tenth below the eyes
        double d = Math.hypot(land.x - origin.x, land.z - origin.z);
        if (d < 1.5) {
            return null;
        }
        double yaw = CombatUtil.anglesTo(new Vec3(land.x, origin.y, land.z))[0];
        double dy = land.y - origin.y;
        double prevErr = Double.NaN;
        double prevPitch = 0.0;
        boolean first = true;
        for (double pitch = 80.0; pitch >= -85.0; pitch -= 0.25) {
            double h = heightAt(pitch, d);
            double err = Double.isNaN(h) ? -1.0E9 : h - dy;
            if (!first && (prevErr < 0.0) != (err < 0.0)) {
                double lo = pitch;
                double hi = prevPitch;
                for (int i = 0; i < 24; i++) {
                    double mid = (lo + hi) / 2.0;
                    double hm = heightAt(mid, d);
                    double em = Double.isNaN(hm) ? -1.0E9 : hm - dy;
                    if ((em < 0.0) == (err < 0.0)) {
                        lo = mid;
                    } else {
                        hi = mid;
                    }
                }
                double root = (lo + hi) / 2.0;
                if (Math.abs(heightAt(root, d) - dy) < 0.5 && clear(p, origin, yaw, root, d)) {
                    return new float[]{(float)yaw, (float)root};
                }
            }
            prevErr = err;
            prevPitch = pitch;
            first = false;
        }
        return null;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (!this.running) {
            return;
        }
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.target == null || !this.target.isAlive()) {
            this.finish();
            return;
        }
        if (this.ticks++ > 20) {
            this.say("Timed out");
            this.finish();
            return;
        }
        float[] a = this.solve(p, this.target);
        if (a == null) {
            this.say("Out of pearl range, or blocks in the way");
            this.finish();
            return;
        }
        double err = CombatUtil.turnTowards(a[0], a[1], 100.0, this.turnSpeed.get());
        if (err > 1.5 || CombatUtil.busy()) {
            return;
        }
        int slot = CombatUtil.hotbar(s -> s.is(Items.ENDER_PEARL));
        if (slot < 0 || p.getCooldowns().isOnCooldown(p.getInventory().getItem(slot))) {
            this.say("No pearl ready");
            this.finish();
            return;
        }
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(slot);
        if (MC.gameMode.useItem(p, InteractionHand.MAIN_HAND).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
        CombatUtil.acted();
        this.finish(); // the head stays where it is
    }

    @Override
    public String info() {
        return this.running ? "aiming" : "";
    }
}
