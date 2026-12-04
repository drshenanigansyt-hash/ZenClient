package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A local-only effect (only you see and hear it) when something you hit in the last 3 seconds dies. */
public class KillEffects extends Module {
    private static final long WINDOW_MS = 3000L;

    private final Setting.Choice<Effect> effect = this.add(new Setting.Choice<>("Kill effect", "What plays when your target dies", Effect.LIGHTNING));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Kill mobs too", "Also play it for mobs, not only players", false));

    private static final class Hit {
        final LivingEntity entity;
        long at;
        Vec3 last;

        Hit(LivingEntity e, long at) {
            this.entity = e;
            this.at = at;
            this.last = e.position();
        }
    }

    private final Map<Integer, Hit> hits = new LinkedHashMap<>();
    private Object levelSeen;

    public KillEffects() {
        super("Kill Effects", "Lightning, particles or a chime that only you see when something you hit dies.", Category.STYLE);
    }

    /** Lead hook: you attacked an entity. */
    public void onAttack(Entity e) {
        if (!this.isActive() || !(e instanceof LivingEntity le) || e == MC.player) {
            return;
        }
        if (!(e instanceof Player) && !this.mobs.get()) {
            return;
        }
        if (this.hits.size() > 32) {
            this.hits.clear();
        }
        this.hits.put(e.getId(), new Hit(le, System.currentTimeMillis()));
    }

    @Override
    public void onDisable() {
        this.hits.clear();
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            this.hits.clear();
            return;
        }
        if (this.levelSeen != MC.level) {
            this.levelSeen = MC.level;
            this.hits.clear();
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Hit> it = this.hits.values().iterator();
        while (it.hasNext()) {
            Hit h = it.next();
            LivingEntity e = h.entity;
            boolean dead = e.isDeadOrDying()
                || e.isRemoved() && e.getRemovalReason() == Entity.RemovalReason.KILLED;
            if (dead) {
                it.remove();
                this.play(h.last);
            } else if (now - h.at > WINDOW_MS || e.isRemoved()) {
                it.remove();
            } else {
                h.last = e.position();
            }
        }
    }

    private void play(Vec3 at) {
        Effect fx = this.effect.get();
        if (fx == Effect.LIGHTNING || fx == Effect.ALL) {
            // Client-only bolt: visualOnly never damages or sets fire, and the bolt plays its own thunder on the client.
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(MC.level, EntitySpawnReason.EVENT);
            if (bolt != null) {
                bolt.setPos(at.x, at.y, at.z);
                bolt.setVisualOnly(true);
                MC.level.addEntity(bolt);
            }
        }
        if (fx == Effect.PARTICLES || fx == Effect.ALL) {
            for (int i = 0; i < 40; i++) {
                double a = Math.random() * Math.PI * 2.0;
                double sp = 0.05 + Math.random() * 0.25;
                double up = 0.1 + Math.random() * 0.35;
                MC.level.addParticle(i % 3 == 0 ? ParticleTypes.TOTEM_OF_UNDYING : (i % 3 == 1 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD),
                    at.x, at.y + 1.0, at.z, Math.cos(a) * sp, up, Math.sin(a) * sp);
            }
        }
        if (fx == Effect.SOUND || fx == Effect.ALL) {
            MC.level.playLocalSound(at.x, at.y, at.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.4F, false);
        }
    }

    public enum Effect {
        LIGHTNING("Lightning"),
        PARTICLES("Particles"),
        SOUND("Sound"),
        ALL("All");

        private final String label;

        Effect(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
