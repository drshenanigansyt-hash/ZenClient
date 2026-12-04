package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.duel.CrystalMath;
import fr.allan.zenclient.module.duel.Fighter;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Gear;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class CrystalAura extends Module {
    private final Setting.Number targetRange = this.add(new Setting.Number("Target range", "Only go for targets closer than this (blocks)", 10.0, 3.0, 14.0));
    private final Setting.Number placeRange = this.add(
        new Setting.Number("Place range", "Furthest block you place a crystal on (blocks; never more than your reach)", 4.5, 1.0, 6.0)
    );
    private final Setting.Number breakRange = this.add(
        new Setting.Number("Break range", "Furthest crystal you hit (blocks; never more than your reach)", 3.0, 1.0, 6.0)
    );
    private final Setting.Number minDamage = this.add(
        new Setting.Number("Min damage", "Only blast if it deals at least this to the target, unless it kills (2 = one heart)", 6.0, 1.0, 40.0)
    );
    private final Setting.Number maxSelfDamage = this.add(
        new Setting.Number("Max self damage", "Never blast if it would hurt you more than this (2 = one heart; 100 = no limit)", 6.0, 0.0, 100.0)
    );
    private final Setting.Bool suicideGuard = this.add(new Setting.Bool("Suicide guard", "Never blast if it would kill you. Turn off only for testing", true));
    private final Setting.Number minHealth = this.add(
        new Setting.Number("Min health", "Stop while your health (with absorption) is at or below this", 4.0, 0.0, 20.0)
    );
    private final Setting.Number placeDelay = this.add(new Setting.Number("Place delay", "Ticks between two placements (1 = every tick)", 1.0, 1.0, 10.0));
    private final Setting.Number breakDelay = this.add(new Setting.Number("Break delay", "Ticks between two breaks (1 = every tick)", 1.0, 1.0, 10.0));
    private final Setting.Bool timing = this.add(
        new Setting.Bool("Wait for cooldown", "Hold fire while the target's hit cooldown would swallow the blast", true)
    );
    private final Setting.Bool breakAny = this.add(
        new Setting.Bool("Break any crystal", "Also break crystals you did not place (the enemy's), when that hurts them enough and you little", true)
    );
    private final Setting.Bool autoSwitch = this.add(
        new Setting.Bool("Auto switch", "Select end crystals in the hotbar to place them (not needed if they are in your offhand)", true)
    );
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Return to the slot you had once there is no target", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also target hostile mobs (monsters, the Practice duel bot); never animals, villagers or pets", false));
    private final Setting.Bool ignoreTeam = this.add(new Setting.Bool("Ignore team", "Never target players on your scoreboard team", true));
    private LivingEntity target;
    private int sincePlace;
    private int sinceBreak;
    private int idleTicks;
    private int returnSlot = -1;
    private boolean warnedItems;
    private final Map<BlockPos, Long> placedAt = new HashMap<>();

    public CrystalAura() {
        super("Crystal Aura", "Places end crystals next to a nearby target and breaks them, using exact blast damage and keeping you safe.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        this.target = null;
        this.sincePlace = 0;
        this.sinceBreak = 0;
        this.warnedItems = false;
        this.placedAt.clear();
    }

    @Override
    public void onDisable() {
        this.restoreSlot();
        this.target = null;
    }

    @Override
    public String info() {
        return this.target == null ? "" : this.target.getName().getString();
    }

    private void restoreSlot() {
        if (this.returnSlot >= 0 && (Boolean)this.switchBack.get() && MC.player != null) {
            MC.player.getInventory().setSelectedSlot(this.returnSlot);
        }

        this.returnSlot = -1;
    }

    private static float protection(LivingEntity e) {
        float points = 0.0F;

        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = e.getItemBySlot(slot);
            points += Gear.level(s, Enchantments.PROTECTION) + 2 * Gear.level(s, Enchantments.BLAST_PROTECTION);
        }

        return points;
    }

    static Fighter fighter(LivingEntity e) {
        Fighter f = new Fighter();
        f.x = e.getX();
        f.y = e.getY();
        f.z = e.getZ();
        f.health = e.getHealth();
        f.absorption = e.getAbsorptionAmount();
        f.armor = e.getArmorValue();
        f.toughness = e.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        f.protection = protection(e);
        MobEffectInstance res = e.getEffect(MobEffects.RESISTANCE);
        f.resistance = res == null ? -1 : res.getAmplifier();
        f.player = e instanceof Player;
        return f;
    }

    static float damage(LivingEntity e, Fighter f, Vec3 centre, boolean exact) {
        float seen = exact ? ServerExplosion.getSeenPercent(centre, e) : 1.0F;
        return CrystalMath.expected(f, centre.x, centre.y, centre.z, seen, MC.level.getDifficulty().getId(), 0, false);
    }

    private static boolean holdsTotem(LivingEntity e) {
        return e.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || e.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    private LivingEntity nearestTarget(LocalPlayer me) {
        double range = (Double)this.targetRange.get();
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity e : MC.level.entitiesForRendering()) {
            boolean typeOk = e instanceof Player || (Boolean)this.mobs.get() && fr.allan.zenclient.module.CombatUtil.hostile(e);
            if (e != me && typeOk && e.isAlive() && !e.isSpectator() && (!(Boolean)this.ignoreTeam.get() || !fr.allan.zenclient.module.CombatUtil.teammate(e)) && !fr.allan.zenclient.util.Friends.is(e)) {
                double d = Math.sqrt(me.distanceToSqr(e));
                if (d <= range && d < bestDistance) {
                    bestDistance = d;
                    best = (LivingEntity)e;
                }
            }
        }

        return best;
    }

    private boolean safe(LocalPlayer me, float toSelf) {
        if (!Safety.isOn()) {
            return true;
        } else {
            return toSelf > ((Double)this.maxSelfDamage.get()).floatValue()
                ? false
                : !(Boolean)this.suicideGuard.get() || toSelf < me.getHealth() + me.getAbsorptionAmount() - 1.0F;
        }
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me != null && MC.level != null && MC.gameMode != null) {
            this.sincePlace++;
            this.sinceBreak++;
            long now = MC.level.getGameTime();
            this.placedAt.values().removeIf(t -> now - t > 60L);
            boolean busy = MC.screen != null
                || me.isSpectator()
                || me.isDeadOrDying()
                || me.isUsingItem()
                || Modules.autoEat != null && Modules.autoEat.isEating()
                || Modules.freecam != null && Modules.freecam.isActive();
            boolean low = Safety.isOn() && me.getHealth() + me.getAbsorptionAmount() <= ((Double)this.minHealth.get()).floatValue();
            this.target = !busy && !low ? this.nearestTarget(me) : null;
            if (this.target == null) {
                if (++this.idleTicks > 20) {
                    this.restoreSlot();
                }
            } else {
                this.idleTicks = 0;
                LivingEntity victim = this.target;
                Fighter foe = fighter(victim);
                Fighter self = fighter(me);
                float foeHp = victim.getHealth() + victim.getAbsorptionAmount();
                boolean canKill = !holdsTotem(victim);
                if (this.sinceBreak >= ((Double)this.breakDelay.get()).intValue() && this.tryBreak(me, victim, foe, self, foeHp, canKill)) {
                    this.sinceBreak = 0;
                } else if (this.sincePlace >= ((Double)this.placeDelay.get()).intValue()
                    && (!(Boolean)this.timing.get() || victim.invulnerableTime <= 12)
                    && this.tryPlace(me, victim, foe, self, foeHp, canKill)) {
                    this.sincePlace = 0;
                }
            }
        } else {
            this.target = null;
        }
    }

    private boolean tryBreak(LocalPlayer me, LivingEntity victim, Fighter foe, Fighter self, float foeHp, boolean canKill) {
        if ((Boolean)this.timing.get() && victim.invulnerableTime > 10) {
            return false;
        }

        double reach = Math.min((Double)this.breakRange.get(), me.entityInteractionRange());
        Vec3 eye = me.getEyePosition();
        EndCrystal best = null;
        float bestScore = -1.0F;

        for (EndCrystal c : MC.level.getEntitiesOfClass(EndCrystal.class, me.getBoundingBox().inflate(reach + 2.0))) {
            if (c.isAlive()) {
                AABB box = c.getBoundingBox();
                if (!(CrystalMath.distToBox(eye.x, eye.y, eye.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ) > reach)) {
                    boolean mine = this.placedAt.containsKey(c.blockPosition());
                    if (mine || (Boolean)this.breakAny.get()) {
                        Vec3 centre = c.position();
                        float toTarget = damage(victim, foe, centre, true);
                        boolean kills = canKill && toTarget >= foeHp;
                        if (!(toTarget < ((Double)this.minDamage.get()).floatValue()) || kills) {
                            float toSelf = damage(me, self, centre, true);
                            if (this.safe(me, toSelf)) {
                                float score = toTarget - toSelf + (kills ? 100.0F : 0.0F);
                                if (score > bestScore) {
                                    bestScore = score;
                                    best = c;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (best == null) {
            return false;
        }

        MC.gameMode.attack(me, best);
        me.swing(InteractionHand.MAIN_HAND);
        this.placedAt.remove(best.blockPosition());
        return true;
    }

    private InteractionHand crystalHand(LocalPlayer me) {
        if (me.getOffhandItem().is(Items.END_CRYSTAL)) {
            return InteractionHand.OFF_HAND;
        }

        if (me.getMainHandItem().is(Items.END_CRYSTAL)) {
            return InteractionHand.MAIN_HAND;
        }

        if ((Boolean)this.autoSwitch.get()) {
            for (int i = 0; i < 9; i++) {
                if (me.getInventory().getItem(i).is(Items.END_CRYSTAL)) {
                    if (this.returnSlot < 0) {
                        this.returnSlot = me.getInventory().getSelectedSlot();
                    }

                    me.getInventory().setSelectedSlot(i);
                    return InteractionHand.MAIN_HAND;
                }
            }
        }

        if (!this.warnedItems) {
            this.warnedItems = true;
            me.displayClientMessage(Component.literal("[Crystal Aura] " + Lang.t("You need end crystals in your hotbar or offhand")), false);
        }

        return null;
    }

    private boolean tryPlace(LocalPlayer me, LivingEntity victim, Fighter foe, Fighter self, float foeHp, boolean canKill) {
        double reach = Math.min((Double)this.placeRange.get(), me.blockInteractionRange());
        Vec3 eye = me.getEyePosition();
        BlockPos base = victim.blockPosition();
        MutableBlockPos p = new MutableBlockPos();
        int k = 6;
        BlockPos[] top = new BlockPos[k];
        float[] topScore = new float[k];
        int n = 0;

        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    p.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                    BlockState s = MC.level.getBlockState(p);
                    if (s.is(Blocks.OBSIDIAN) || s.is(Blocks.BEDROCK)) {
                        BlockPos above = p.above();
                        if (MC.level.isEmptyBlock(above)) {
                            Vec3 hit = new Vec3(p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5);
                            if (!(eye.distanceTo(hit) > reach)) {
                                AABB room = new AABB(above.getX(), above.getY(), above.getZ(), above.getX() + 1.0, above.getY() + 2.0, above.getZ() + 1.0);
                                if (MC.level.getEntities((Entity)null, room).isEmpty()) {
                                    float score = damage(victim, foe, hit, false) - damage(me, self, hit, false);
                                    int at = n;
                                    if (n != k || !(score <= topScore[k - 1])) {
                                        if (n < k) {
                                            n++;
                                        } else {
                                            at = k - 1;
                                        }

                                        while (at > 0 && topScore[at - 1] < score) {
                                            top[at] = top[at - 1];
                                            topScore[at] = topScore[at - 1];
                                            at--;
                                        }

                                        top[at] = p.immutable();
                                        topScore[at] = score;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        BlockPos best = null;
        float bestScore = -1.0E9F;

        for (int i = 0; i < n; i++) {
            Vec3 centre = new Vec3(top[i].getX() + 0.5, top[i].getY() + 1.0, top[i].getZ() + 0.5);
            float toTarget = damage(victim, foe, centre, true);
            boolean kills = canKill && toTarget >= foeHp;
            if (!(toTarget < ((Double)this.minDamage.get()).floatValue()) || kills) {
                float toSelf = damage(me, self, centre, true);
                if (this.safe(me, toSelf)) {
                    float score = toTarget - 1.2F * toSelf + (kills ? 100.0F : 0.0F);
                    if (score > bestScore) {
                        bestScore = score;
                        best = top[i];
                    }
                }
            }
        }

        if (best == null) {
            return false;
        }

        InteractionHand hand = this.crystalHand(me);
        if (hand == null) {
            return false;
        }

        BlockHitResult hit = new BlockHitResult(new Vec3(best.getX() + 0.5, best.getY() + 1.0, best.getZ() + 0.5), Direction.UP, best, false);
        InteractionResult result = MC.gameMode.useItemOn(me, hand, hit);
        if (result.consumesAction()) {
            me.swing(hand);
            this.placedAt.put(best.above(), MC.level.getGameTime());
        }

        return true;
    }
}
