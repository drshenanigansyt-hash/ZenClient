package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Pearl catch (mace PvP): throw an ender pearl, then blast yourself after it with a wind charge so you fly into your own
 * pearl. A pearl can hit its thrower once it has left their hitbox, so it teleports you while you keep the wind charge's
 * speed: far more height (a huge mace smash) or distance than either alone.
 * - Pearl Catch: straight up, the wind charge at your feet.
 * - Diagonal Pearl Catch: the pearl goes forward at an angle where you look, the wind charge bursts behind you, and you
 *   launch along the pearl's path: closes a gap fast.
 * Each runs from its key in Controls, from /zen catch [diagonal], or (Auto) by itself in a fight. The head really turns
 * for the two throws (a few ticks), then goes back.
 */
public class PearlCatch extends Module {
    private static boolean running; // one catch at a time, whichever module started it
    private static final java.util.List<PearlCatch> INSTANCES = new java.util.ArrayList<>();

    /** A catch started from its key keeps going while the module itself is off (modules only tick while on). */
    public static void tickInactive() {
        for (PearlCatch c : INSTANCES) {
            if (!c.isActive() && c.step >= 0) {
                c.onTick();
            }
        }
    }
    protected final boolean diagonal;
    private final Setting.Bool auto = this.add(new Setting.Bool("Auto", "Do it by itself in fights (Pearl Catch: an enemy in melee range; Diagonal: an enemy 8 to 20 blocks ahead of you)", true));
    private final Setting.Number angle = this.add(new Setting.Number("Angle", "Diagonal only: how far up the pearl goes, in degrees above level", 40.0, 15.0, 75.0));
    private final Setting.Number windDelay = this.add(new Setting.Number("Wind delay", "Ticks between the pearl and the wind charge (1-2 catches best)", 1.0, 0.0, 6.0));
    private final Setting.Number cooldown = this.add(new Setting.Number("Cooldown", "Auto: seconds between two catches", 8.0, 2.0, 60.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Auto: also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private int step = -1;
    private float yaw;
    private float pitch;
    private int slot = -1;
    private long last;

    public PearlCatch() {
        this(false);
    }

    protected PearlCatch(boolean diagonal) {
        super(diagonal ? "Diagonal Pearl Catch" : "Pearl Catch",
            diagonal ? "Pearl forward at an angle, wind charge behind you: you fly into your own pearl and launch at the enemy (Mace kits)."
                : "Pearl straight up, wind charge at your feet: you fly into your own pearl for a huge height and mace smash (Mace kits).",
            Category.COMBAT);
        this.diagonal = diagonal;
        INSTANCES.add(this);
        this.restoreOnLoad = false;
    }

    private static void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[ZenClient] " + text), true);
        }
    }

    /** Starts a catch now (keys, command, Auto). Returns false when it cannot (items, cooldowns, not on the ground). */
    public boolean start(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || running || this.step >= 0) {
            return false;
        }
        int pearl = CombatUtil.hotbar(s -> s.is(Items.ENDER_PEARL));
        int wind = CombatUtil.hotbar(s -> s.is(Items.WIND_CHARGE));
        if (pearl < 0 || wind < 0) {
            if (tell) {
                say(Lang.t("Pearl catch needs an ender pearl and a wind charge in your hotbar"));
            }
            return false;
        }
        var cd = p.getCooldowns();
        if (cd.isOnCooldown(p.getInventory().getItem(pearl)) || cd.isOnCooldown(p.getInventory().getItem(wind)) || !p.onGround() || p.isInWater()) {
            if (tell) {
                say(Lang.t("Pearl catch: stand on the ground with your pearl and wind charge ready"));
            }
            return false;
        }
        running = true;
        this.yaw = p.getYRot();
        this.pitch = p.getXRot();
        this.slot = p.getInventory().getSelectedSlot();
        this.step = 0;
        this.last = System.currentTimeMillis();
        this.run(p); // the pearl goes out this tick
        return true;
    }

    private void finish(LocalPlayer p) {
        if (p != null && this.step >= 0) {
            p.setYRot(this.yaw);
            p.setXRot(this.pitch);
            if (this.slot >= 0) {
                p.getInventory().setSelectedSlot(this.slot);
            }
        }
        this.step = -1;
        running = false;
    }

    private void run(LocalPlayer p) {
        var inv = p.getInventory();
        int windAt = this.windDelay.get().intValue();
        if (this.step == 0) {
            // 1. jump and throw the pearl (up, or forward at the angle)
            p.jumpFromGround();
            p.setXRot(this.diagonal ? -this.angle.get().floatValue() : -90.0F);
            int pearl = CombatUtil.hotbar(s -> s.is(Items.ENDER_PEARL));
            inv.setSelectedSlot(pearl);
            MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (this.step == windAt) {
            // 2. the wind charge: at your feet (straight up), or just behind you so the burst pushes you along the pearl
            if (this.diagonal) {
                p.setYRot(this.yaw + 180.0F);
                p.setXRot(65.0F);
            } else {
                p.setXRot(90.0F);
            }
            int wind = CombatUtil.hotbar(s -> s.is(Items.WIND_CHARGE));
            if (wind >= 0) {
                inv.setSelectedSlot(wind);
                MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                p.swing(InteractionHand.MAIN_HAND);
            }
        }
        if (this.step > windAt) {
            // 3. look where you looked before, back on your slot
            this.finish(p);
            return;
        }
        CombatUtil.acted();
        this.step++;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.step >= 0) {
            if (p == null || MC.gameMode == null) {
                this.finish(p);
            } else {
                this.run(p);
            }
            return;
        }
        if (p == null || !(Boolean)this.auto.get() || MC.screen != null || running || CombatUtil.busy()
            || System.currentTimeMillis() - this.last < this.cooldown.get() * 1000.0) {
            return;
        }
        if (this.autoTarget(p)) {
            this.start(false);
        }
    }

    /** Auto: when this catch is worth doing now. */
    private boolean autoTarget(LocalPlayer p) {
        if (!this.diagonal) {
            return CombatUtil.nearestTarget(3.5, (Boolean)this.mobs.get()) != null; // in melee: go up, come down with the mace
        }
        LivingEntity t = CombatUtil.nearestTarget(20.0, (Boolean)this.mobs.get());
        if (t == null || p.distanceTo(t) < 8.0 || !p.hasLineOfSight(t)) {
            return false;
        }
        Vec3 look = p.getViewVector(1.0F).multiply(1.0, 0.0, 1.0).normalize();
        Vec3 to = t.position().subtract(p.position()).multiply(1.0, 0.0, 1.0).normalize();
        return look.dot(to) > 0.94; // within ~20 degrees of where you face
    }

    @Override
    public void onDisable() {
        this.finish(MC.player);
    }
}
