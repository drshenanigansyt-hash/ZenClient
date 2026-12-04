package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class AnchorAura extends Module {
    private static final double EXPLOSION_RADIUS = 10.0;
    private final Setting.Number targetRange = this.add(new Setting.Number("Target range", "Only go for targets closer than this (blocks)", 7.0, 3.0, 12.0));
    private final Setting.Number placeRange = this.add(new Setting.Number("Place range", "Furthest block you will place on or click (blocks)", 4.5, 1.0, 6.0));
    private final Setting.Number minDamage = this.add(
        new Setting.Number("Min damage", "Only act if the explosion would deal at least this to the target (2 = one heart)", 8.0, 1.0, 40.0)
    );
    private final Setting.Number maxSelfDamage = this.add(
        new Setting.Number("Max self damage", "Never use a spot that would hurt you more than this (2 = one heart; 100 = no limit)", 4.0, 0.0, 100.0)
    );
    private final Setting.Bool suicideGuard = this.add(
        new Setting.Bool("Suicide guard", "Never use a spot that would kill you. Turn off only for testing", true)
    );
    private final Setting.Number minHealth = this.add(
        new Setting.Number("Min health", "Stop while your health (with absorption) is at or below this", 10.0, 1.0, 20.0)
    );
    private final Setting.Number delay = this.add(new Setting.Number("Action delay", "Ticks between placing, charging and detonating", 1.0, 1.0, 10.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also target hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool ignoreTeam = this.add(new Setting.Bool("Ignore team", "Never target players on your scoreboard team", true));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Return to the hotbar slot you had selected when done", true));
    private LivingEntity target;
    private BlockPos anchor;
    private int sinceAction;
    private int pickCooldown;
    private int attempts;
    private int lastProgress = -1;
    private int returnSlot = -1;
    private boolean warnedItems;
    private boolean popped;
    private String reason = "";
    private long lastHintTick = -1000L;
    private final Map<BlockPos, Long> blocked = new HashMap<>();

    public AnchorAura() {
        super("Anchor Aura", "Places, charges and detonates respawn anchors next to a nearby target.", Category.COMBAT);
        this.restoreOnLoad = false;
        this.defaultKey(-1);
    }

    @Override
    public void onEnable() {
        this.reset();
        this.warnedItems = false;
        if (MC.level != null && MC.level.dimension() == Level.NETHER) {
            this.say(Lang.t("Respawn anchors do not explode in the Nether"));
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        this.idle();
        this.reset();
    }

    @Override
    public void onReload() {
        this.reset();
    }

    private void reset() {
        this.target = null;
        this.anchor = null;
        this.sinceAction = 0;
        this.pickCooldown = 0;
        this.attempts = 0;
        this.lastProgress = -1;
        this.popped = false;
        this.blocked.clear();
    }

    @Override
    public String info() {
        if (this.target == null) {
            return "";
        }

        String name = this.target.getName().getString();
        return this.anchor == null && !this.reason.isEmpty() ? Lang.f("%s: no spot", name) : name;
    }

    private void idle() {
        if (this.returnSlot >= 0 && (Boolean)this.switchBack.get() && MC.player != null) {
            MC.player.getInventory().setSelectedSlot(this.returnSlot);
        }

        this.returnSlot = -1;
        this.target = null;
        this.anchor = null;
        this.attempts = 0;
        this.lastProgress = -1;
        this.popped = false;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Anchor Aura] " + text), false);
        }
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me != null && MC.level != null && MC.gameMode != null) {
            if (MC.level.dimension() == Level.NETHER) {
                this.say(Lang.t("Respawn anchors do not explode in the Nether, so Anchor Aura switched off"));
                this.setActive(false);
            } else if (MC.screen == null
                && !me.isSpectator()
                && !me.isDeadOrDying()
                && !me.isUsingItem()
                && !me.isShiftKeyDown()
                && (!Safety.isOn() || !(me.getHealth() + me.getAbsorptionAmount() <= ((Double)this.minHealth.get()).floatValue()))) {
                this.sinceAction++;
                if (this.pickCooldown > 0) {
                    this.pickCooldown--;
                }

                long now = MC.level.getGameTime();
                this.blocked.values().removeIf(until -> until < now);
                this.target = this.nearestTarget(me);
                if (this.target == null) {
                    this.idle();
                } else {
                    BlockState state = this.anchor == null ? null : MC.level.getBlockState(this.anchor);
                    if (this.popped && state != null && !state.is(Blocks.RESPAWN_ANCHOR)) {
                        this.popped = false;
                        this.anchor = null;
                        this.attempts = 0;
                        this.lastProgress = -1;
                    }

                    if (this.anchor == null || !state.is(Blocks.RESPAWN_ANCHOR) && !state.canBeReplaced()) {
                        this.anchor = null;
                        if (this.pickCooldown > 0) {
                            return;
                        }

                        this.pickCooldown = 2;
                        this.anchor = this.pickPosition(me, this.target);
                        if (this.anchor == null) {
                            if (now - this.lastHintTick >= 100L) {
                                this.lastHintTick = now;
                                this.say(Lang.f("No usable spot near %s: %s", this.target.getName().getString(), this.reason));
                            }

                            return;
                        }

                        this.reason = "";
                        state = MC.level.getBlockState(this.anchor);
                    }

                    int progress = state.is(Blocks.RESPAWN_ANCHOR) ? 1 + state.getValue(RespawnAnchorBlock.CHARGE) : 0;
                    if (progress != this.lastProgress) {
                        this.lastProgress = progress;
                        this.attempts = 0;
                    }

                    if (this.attempts > 5) {
                        this.blocked.put(this.anchor, now + 60L);
                        this.anchor = null;
                    } else if (this.sinceAction >= ((Double)this.delay.get()).intValue()) {
                        if (!state.is(Blocks.RESPAWN_ANCHOR)) {
                            int slot = this.hotbarSlot(me, Items.RESPAWN_ANCHOR);
                            BlockHitResult support = this.support(me, this.anchor, this.reach(me));
                            if (slot < 0) {
                                this.missingItems();
                            } else if (support == null) {
                                this.blocked.put(this.anchor, now + 60L);
                                this.anchor = null;
                            } else {
                                this.select(me, slot);
                                this.use(me, support);
                            }
                        } else if (state.getValue(RespawnAnchorBlock.CHARGE) == 0) {
                            int slot = this.hotbarSlot(me, Items.GLOWSTONE);
                            if (slot < 0) {
                                this.missingItems();
                            } else {
                                this.select(me, slot);
                                this.useAnchor(me);
                            }
                        } else if (fr.allan.zenclient.module.Modules.safeAnchor != null && fr.allan.zenclient.module.Modules.safeAnchor.shieldFirst(me, this.anchor)) {
                            // Safe Anchor put a glowstone block between us and the anchor: detonate next tick
                        } else {
                            this.select(me, this.popSlot(me));
                            this.useAnchor(me);
                            this.popped = this.anchor != null;
                        }
                    }
                }
            } else {
                this.idle();
            }
        } else {
            this.reset();
        }
    }

    private void missingItems() {
        if (!this.warnedItems) {
            this.warnedItems = true;
            this.say(Lang.t("You need respawn anchors and glowstone in your hotbar"));
        }

        this.idle();
    }

    private double reach(LocalPlayer me) {
        return Math.min((Double)this.placeRange.get(), me.blockInteractionRange());
    }

    private void useAnchor(LocalPlayer me) {
        Vec3 centre = Vec3.atCenterOf(this.anchor);
        Direction face = Direction.getApproximateNearest(me.getEyePosition().subtract(centre));
        Vec3 hitPoint = centre.add(face.getUnitVec3().scale(0.5));
        if (me.getEyePosition().distanceTo(hitPoint) > this.reach(me) + 0.5) {
            this.blocked.put(this.anchor, MC.level.getGameTime() + 60L);
            this.anchor = null;
        } else {
            this.use(me, new BlockHitResult(hitPoint, face, this.anchor, false));
        }
    }

    private void use(LocalPlayer me, BlockHitResult hit) {
        InteractionResult result = MC.gameMode.useItemOn(me, InteractionHand.MAIN_HAND, hit);
        if (result.consumesAction()) {
            me.swing(InteractionHand.MAIN_HAND);
        }

        this.sinceAction = 0;
        this.attempts++;
    }

    private void select(LocalPlayer me, int slot) {
        if (me.getInventory().getSelectedSlot() != slot) {
            if (this.returnSlot < 0) {
                this.returnSlot = me.getInventory().getSelectedSlot();
            }

            me.getInventory().setSelectedSlot(slot);
        }
    }

    private int hotbarSlot(LocalPlayer me, Item item) {
        for (int i = 0; i < 9; i++) {
            if (me.getInventory().getItem(i).is(item)) {
                return i;
            }
        }

        return -1;
    }

    private static boolean popItem(ItemStack stack) {
        return !stack.is(Items.GLOWSTONE) && !stack.is(Items.RESPAWN_ANCHOR);
    }

    private int popSlot(LocalPlayer me) {
        int selected = me.getInventory().getSelectedSlot();
        if (popItem(me.getInventory().getItem(selected))) {
            return selected;
        }

        for (int i = 0; i < 9; i++) {
            if (popItem(me.getInventory().getItem(i))) {
                return i;
            }
        }

        return selected;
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

    private BlockPos pickPosition(LocalPlayer me, LivingEntity victim) {
        if (victim instanceof Player && MC.level.getDifficulty() == Difficulty.PEACEFUL) {
            this.reason = Lang.t("this world is on Peaceful, where respawn anchors do no damage to players (use /difficulty normal)");
            return null;
        }

        Vec3 eye = me.getEyePosition();
        double reach = this.reach(me);
        float minTarget = ((Double)this.minDamage.get()).floatValue();
        float maxSelf = Safety.isOn() ? ((Double)this.maxSelfDamage.get()).floatValue() : Float.MAX_VALUE;
        float myHealth = me.getHealth() + me.getAbsorptionAmount();
        BlockPos base = victim.blockPosition();
        BlockPos best = null;
        double bestScore = -1.0E9;
        MutableBlockPos p = new MutableBlockPos();
        int placeable = 0;
        float mostToTarget = 0.0F;
        float leastToSelf = Float.MAX_VALUE;

        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    p.set(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
                    Vec3 centre = Vec3.atCenterOf(p);
                    if (!(centre.distanceTo(eye) > reach + 1.0)) {
                        BlockState s = MC.level.getBlockState(p);
                        if (s.canBeReplaced() && s.getFluidState().isEmpty() && !this.blocked.containsKey(p) && !this.occupied(p)) {
                            BlockPos spot = p.immutable();
                            if (this.support(me, spot, reach) != null) {
                                placeable++;
                                float toTarget = this.damage(victim, centre);
                                mostToTarget = Math.max(mostToTarget, toTarget);
                                if (!(toTarget < minTarget)) {
                                    float toSelf = this.damage(me, centre);
                                    leastToSelf = Math.min(leastToSelf, toSelf);
                                    if (!(toSelf > maxSelf) && (!Safety.isOn() || !(Boolean)this.suicideGuard.get() || !(toSelf >= myHealth - 1.0F))) {
                                        double score = toTarget - 1.5 * toSelf;
                                        if (score > bestScore) {
                                            bestScore = score;
                                            best = spot;
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (best == null) {
            if (placeable == 0) {
                this.reason = Lang.t("no block within reach to place an anchor on next to it (get closer, or raise Place range up to your reach)");
            } else if (mostToTarget < minTarget) {
                this.reason = Lang.f("the explosion would only deal %d to it (Min damage is %d)", Math.round(mostToTarget), Math.round(minTarget));
            } else {
                this.reason = Lang.f(
                    "the safest spot would still deal %d damage to you (Max self damage %d%s); stand behind a wall, wear armour, or raise the limit",
                    Math.round(leastToSelf),
                    Math.round(maxSelf),
                    this.suicideGuard.get() ? Lang.t(", Suicide guard on") : ""
                );
            }
        }

        return best;
    }

    private boolean occupied(BlockPos pos) {
        return !MC.level.getEntities((Entity)null, new AABB(pos), e -> e.blocksBuilding && !e.isSpectator()).isEmpty();
    }

    private BlockHitResult support(LocalPlayer me, BlockPos pos, double reach) {
        Vec3 eye = me.getEyePosition();
        BlockHitResult best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Direction d : Direction.values()) {
            BlockPos neighbour = pos.relative(d);
            if (MC.level.getBlockState(neighbour).blocksMotion()) {
                Direction face = d.getOpposite();
                Vec3 hitPoint = Vec3.atCenterOf(neighbour).add(face.getUnitVec3().scale(0.5));
                double distance = eye.distanceTo(hitPoint);
                if (distance <= reach && distance < bestDistance) {
                    bestDistance = distance;
                    best = new BlockHitResult(hitPoint, face, neighbour, false);
                }
            }
        }

        return best;
    }

    private float damage(LivingEntity entity, Vec3 centre) {
        double distance = Math.sqrt(entity.distanceToSqr(centre)) / 10.0;
        if (distance > 1.0) {
            return 0.0F;
        }

        double impact = (1.0 - distance) * ServerExplosion.getSeenPercent(centre, entity);
        float raw = (int)((impact * impact + impact) / 2.0 * 7.0 * 10.0 + 1.0);
        if (entity instanceof Player) {
            raw = switch (MC.level.getDifficulty()) {
                case PEACEFUL -> 0.0F;
                case EASY -> Math.min(raw / 2.0F + 1.0F, raw);
                case NORMAL -> raw;
                case HARD -> raw * 1.5F;
            };
        }

        float armor = entity.getArmorValue();
        float toughness = (float)entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        float absorbed = Mth.clamp(armor - raw / (2.0F + toughness / 4.0F), armor * 0.2F, 20.0F);
        return Math.max(0.0F, raw * (1.0F - absorbed / 25.0F));
    }
}
