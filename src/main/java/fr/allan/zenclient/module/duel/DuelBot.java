package fr.allan.zenclient.module.duel;

import fr.allan.zenclient.mixin.LivingEntityAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class DuelBot {
    public static final String TAG = "zc_bot_crystal";
    private static final AABB ARENA = new AABB(-14.0, 290.0, -14.0, 14.0, 330.0, 14.0);
    private static volatile DuelBot.Arm arm;
    public static volatile int totemsLeft;
    public static volatile int pops;
    public static volatile IntConsumer onPop;
    public static volatile Function<MinecraftServer, ServerPlayer> foeLookup;
    public static volatile Consumer<String> trace;
    public static volatile CrystalBrain lastBrain;
    public static volatile long nanos;
    public static volatile long ticksRun;
    private static boolean registered;
    private static DuelBot.Arm active;
    private static Husk bot;
    private static CrystalBrain brain;
    private static int stock;
    private static boolean hadTotem;
    private static long refillAt;
    private static long regenUntil;
    private static long nextRegen;
    private static boolean eating;
    private static ItemStack savedMain = ItemStack.EMPTY;
    private static int foePopBase;
    private static int errors;
    private static final HashMap<Integer, Integer> bornAt = new HashMap<>();
    private static final LevelArena LEVEL_ARENA = new LevelArena();

    private DuelBot() {
    }

    public static synchronized void register() {
        if (!registered) {
            registered = true;
            ServerTickEvents.END_SERVER_TICK.register(DuelBot::tick);
        }
    }

    public static void arm(BotSkill skill, int totems, UUID player) {
        totemsLeft = totems;
        pops = 0;
        arm = new DuelBot.Arm(skill, totems, player);
    }

    public static void disarm() {
        arm = null;
    }

    public static void tick(MinecraftServer server) {
        DuelBot.Arm a = arm;
        if (a != active) {
            if (bot != null || active != null) {
                reset(server);
            }

            active = a;
            if (a == null) {
                return;
            }
        }

        if (a != null) {
            long t0 = System.nanoTime();

            try {
                run(server, a);
                nanos = nanos + (System.nanoTime() - t0);
                ticksRun++;
            } catch (RuntimeException e) {
                if (++errors <= 3) {
                    System.err.println("[ZenClient] Duel bot error: " + e);
                    e.printStackTrace();
                }

                if (errors >= 20) {
                    arm = null;
                }
            }
        }
    }

    private static void reset(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level != null) {
            clearCrystals(level, false);
        }

        bot = null;
        brain = null;
        eating = false;
        bornAt.clear();
    }

    private static void clearCrystals(ServerLevel level, boolean all) {
        for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, ARENA)) {
            if (all || c.getTags().contains("zc_bot_crystal")) {
                c.discard();
            }
        }
    }

    private static Husk find(ServerLevel level) {
        for (Husk h : level.getEntitiesOfClass(Husk.class, ARENA)) {
            if (h.isAlive() && h.getTags().contains("zc_duel")) {
                return h;
            }
        }

        return null;
    }

    private static int popsOf(ServerPlayer p) {
        return p.getStats().getValue(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING));
    }

    private static void run(MinecraftServer server, DuelBot.Arm a) {
        ServerLevel level = server.overworld();
        Function<MinecraftServer, ServerPlayer> lookup = foeLookup;
        ServerPlayer player = lookup != null ? lookup.apply(server) : server.getPlayerList().getPlayer(a.player);
        if (level != null && player != null && player.isAlive() && player.level() == level && !player.isSpectator()) {
            if (bot == null || bot.isRemoved() || !bot.isAlive()) {
                if (bot != null) {
                    bot = null;
                    brain = null;
                    eating = false;
                    clearCrystals(level, false);
                }

                Husk found = find(level);
                if (found == null) {
                    return;
                }

                bot = found;
                found.removeFreeWill();
                found.setAggressive(true);
                brain = new CrystalBrain(a.skill, found.getUUID().getLeastSignificantBits() ^ level.getGameTime());
                lastBrain = brain;
                stock = Math.max(0, a.totems - 1);
                hadTotem = a.totems > 0 && found.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
                refillAt = -1L;
                regenUntil = -1L;
                eating = false;
                bornAt.clear();
                foePopBase = popsOf(player);
                totemsLeft = a.totems;
                pops = 0;
            }

            long now = level.getGameTime();
            int tick = (int)now;
            Husk b = bot;
            if ((now & 15L) == 0L) {
                b.setAggressive(true);
            }

            boolean has = b.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || b.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
            if (hadTotem && !has) {
                hadTotem = false;
                pops++;
                totemsLeft = stock;
                regenUntil = now + 900L;
                nextRegen = now + 25L;
                if (stock > 0) {
                    refillAt = now + a.skill.retotem;
                }

                IntConsumer callback = onPop;
                if (callback != null) {
                    callback.accept(stock);
                }
            }

            if (!has && stock > 0 && refillAt >= 0L && now >= refillAt) {
                b.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                hadTotem = true;
                stock--;
                refillAt = -1L;
                totemsLeft = stock + 1;
            }

            if (now < regenUntil && now >= nextRegen) {
                b.heal(1.0F);
                nextRegen += 25L;
            }

            DamageSource blast = level.damageSources().explosion((Entity)null, (Entity)null);
            Fighter me = new Fighter();
            Fighter foe = new Fighter();
            fill(me, b, level, blast);
            fill(foe, player, level, blast);
            me.totemReady = hadTotem;
            me.spareTotems = stock;
            me.pops = pops;
            foe.pops = popsOf(player) - foePopBase;
            Inventory inv = player.getInventory();
            int total = 0;

            for (int i = 0; i < 36; i++) {
                ItemStack s = inv.getItem(i);
                if (s.is(Items.TOTEM_OF_UNDYING)) {
                    total += s.getCount();
                }
            }

            boolean off = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
            if (off) {
                total += player.getOffhandItem().getCount();
            }

            foe.totemReady = off || player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
            foe.spareTotems = Math.max(0, total - (foe.totemReady ? 1 : 0));
            List<CrystalBrain.Crystal> crystals = new ArrayList<>();
            List<Integer> ids = new ArrayList<>();

            for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, ARENA)) {
                CrystalBrain.Crystal v = new CrystalBrain.Crystal();
                v.id = c.getId();
                v.x = c.getX();
                v.y = c.getY();
                v.z = c.getZ();
                v.mine = c.getTags().contains("zc_bot_crystal");
                v.born = bornAt.computeIfAbsent(v.id, k -> tick);
                crystals.add(v);
                ids.add(v.id);
            }

            bornAt.keySet().retainAll(ids);
            LEVEL_ARENA.set(level, me, b, foe, player);
            CrystalBrain.Plan plan = brain.think(tick, me, foe, crystals, LEVEL_ARENA);
            Consumer<String> tracer = trace;
            if (tracer != null && plan.act != CrystalBrain.Act.NONE) {
                tracer.accept(
                    String.format(
                        "t=%d %s %s hp %.1f foe %.1f inv %d/%d", tick, plan.act, plan.why, me.ehp(), foe.ehp(), me.invulnerableTime, foe.invulnerableTime
                    )
                );
            }

            execute(level, player, b, a.skill, plan, tick);
            if (plan.eatDone) {
                finishEat(b, now);
            } else if (eating && (now & 3L) == 0L) {
                level.playSound((Player)null, b.getX(), b.getY(), b.getZ(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 0.6F, 1.0F);
            }

            walk(b, a.skill, plan);
            face(b, a.skill, plan);
        }
    }

    public static void fill(Fighter f, LivingEntity e, ServerLevel level, DamageSource blast) {
        f.x = e.getX();
        f.y = e.getY();
        f.z = e.getZ();
        Vec3 dm = e.getDeltaMovement();
        f.vx = dm.x;
        f.vz = dm.z;
        f.health = e.getHealth();
        f.absorption = e.getAbsorptionAmount();
        f.maxHealth = e.getMaxHealth();
        f.armor = e.getArmorValue();
        f.toughness = e.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        f.protection = EnchantmentHelper.getDamageProtection(level, e, blast);
        MobEffectInstance res = e.getEffect(MobEffects.RESISTANCE);
        f.resistance = res == null ? -1 : res.getAmplifier();
        f.invulnerableTime = e.invulnerableTime;
        f.lastHurt = fr.allan.zenclient.late.Access.of(LivingEntityAccessor.class, e).zenclient$lastHurt();
        f.onGround = e.onGround();
        f.width = e.getBbWidth();
        f.height = e.getBbHeight();
        f.eye = e.getEyeHeight();
        f.player = e instanceof Player;
    }

    private static void execute(ServerLevel level, ServerPlayer player, Husk b, BotSkill skill, CrystalBrain.Plan plan, int tick) {
        switch (plan.act) {
            case PLACE:
                int id = placeCrystal(level, b, plan.bx, plan.by, plan.bz, "zc_bot_crystal");
                if (id >= 0) {
                    bornAt.put(id, tick);
                }
                break;
            case BREAK:
                breakCrystal(level, b, plan.crystal, skill.breakReach + 0.6);
                break;
            case MELEE:
                AABB pb = player.getBoundingBox();
                if (CrystalMath.distToBox(b.getX(), b.getEyeY(), b.getZ(), pb.minX, pb.minY, pb.minZ, pb.maxX, pb.maxY, pb.maxZ) <= 3.2) {
                    boolean hungry = player.hasEffect(MobEffects.HUNGER);
                    b.swing(InteractionHand.MAIN_HAND);
                    b.doHurtTarget(level, player);
                    if (!hungry && player.hasEffect(MobEffects.HUNGER)) {
                        player.removeEffect(MobEffects.HUNGER);
                    }
                }
                break;
            case EAT:
                if (!eating) {
                    eating = true;
                    savedMain = b.getMainHandItem().copy();
                    b.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
                }
        }
    }

    public static int placeCrystal(ServerLevel level, LivingEntity actor, int x, int y, int z, String tag) {
        BlockPos base = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(base);
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) {
            BlockPos above = base.above();
            if (level.isEmptyBlock(above)) {
                AABB box = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
                if (level.getEntities((Entity)null, box).isEmpty()) {
                    EndCrystal crystal = new EndCrystal(level, above.getX() + 0.5, above.getY(), above.getZ() + 0.5);
                    crystal.setShowBottom(false);
                    crystal.addTag(tag);
                    level.addFreshEntity(crystal);
                    level.gameEvent(actor, GameEvent.ENTITY_PLACE, above);
                    actor.swing(InteractionHand.MAIN_HAND);
                    return crystal.getId();
                }
            }
        }

        return -1;
    }

    public static boolean breakCrystal(ServerLevel level, LivingEntity actor, int id, double reach) {
        if (level.getEntity(id) instanceof EndCrystal c && !c.isRemoved()) {
            AABB box = c.getBoundingBox();
            if (CrystalMath.distToBox(actor.getX(), actor.getEyeY(), actor.getZ(), box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ) <= reach) {
                actor.swing(InteractionHand.MAIN_HAND);
                DamageSource source = actor instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().mobAttack(actor);
                c.hurtServer(level, source, 1.0F);
                return true;
            }
        }

        return false;
    }

    private static void finishEat(Husk b, long now) {
        if (eating) {
            eating = false;
            b.setItemSlot(EquipmentSlot.MAINHAND, savedMain);
            savedMain = ItemStack.EMPTY;
            b.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
            if (now >= regenUntil) {
                nextRegen = now + 25L;
            }

            regenUntil = Math.max(regenUntil, now + 100L);
        }
    }

    private static void walk(Husk b, BotSkill skill, CrystalBrain.Plan plan) {
        walkEntity(b, skill.accel, plan.wishX, plan.wishZ, plan.jump);
    }

    public static void walkEntity(LivingEntity b, double accel, double wishX, double wishZ, boolean jump) {
        Vec3 dm = b.getDeltaMovement();
        double friction = b.onGround() ? 0.546 : 0.91;
        double cx = dm.x / friction;
        double cz = dm.z / friction;
        double ax = wishX - cx;
        double az = wishZ - cz;
        double len = Math.hypot(ax, az);
        if (len > accel) {
            ax *= accel / len;
            az *= accel / len;
        }

        double nx = cx + ax;
        double nz = cz + az;
        if (Math.abs(b.getX() + nx) > 10.4) {
            nx = 0.0;
        }

        if (Math.abs(b.getZ() + nz) > 10.4) {
            nz = 0.0;
        }

        double ny = dm.y;
        if (jump && b.onGround()) {
            ny = 0.42;
        }

        b.setDeltaMovement(nx, ny, nz);
    }

    private static float approach(float cur, float target, float step) {
        float d = Mth.wrapDegrees(target - cur);
        return cur + Mth.clamp(d, -step, step);
    }

    private static void face(Husk b, BotSkill skill, CrystalBrain.Plan plan) {
        faceEntity(b, skill.turn, plan.lookX, plan.lookY, plan.lookZ);
    }

    public static void faceEntity(LivingEntity b, double turn, double lookX, double lookY, double lookZ) {
        double dx = lookX - b.getX();
        double dy = lookY - b.getEyeY();
        double dz = lookZ - b.getZ();
        float yaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float pitch = (float)(-(Mth.atan2(dy, Math.hypot(dx, dz)) * (180.0 / Math.PI)));
        float ny = approach(b.getYRot(), yaw, (float)turn);
        float np = approach(b.getXRot(), pitch, (float)turn);
        b.setYRot(ny);
        b.setYHeadRot(ny);
        b.setYBodyRot(ny);
        b.setXRot(Mth.clamp(np, -90.0F, 90.0F));
    }

    public static final class Arm {
        final BotSkill skill;
        final int totems;
        final UUID player;

        Arm(BotSkill skill, int totems, UUID player) {
            this.skill = skill;
            this.totems = totems;
            this.player = player;
        }
    }
}
