package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.Vec3;

public class EntityEsp extends EspModule {
    private final Setting.Bool hostile = this.add(new Setting.Bool("Hostile mobs", "Zombies, creepers, skeletons, slimes...", true));
    private final Setting.Bool animals = this.add(new Setting.Bool("Animals", "Cows, pigs, horses, fish, axolotls...", false));
    private final Setting.Bool others = this.add(new Setting.Bool("Other mobs", "Villagers, golems, bats...", false));
    private final Setting.Bool vehicles = this.add(new Setting.Bool("Vehicles", "Minecarts (with a chest or a hopper too) and boats", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Maximum distance in blocks", 64.0, 8.0, 1024.0).curved(2.0));
    private final Setting.Color hostileColor = this.add(new Setting.Color("Hostile colour", "", -41860));
    private final Setting.Color animalColor = this.add(new Setting.Color("Animal colour", "", -10682448));
    private final Setting.Color otherColor = this.add(new Setting.Color("Other colour", "", -10696449));
    private final Setting.Color vehicleColor = this.add(new Setting.Color("Vehicle colour", "", -11684));

    public EntityEsp() {
        super("Entity ESP", "Highlights mobs, animals and vehicles through walls.");
    }

    private int colorOf(Entity e) {
        if (e instanceof VehicleEntity) {
            return this.vehicles.get() ? (Integer)this.vehicleColor.get() : 0;
        }

        if (!(e instanceof Mob)) {
            return 0;
        }

        MobCategory category = e.getType().getCategory();
        if (!(e instanceof Enemy) && category != MobCategory.MONSTER) {
            return switch (category) {
                case CREATURE, WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> this.animals.get() ? this.animalColor.get() : 0;
                default -> this.others.get() ? this.otherColor.get() : 0;
            };
        } else {
            return this.hostile.get() ? (Integer)this.hostileColor.get() : 0;
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null && MC.player != null) {
            double maxSq = (Double)this.range.get() * (Double)this.range.get();

            for (Entity e : MC.level.entitiesForRendering()) {
                if (!(e instanceof Player) && !(e.distanceToSqr(cameraPos) > maxSq)) {
                    int color = this.colorOf(e);
                    if (color != 0) {
                        double dx = e.xOld + (e.getX() - e.xOld) * tickDelta - e.getX();
                        double dy = e.yOld + (e.getY() - e.yOld) * tickDelta - e.getY();
                        double dz = e.zOld + (e.getZ() - e.zOld) * tickDelta - e.getZ();
                        out.add(new EspModule.Target(e.getBoundingBox().move(dx, dy, dz), color, e.getUUID(), e.getName().getString()));
                    }
                }
            }
        }
    }
}
