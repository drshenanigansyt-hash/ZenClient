package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.phys.Vec3;

/** Fireballs in the air: boxed, and the ones flying at you trigger a warning on screen and a sound. */
public class FireballWarning extends BwEsp {
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "A ping when a fireball heads your way", true));
    private final Set<UUID> warned = new HashSet<>();
    private double closest = -1.0;

    public FireballWarning() {
        super("Fireball Warning", "Boxes every fireball and warns you, with a sound, when one is flying at you.");
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }
        this.targets.clear();
        this.tags.clear();
        this.closest = -1.0;
        Vec3 me = MC.player.getEyePosition();
        for (Fireball f : MC.level.getEntitiesOfClass(Fireball.class, MC.player.getBoundingBox().inflate(64.0))) {
            Vec3 v = f.getDeltaMovement();
            Vec3 to = me.subtract(f.position());
            double dist = to.length();
            boolean incoming = v.lengthSqr() > 0.001 && dist > 0.5 && v.normalize().dot(to.normalize()) > 0.9;
            int c = incoming ? 0xFFFF3B30 : 0xFFFF9F43;
            this.targets.add(new EspModule.Target(f.getBoundingBox().inflate(0.3), c, f.getUUID(), null));
            if (incoming) {
                this.tag(f.position().add(0.0, 0.8, 0.0), Lang.t("FIREBALL") + " · " + Math.round(dist) + "m", c);
                if (this.closest < 0.0 || dist < this.closest) {
                    this.closest = dist;
                }
                if (this.warned.add(f.getUUID()) && (Boolean)this.sound.get()) {
                    Bedwars.ping(1.8F);
                }
            }
        }
        if (this.warned.size() > 64) {
            this.warned.clear();
        }
        this.setCount(this.targets.size());
    }

    @Override
    public void renderHud(GuiGraphics g) {
        super.renderHud(g);
        if (this.closest >= 0.0 && MC.screen == null) {
            Bedwars.banner(g, Lang.f("FIREBALL INCOMING · %dm", Math.round(this.closest)), 0xFFFF5A46, 0.3F, 1.6F);
        }
    }
}
