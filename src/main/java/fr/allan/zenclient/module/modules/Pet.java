package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.phys.Vec3;

/**
 * A cosmetic pet only you can see: a mini iron golem (buff, named "Fable 5.2 Σ" by default) that stays near you on a
 * leash (turning the camera does not move it, so you can look at it), catches up when you walk off, teleports when you
 * fly off, and flexes now and then. Options: stay in place, hover, glow, rainbow name, a poppy and hearts when you crouch
 * next to it, a particle trail, and short reactions to what happens to you (hurt, low health, hungry, nightfall).
 * It exists only in your own client (a negative entity id the server never hears about): it can't be hit, pushed or
 * targeted, and makes no sound.
 */
public class Pet extends Module {
    private static final int ID = -0x5161A;
    private final Setting.Text name = this.add(new Setting.Text("Name", "What the pet is called", "Fable 5.2 Σ"));
    private final Setting.Choice<Kind> kind = this.add(new Setting.Choice<>("Kind", "Which animal it is (Flex and Flower are the golem's own)", Kind.GOLEM));
    private final Setting.Bool showLevel = this.add(new Setting.Bool("Level", "Show its level after its name: it grows with the time it spends with you", true));
    private final Setting.Action trick = this.add(new Setting.Action("Trick", "Make it do a trick now (a jump and a spin; the golem flexes too)", this::doTrick));
    private final Setting.Number size = this.add(new Setting.Number("Size", "Pet size (1 = a full iron golem)", 0.4, 0.15, 1.0));
    private final Setting.Number leash = this.add(new Setting.Number("Follow distance", "How far you can walk before it follows you (blocks)", 3.0, 1.5, 10.0));
    private final Setting.Number speed = this.add(new Setting.Number("Speed", "How fast it catches up", 1.0, 0.3, 3.0));
    private final Setting.Bool stay = this.add(new Setting.Bool("Stay", "Sit where it is and stop following (it comes back if you go more than 48 blocks away)", false));
    private final Setting.Bool hover = this.add(new Setting.Bool("Hover", "Float a little above the ground, bobbing up and down", false));
    private final Setting.Bool glow = this.add(new Setting.Bool("Glow", "Outline it so you can see it through walls", false));
    private final Setting.Bool rainbow = this.add(new Setting.Bool("Rainbow name", "Its name cycles through the colours", false));
    private final Setting.Bool flex = this.add(new Setting.Bool("Flex", "Raise its arms every few seconds", true));
    private final Setting.Bool flower = this.add(new Setting.Bool("Flower", "Crouch next to it: it holds out a poppy and shows hearts", true));
    private final Setting.Bool trail = this.add(new Setting.Bool("Trail", "Leave sparkles behind when it walks", false));
    private final Setting.Bool reactions = this.add(
        new Setting.Bool("Reactions", "Says a few words above its head when you get hurt, are low on health or food, and at nightfall", true)
    );
    private Mob pet;
    private Kind spawnedKind;
    private int trickTicks;
    private long minutes = -1L;
    private long minuteTick;
    // Where it stands; Hover only lifts what is drawn
    private Vec3 ground;
    private ClientLevel level;
    private long ticks;
    private float lastHealth = -1.0F;
    private boolean warnedHealth;
    private boolean warnedFood;
    private boolean wasNight;
    private int crouchTicks;
    private String speech;
    private int speechTicks;

    public Pet() {
        super(
            "Pet",
            "A buff mini iron golem only you can see that follows you around, flexes, gives you a poppy and reacts to what happens to you. Named Fable 5.2 Σ by default.",
            Category.STYLE
        );
    }

    private void spawn() {
        this.level = MC.level;
        this.spawnedKind = this.kind.get();
        this.pet = create(this.spawnedKind);
        this.pet.setId(ID);
        this.pet.noPhysics = true;
        this.pet.setSilent(true);
        this.pet.setInvulnerable(true);
        this.pet.setCustomNameVisible(true);
        Vec3 at = this.spot();
        this.pet.snapTo(at.x, at.y, at.z, MC.player.getYRot(), 0.0F);
        this.ground = at;
        MC.level.addEntity(this.pet);
        this.lastHealth = MC.player.getHealth();
        this.wasNight = this.isNight();
        this.say(Lang.t("Hi!"));
    }

    private void despawn() {
        if (this.pet != null && this.level != null && this.level.getEntity(ID) == this.pet) {
            this.level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
        }
        this.pet = null;
        this.level = null;
    }

    /** Where it first appears: in front of you, a little to the right, so you see it. */
    private Vec3 spot() {
        double yaw = Math.toRadians(MC.player.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double rx = -fz, rz = fx;
        return MC.player.position().add(fx * 2.2 + rx * 1.0, 0, fz * 2.2 + rz * 1.0);
    }

    /**
     * Where it walks to. It only depends on where you are, not where you look: it stays put while you turn the camera
     * and only follows once you are more than Follow distance away, stopping a bit closer than that on its own side.
     */
    private Vec3 follow(Vec3 now) {
        Vec3 me = MC.player.position();
        double dx = now.x - me.x;
        double dz = now.z - me.z;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double limit = this.leash.get();
        if (this.stay.get() || flat <= limit) {
            return new Vec3(now.x, this.stay.get() ? now.y : me.y, now.z);
        }

        double close = Math.max(1.2, limit * 0.75);
        return new Vec3(me.x + dx / flat * close, me.y, me.z + dz / flat * close);
    }

    private boolean isNight() {
        long time = MC.level.getDayTime() % 24000L;
        return time >= 12500L && time < 23500L;
    }

    private void say(String text) {
        if (this.reactions.get()) {
            this.speech = text;
            this.speechTicks = 60;
        }
    }

    private void particles(ParticleOptions type, int count, double spread) {
        Vec3 p = this.pet.position();
        double h = this.pet.getBbHeight();
        for (int i = 0; i < count; i++) {
            MC.level.addParticle(
                type,
                p.x + (MC.level.random.nextDouble() - 0.5) * spread,
                p.y + h * (0.6 + MC.level.random.nextDouble() * 0.5),
                p.z + (MC.level.random.nextDouble() - 0.5) * spread,
                0.0,
                0.02,
                0.0
            );
        }
    }

    @Override
    public void onDisable() {
        this.despawn();
        this.speech = null;
        this.lastHealth = -1.0F;
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null) {
            this.pet = null;
            return;
        }
        if (this.pet == null || this.level != MC.level || this.pet.isRemoved() || this.spawnedKind != this.kind.get()) {
            this.despawn();
            this.spawn();
        }
        this.ticks++;
        this.countTime();
        AttributeInstance scale = this.pet.getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(this.size.get());
        this.react();
        this.pet.setCustomName(this.label());
        this.pet.setGlowingTag(this.glow.get());

        Vec3 now = this.ground;
        Vec3 target = this.follow(now);
        double tooFar = this.stay.get() ? 48.0 : 24.0;
        Vec3 next;
        if (now.distanceTo(MC.player.position()) > tooFar) {
            next = this.spot();
        } else {
            Vec3 d = target.subtract(now);
            double dist = d.length();
            double step = Math.min(dist, (0.25 + dist * 0.18) * this.speed.get());
            next = dist < 1.0E-3 ? now : now.add(d.scale(step / dist));
        }
        this.ground = next;
        double bob = this.hover.get() ? 0.6 + Math.sin(this.ticks * 0.12) * 0.15 : 0.0;
        // trick: a hop and a full turn
        double hop = 0.0;
        float spin = 0.0F;
        if (this.trickTicks > 0) {
            this.trickTicks--;
            double t = (20 - this.trickTicks) / 20.0;
            hop = Math.sin(t * Math.PI) * 1.2;
            spin = (float)(t * 360.0);
        }
        this.pet.setPos(next.x, next.y + bob + hop, next.z);
        double moved = new Vec3(next.x - now.x, 0, next.z - now.z).horizontalDistance();
        float yaw = moved > 0.02 ? (float)Math.toDegrees(Math.atan2(-(next.x - now.x), next.z - now.z))
            : (float)Math.toDegrees(Math.atan2(-(MC.player.getX() - next.x), MC.player.getZ() - next.z));
        yaw += spin;
        this.pet.setYRot(yaw);
        this.pet.setYHeadRot(yaw);
        this.pet.setYBodyRot(yaw);
        this.pet.walkAnimation.update(this.hover.get() ? 0.0F : (float)Math.min(1.0, moved * 4.0), 0.4F, 1.0F);
        if (this.trail.get() && moved > 0.05 && this.ticks % 2L == 0L) {
            this.particles(ParticleTypes.END_ROD, 1, 0.3);
        }

        // the sigma flex: the golem's own arm-raise animation
        if (this.flex.get() && this.ticks % 140L == 0L && this.pet instanceof IronGolem) {
            this.pet.handleEntityEvent((byte)4);
        }

        // Crouch next to it for a second: it holds out a poppy (the golem's own animation) and shows hearts
        boolean near = MC.player.isShiftKeyDown() && MC.player.position().distanceTo(this.pet.position()) < 3.0;
        this.crouchTicks = near ? this.crouchTicks + 1 : 0;
        if (this.flower.get() && this.crouchTicks == 20) {
            if (this.pet instanceof IronGolem) {
                this.pet.handleEntityEvent((byte)11);
            }
            this.particles(ParticleTypes.HEART, 5, 0.8);
            this.say(Lang.t("For you!"));
        }
    }

    /** A client-only creature of that kind: not pushable, not targetable, so it never gets in the way. */
    private static Mob create(Kind k) {
        return switch (k) {
            case WOLF -> new net.minecraft.world.entity.animal.wolf.Wolf(EntityType.WOLF, MC.level) {
                @Override
                public boolean isPushable() {
                    return false;
                }

                @Override
                public boolean isPickable() {
                    return false;
                }
            };
            case FOX -> new net.minecraft.world.entity.animal.fox.Fox(EntityType.FOX, MC.level) {
                @Override
                public boolean isPushable() {
                    return false;
                }

                @Override
                public boolean isPickable() {
                    return false;
                }
            };
            case CAT -> new net.minecraft.world.entity.animal.feline.Cat(EntityType.CAT, MC.level) {
                @Override
                public boolean isPushable() {
                    return false;
                }

                @Override
                public boolean isPickable() {
                    return false;
                }
            };
            case ALLAY -> new net.minecraft.world.entity.animal.allay.Allay(EntityType.ALLAY, MC.level) {
                @Override
                public boolean isPushable() {
                    return false;
                }

                @Override
                public boolean isPickable() {
                    return false;
                }
            };
            default -> new IronGolem(EntityType.IRON_GOLEM, MC.level) {
                @Override
                public boolean isPushable() {
                    return false;
                }

                @Override
                public boolean isPickable() {
                    return false;
                }
            };
        };
    }

    private void doTrick() {
        if (this.pet != null) {
            this.trickTicks = 20;
            if (this.pet instanceof IronGolem) {
                this.pet.handleEntityEvent((byte)4);
            }
            this.particles(ParticleTypes.HAPPY_VILLAGER, 6, 0.8);
        }
    }

    private static java.nio.file.Path timeFile() {
        return fr.allan.zenclient.config.Config.directory().resolve("pet.json");
    }

    /** Minutes spent together, kept in config/zenclient/pet.json; the level grows with them (slower and slower). */
    private void countTime() {
        if (this.minutes < 0L) {
            try {
                this.minutes = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(timeFile())).getAsJsonObject().get("minutes").getAsLong();
            } catch (java.io.IOException | RuntimeException e) {
                this.minutes = 0L;
            }
        }
        if (++this.minuteTick >= 1200L) {
            this.minuteTick = 0L;
            int before = this.level();
            this.minutes++;
            try {
                java.nio.file.Files.writeString(timeFile(), "{\"minutes\":" + this.minutes + "}");
            } catch (java.io.IOException ignored) {
            }
            if (this.level() > before) {
                this.say(Lang.f("Level %d!", this.level()));
                this.particles(ParticleTypes.TOTEM_OF_UNDYING, 20, 1.0);
            }
        }
    }

    /** 1 at the start, 2 after 10 minutes, 3 after 40, 4 after 90... (level² × 10 minutes). */
    private int level() {
        return 1 + (int)Math.sqrt(Math.max(0L, this.minutes) / 10.0);
    }

    public enum Kind {
        GOLEM("Iron golem"),
        WOLF("Wolf"),
        FOX("Fox"),
        CAT("Cat"),
        ALLAY("Allay");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    /** Things it says: one line at a time, shown after its name for 3 seconds. */
    private void react() {
        float health = MC.player.getHealth();
        if (this.lastHealth >= 0.0F && health < this.lastHealth - 0.5F) {
            this.say(Lang.t("Ouch!"));
            if (this.flex.get() && this.pet instanceof IronGolem) {
                this.pet.handleEntityEvent((byte)4);
            }
        }
        this.lastHealth = health;
        if (health <= 6.0F && !this.warnedHealth) {
            this.warnedHealth = true;
            this.say(Lang.t("Careful, you're low!"));
            this.particles(ParticleTypes.ANGRY_VILLAGER, 3, 0.6);
        } else if (health > 10.0F) {
            this.warnedHealth = false;
        }
        int food = MC.player.getFoodData().getFoodLevel();
        if (food <= 6 && !this.warnedFood) {
            this.warnedFood = true;
            this.say(Lang.t("Eat something!"));
        } else if (food > 10) {
            this.warnedFood = false;
        }
        boolean night = this.isNight();
        if (night && !this.wasNight) {
            this.say(Lang.t("Night is falling..."));
        }
        this.wasNight = night;
        if (this.speechTicks > 0 && --this.speechTicks == 0) {
            this.speech = null;
        }
    }

    private Component label() {
        MutableComponent text = Component.literal(this.name.get() + (this.showLevel.get() ? " · " + Lang.f("Lv %d", this.level()) : ""));
        if (this.rainbow.get()) {
            int rgb = Mth.hsvToRgb((this.ticks % 100L) / 100.0F, 0.7F, 1.0F);
            text = text.withStyle(s -> s.withColor(TextColor.fromRgb(rgb)));
        }
        if (this.speech != null) {
            text = text.append(Component.literal(" » " + this.speech).withStyle(s -> s.withColor(TextColor.fromRgb(0xFFE08A))));
        }
        return text;
    }
}
