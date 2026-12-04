package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.duel.CrystalMath;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class DiveBomb extends Module {
    private static final double MACE_REACH = 3.5;
    private static final double CONE = 45.0;

    private final Setting.Number range = this.add(new Setting.Number("Range", "Dive at targets up to this far away (blocks)", 40.0, 8.0, 80.0));
    private final Setting.Number turnSpeed = this.add(
        new Setting.Number("Turn speed", "Most degrees your head turns towards the target each tick (a real, visible turn)", 20.0, 2.0, 60.0)
    );
    private final Setting.Bool rockets = this.add(new Setting.Bool("Rockets", "Fire a firework rocket from your hotbar to speed up while the target is far", true));
    private final Setting.Number rocketDelay = this.add(new Setting.Number("Rocket delay", "Minimum ticks between two rockets", 30.0, 10.0, 100.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Return to the slot you had after the hit", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also dive at hostile mobs; never animals, villagers or pets", false));

    private LivingEntity target;
    private int sinceRocket = 1000;
    private int cooldown;

    public DiveBomb() {
        super("Dive Bomb", "While gliding with an elytra, turns towards a target below you and smashes it with the mace.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onDisable() {
        this.target = null;
    }

    @Override
    public String info() {
        return this.target == null ? "" : this.target.getName().getString();
    }

    private static int maceSlot(LocalPlayer me) {
        return CombatUtil.hotbar(s -> s.is(Items.MACE));
    }

    @Override
    public void onTick() {
        this.sinceRocket++;
        if (this.cooldown > 0) {
            this.cooldown--;
        }
        this.target = null;
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (!me.isFallFlying() || me.isSpectator() || me.isDeadOrDying() || me.isUsingItem() || Modules.freecam != null && Modules.freecam.isActive()) {
            return;
        }

        // Closest qualifying target: below or level with you, and inside the cone of your view.
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        LivingEntity cand = CombatUtil.nearestTarget(this.range.get(), this.mobs.get());
        if (cand != null) {
            AABB b = cand.getBoundingBox();
            Vec3 c = b.getCenter();
            double d = me.distanceTo(cand);
            if (c.y <= me.getEyeY() + 1.0 && CombatUtil.offCrosshair(c) <= CONE && d < bestDist) {
                best = cand;
                bestDist = d;
            }
        }
        if (best == null) {
            return;
        }
        this.target = best;

        AABB box = best.getBoundingBox();
        Vec3 center = box.getCenter();
        Vec3 eye = me.getEyePosition();
        double toBox = CrystalMath.distToBox(eye.x, eye.y, eye.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);

        // Real, visible head turn towards the target.
        float[] a = CombatUtil.anglesTo(center);
        CombatUtil.turnTowards(a[0], a[1], 60.0, this.turnSpeed.get());

        int mace = maceSlot(me);
        int prev = me.getInventory().getSelectedSlot();

        // only hit what the crosshair is really on (vanilla's own pick, so vanilla's reach): no hits on a target you don't face
        boolean onTarget = MC.hitResult instanceof net.minecraft.world.phys.EntityHitResult ehr && ehr.getEntity() == best;
        if (onTarget && toBox <= MACE_REACH && mace >= 0 && this.cooldown == 0) {
            if (prev != mace) {
                me.getInventory().setSelectedSlot(mace);
            }
            MC.gameMode.attack(me, best);
            me.swing(InteractionHand.MAIN_HAND);
            if (this.switchBack.get() && prev != mace) {
                me.getInventory().setSelectedSlot(prev);
            }
            this.cooldown = 10;
            return;
        }

        if (this.rockets.get() && toBox > 12.0 && this.sinceRocket >= this.rocketDelay.get().intValue()) {
            int fw = CombatUtil.hotbar(s -> s.is(Items.FIREWORK_ROCKET));
            if (fw >= 0) {
                if (prev != fw) {
                    me.getInventory().setSelectedSlot(fw);
                }
                MC.gameMode.useItem(me, InteractionHand.MAIN_HAND);
                me.swing(InteractionHand.MAIN_HAND);
                if (prev != fw) {
                    me.getInventory().setSelectedSlot(prev);
                }
                this.sinceRocket = 0;
            }
        }
    }
}
