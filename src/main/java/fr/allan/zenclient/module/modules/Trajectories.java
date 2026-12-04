package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class Trajectories extends Module implements WorldDrawable {
    private final Setting.Bool idleBow = this.add(
        new Setting.Bool("Bow when idle", "Show a full-power path while holding a bow (not only while drawing)", true)
    );
    private final Setting.Number maxTicks = this.add(new Setting.Number("Max flight time", "Simulated ticks", 150.0, 10.0, 2000.0).curved(2.0));
    private final Setting.Color pathColor = this.add(new Setting.Color("Path colour", "", -26052));
    private final Setting.Color hitColor = this.add(new Setting.Color("Hit colour", "", -10682448));
    private final List<Vec3> path = new ArrayList<>();
    private Vec3 landing;
    private boolean hitEntity;

    public Trajectories() {
        super("Trajectories", "Shows where your arrows, pearls and other projectiles will land.", Category.RENDER);
        this.defaultKey(85);
    }

    private Trajectories.Profile profileFor(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof BowItem) {
            if (MC.player.isUsingItem() && MC.player.getUseItem() == stack) {
                float power = BowItem.getPowerForTime(MC.player.getTicksUsingItem());
                return power < 0.1F ? null : new Trajectories.Profile(power * 3.0, 0.05, 0.99, 0.0F);
            } else {
                return this.idleBow.get() ? new Trajectories.Profile(3.0, 0.05, 0.99, 0.0F) : null;
            }
        } else if (item instanceof CrossbowItem) {
            return CrossbowItem.isCharged(stack) ? new Trajectories.Profile(3.15, 0.05, 0.99, 0.0F) : null;
        } else if (item == Items.TRIDENT) {
            return new Trajectories.Profile(2.5, 0.05, 0.99, 0.0F);
        } else if (item == Items.ENDER_PEARL || item == Items.SNOWBALL || item == Items.EGG) {
            return new Trajectories.Profile(1.5, 0.03, 0.99, 0.0F);
        } else if (item == Items.SPLASH_POTION || item == Items.LINGERING_POTION) {
            return new Trajectories.Profile(0.5, 0.05, 0.99, -20.0F);
        } else if (item == Items.EXPERIENCE_BOTTLE) {
            return new Trajectories.Profile(0.7, 0.07, 0.99, -20.0F);
        } else {
            return item == Items.WIND_CHARGE ? new Trajectories.Profile(1.5, 0.0, 1.0, 0.0F) : null;
        }
    }

    public int pathPoints() {
        return this.path.size();
    }

    @Override
    public void onDisable() {
        this.path.clear();
        this.landing = null;
    }

    @Override
    public void onTick() {
        this.path.clear();
        this.landing = null;
        this.hitEntity = false;
        if (MC.player != null && MC.level != null) {
            Trajectories.Profile profile = null;

            for (ItemStack stack : new ItemStack[]{MC.player.getMainHandItem(), MC.player.getOffhandItem()}) {
                profile = this.profileFor(stack);
                if (profile != null) {
                    break;
                }
            }

            if (profile != null) {
                float pitch = MC.player.getXRot() + profile.pitchOffset;
                float yaw = MC.player.getYRot();
                double cp = Math.cos(Math.toRadians(-pitch));
                Vec3 dir = new Vec3(-Math.sin(Math.toRadians(yaw)) * cp, Math.sin(Math.toRadians(-pitch)), Math.cos(Math.toRadians(yaw)) * cp);
                Vec3 pos = MC.player.getEyePosition().add(0.0, -0.1, 0.0);
                Vec3 vel = dir.scale(profile.speed);
                this.path.add(pos);

                for (int i = 0; i < this.maxTicks.get(); i++) {
                    Vec3 next = pos.add(vel);
                    BlockHitResult block = MC.level.clip(new ClipContext(pos, next, Block.COLLIDER, Fluid.NONE, MC.player));
                    Vec3 end = block.getType() == Type.MISS ? next : block.getLocation();
                    Entity struck = null;
                    Vec3 strikePoint = null;
                    double best = end.distanceToSqr(pos);

                    for (Entity e : MC.level.getEntities(MC.player, new AABB(pos, end).inflate(1.0), ex -> ex.isPickable() && !ex.isSpectator())) {
                        Optional<Vec3> hit = e.getBoundingBox().inflate(0.3).clip(pos, end);
                        if (hit.isPresent() && hit.get().distanceToSqr(pos) < best) {
                            best = hit.get().distanceToSqr(pos);
                            struck = e;
                            strikePoint = hit.get();
                        }
                    }

                    if (struck != null) {
                        this.path.add(strikePoint);
                        this.landing = strikePoint;
                        this.hitEntity = true;
                        return;
                    }

                    this.path.add(end);
                    if (block.getType() != Type.MISS) {
                        this.landing = end;
                        return;
                    }

                    pos = next;
                    if (next.y < MC.level.getMinY() - 64) {
                        return;
                    }

                    vel = vel.scale(profile.drag).add(0.0, -profile.gravity, 0.0);
                }
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        if (this.path.size() >= 2) {
            int color = this.hitEntity ? (Integer)this.hitColor.get() : (Integer)this.pathColor.get();

            for (int i = 1; i < this.path.size(); i++) {
                Vec3 a = this.path.get(i - 1);
                Vec3 b = this.path.get(i);
                drawer.line(a.x, a.y, a.z, b.x, b.y, b.z, color);
            }

            if (this.landing != null) {
                drawer.box(new AABB(this.landing, this.landing).inflate(0.25), this.hitEntity ? (Integer)this.hitColor.get() : -1);
            }
        }
    }

    private record Profile(double speed, double gravity, double drag, float pitchOffset) {
    }
}
