package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class PearlTracker extends EspModule implements WorldDrawable {
    private static final double GRAVITY = 0.03;
    private static final double DRAG = 0.99;
    private static final int MAX_TICKS = 300;
    private final Setting.Bool own = this.add(new Setting.Bool("Own pearls", "Also follow the pearls you throw yourself", false));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -1680129));
    private final List<PearlTracker.Flight> flights = new ArrayList<>();

    public PearlTracker() {
        super("Pearl Tracker", "Shows where the ender pearls thrown by other players will land.");
    }

    @Override
    public void onTick() {
        this.flights.clear();
        if (MC.level != null && MC.player != null) {
            for (Entity e : MC.level.entitiesForRendering()) {
                if (e instanceof ThrownEnderpearl pearl) {
                    Entity owner = pearl.getOwner();
                    if (owner != MC.player || (Boolean)this.own.get()) {
                        this.flights.add(this.simulate(pearl, owner == null ? Lang.t("someone") : owner.getName().getString()));
                    }
                }
            }
        }
    }

    private PearlTracker.Flight simulate(ThrownEnderpearl pearl, String thrower) {
        List<Vec3> path = new ArrayList<>();
        Vec3 pos = pearl.position();
        Vec3 velocity = pearl.getDeltaMovement();
        path.add(pos);

        for (int i = 0; i < 300; i++) {
            velocity = velocity.add(0.0, -0.03, 0.0).scale(0.99);
            Vec3 next = pos.add(velocity);
            BlockHitResult hit = MC.level.clip(new ClipContext(pos, next, Block.COLLIDER, Fluid.NONE, pearl));
            if (hit.getType() != Type.MISS) {
                path.add(hit.getLocation());
                return new PearlTracker.Flight(path, hit.getLocation(), thrower);
            }

            path.add(next);
            pos = next;
            if (next.y < MC.level.getMinY() - 64) {
                break;
            }
        }

        return new PearlTracker.Flight(path, (Vec3)null, thrower);
    }

    @Override
    public String info() {
        return String.valueOf(this.flights.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        for (PearlTracker.Flight f : this.flights) {
            if (f.landing != null) {
                out.add(new EspModule.Target(AABB.ofSize(f.landing, 0.6, 0.6, 0.6), (Integer)this.color.get(), null, f.thrower));
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        for (PearlTracker.Flight f : this.flights) {
            for (int i = 1; i < f.path.size(); i++) {
                Vec3 a = f.path.get(i - 1);
                Vec3 b = f.path.get(i);
                drawer.line(a.x, a.y, a.z, b.x, b.y, b.z, (Integer)this.color.get());
            }
        }
    }

    public List<Vec3> landings() {
        return this.flights.stream().map(PearlTracker.Flight::landing).toList();
    }

    private record Flight(List<Vec3> path, Vec3 landing, String thrower) {
    }
}
