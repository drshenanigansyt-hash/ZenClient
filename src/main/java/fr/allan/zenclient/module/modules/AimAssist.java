package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import java.util.Optional;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class AimAssist extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance to a target (blocks)", 4.5, 1.0, 8.0));
    private final Setting.Number maxAngle = this.add(
        new Setting.Number("Max angle", "Targets further than this from your crosshair are ignored (degrees)", 45.0, 5.0, 180.0)
    );
    private final Setting.Number strength = this.add(new Setting.Number("Strength", "Percent of the remaining angle corrected every tick", 25.0, 1.0, 100.0));
    private final Setting.Number maxSpeed = this.add(new Setting.Number("Max speed", "Most it can turn in one tick (degrees)", 5.0, 0.5, 30.0));
    private final Setting.Choice<AimAssist.AimPoint> aimPoint = this.add(
        new Setting.Choice<>("Aim at", "Hitbox only turns until the crosshair is on the target", AimAssist.AimPoint.HITBOX)
    );
    private final Setting.Choice<AimAssist.Priority> priority = this.add(
        new Setting.Choice<>("Priority", "Which target to pick when several are in range", AimAssist.Priority.CROSSHAIR)
    );
    private final Setting.Bool vertical = this.add(new Setting.Bool("Vertical", "Also adjust up and down", true));
    private final Setting.Bool players = this.add(new Setting.Bool("Players", "Assist towards other players", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also assist towards hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool ignoreTeam = this.add(new Setting.Bool("Ignore team", "Skip players on your scoreboard team", true));
    private final Setting.Bool visibleOnly = this.add(new Setting.Bool("Visible only", "Ignore targets that are behind blocks", true));
    private final Setting.Bool onlyAttacking = this.add(new Setting.Bool("Only while attacking", "Only assist while the attack button is held", true));
    private final Setting.Bool weaponOnly = this.add(new Setting.Bool("Weapon only", "Only with a sword, axe, spear, mace or trident in your main hand", false));
    private LivingEntity target;

    public AimAssist() {
        super("Aim Assist", "Smoothly nudges your aim towards nearby targets.", Category.COMBAT);
        this.restoreOnLoad = false;
        this.defaultKey(82);
    }

    @Override
    public void onDisable() {
        this.target = null;
    }

    @Override
    public String info() {
        return this.target == null ? "" : this.target.getName().getString();
    }

    @Override
    public void onTick() {
        this.target = null;
        LocalPlayer player = MC.player;
        if (player != null && MC.level != null && MC.screen == null && !player.isSpectator()) {
            if (Modules.freecam == null || !Modules.freecam.isActive()) {
                if (!(Boolean)this.onlyAttacking.get() || MC.options.keyAttack.isDown()) {
                    if (!(Boolean)this.weaponOnly.get() || holdingWeapon(player)) {
                        Vec3 eye = player.getEyePosition();
                        float yaw = player.getYRot();
                        float pitch = player.getXRot();
                        Vec3 look = direction(yaw, pitch);
                        double maxRange = (Double)this.range.get();
                        double maxCone = (Double)this.maxAngle.get();
                        LivingEntity best = null;
                        Vec3 bestPoint = null;
                        double bestScore = Double.MAX_VALUE;

                        for (Entity entity : MC.level.entitiesForRendering()) {
                            if (this.canTarget(entity, player)) {
                                LivingEntity living = (LivingEntity)entity;
                                Vec3 point = this.pointOn(living, eye, look, maxRange);
                                Vec3 toPoint = point.subtract(eye);
                                double distance = toPoint.length();
                                if (!(distance > maxRange)) {
                                    double angle = angleBetween(look, toPoint);
                                    if (!(angle > maxCone) && (!(Boolean)this.visibleOnly.get() || visible(player, eye, point))) {
                                        double score = switch ((AimAssist.Priority)this.priority.get()) {
                                            case CROSSHAIR -> angle;
                                            case DISTANCE -> distance;
                                            case HEALTH -> living.getHealth();
                                        };
                                        if (score < bestScore) {
                                            bestScore = score;
                                            best = living;
                                            bestPoint = point;
                                        }
                                    }
                                }
                            }
                        }

                        if (best != null) {
                            this.target = best;
                            Vec3 to = bestPoint.subtract(eye);
                            double horizontal = Math.sqrt(to.x * to.x + to.z * to.z);
                            float wantedYaw = (float)(Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
                            float wantedPitch = (float)(-Math.toDegrees(Math.atan2(to.y, horizontal)));
                            float share = (float)((Double)this.strength.get() / 100.0);
                            float cap = ((Double)this.maxSpeed.get()).floatValue();
                            float stepYaw = Mth.clamp(Mth.wrapDegrees(wantedYaw - yaw) * share, -cap, cap);
                            float stepPitch = this.vertical.get() ? Mth.clamp((wantedPitch - pitch) * share, -cap, cap) : 0.0F;
                            player.setYRot(yaw + stepYaw);
                            player.setXRot(Mth.clamp(pitch + stepPitch, -90.0F, 90.0F));
                        }
                    }
                }
            }
        }
    }

    private boolean canTarget(Entity entity, LocalPlayer self) {
        if (entity != self && entity.isAlive() && !entity.isSpectator() && !entity.isInvisibleTo(self)) {
            boolean typeOk = entity instanceof Player ? (Boolean)this.players.get() : fr.allan.zenclient.module.CombatUtil.hostile(entity) && (Boolean)this.mobs.get();
            return typeOk && (!(Boolean)this.ignoreTeam.get() || !fr.allan.zenclient.module.CombatUtil.teammate(entity)) && !fr.allan.zenclient.util.Friends.is(entity);
        } else {
            return false;
        }
    }

    private Vec3 pointOn(LivingEntity entity, Vec3 eye, Vec3 look, double maxRange) {
        AABB box = entity.getBoundingBox();
        switch ((AimAssist.AimPoint)this.aimPoint.get()) {
            case HEAD:
                return entity.getEyePosition();
            case BODY:
                return box.getCenter();
            default:
                Optional<Vec3> hit = box.clip(eye, eye.add(look.scale(maxRange)));
                if (hit.isPresent()) {
                    return hit.get();
                } else {
                    Vec3 center = box.getCenter();
                    Vec3 along = eye.add(look.scale(eye.distanceTo(center)));
                    Vec3 edge = new Vec3(Mth.clamp(along.x, box.minX, box.maxX), Mth.clamp(along.y, box.minY, box.maxY), Mth.clamp(along.z, box.minZ, box.maxZ));
                    return edge.add(center.subtract(edge).scale(0.1));
                }
        }
    }

    private static boolean visible(LocalPlayer player, Vec3 eye, Vec3 point) {
        BlockHitResult result = MC.level.clip(new ClipContext(eye, point, Block.COLLIDER, Fluid.NONE, player));
        return result.getType() == Type.MISS;
    }

    static boolean holdingWeapon(LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SPEARS) || stack.is(Items.MACE) || stack.is(Items.TRIDENT);
    }

    private static Vec3 direction(float yawDegrees, float pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        return new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
    }

    private static double angleBetween(Vec3 a, Vec3 b) {
        double lengths = a.length() * b.length();
        return lengths < 1.0E-9 ? 0.0 : Math.toDegrees(Math.acos(Mth.clamp(a.dot(b) / lengths, -1.0, 1.0)));
    }

    public enum AimPoint {
        HITBOX("Hitbox"),
        HEAD("Head"),
        BODY("Body");

        private final String label;

        AimPoint(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public enum Priority {
        CROSSHAIR("Crosshair"),
        DISTANCE("Distance"),
        HEALTH("Health");

        private final String label;

        Priority(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
