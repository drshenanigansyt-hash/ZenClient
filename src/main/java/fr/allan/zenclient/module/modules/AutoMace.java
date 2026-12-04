package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.duel.CrystalMath;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Gear;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class AutoMace extends Module {
    private final Setting.Number minFall = this.add(
        new Setting.Number(
            "Min fall", "Smash once you have fallen at least this far (blocks; vanilla needs more than 1.5, more fall = more damage)", 2.0, 1.6, 30.0
        )
    );
    private final Setting.Bool windCharge = this.add(
        new Setting.Bool("Auto wind charge", "Near a target and on the ground, throw a wind charge at your feet to launch yourself for the next smash", true)
    );
    private final Setting.Number launchRange = this.add(new Setting.Number("Launch range", "Only launch when a target is this close (blocks)", 4.0, 1.0, 8.0));
    private final Setting.Bool spearMace = this.add(
        new Setting.Bool(
            "Spear mace",
            "Hold your spear between hits and swap to the mace on the hit (attribute swapping): the smash reaches as far as the spear (4.5 blocks)",
            true
        )
    );
    private final Setting.Bool lungeDash = this.add(
        new Setting.Bool("Lunge dash", "In the air but out of reach, jab with a Lunge spear to dash at the target before the smash", true)
    );
    private final Setting.Number lungeRange = this.add(
        new Setting.Number("Lunge range", "Dash at targets up to this far away (blocks; Lunge III carries far)", 8.0, 3.0, 16.0)
    );
    private final Setting.Choice<AutoMace.StunSlam> stunSlam = this.add(
        new Setting.Choice<>(
            "Stun slam",
            "Hit with an axe first (it disables their shield) and smash with the mace in the same tick. Shield: only when they block. Always: every smash. Needs an axe in your inventory",
            AutoMace.StunSlam.SHIELD
        )
    );
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Return to the slot you had once there is no target", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also target hostile mobs (monsters, the Practice duel bot); never animals, villagers or pets", false));
    private final Setting.Bool ignoreTeam = this.add(new Setting.Bool("Ignore team", "Never target players on your scoreboard team", true));
    private LivingEntity target;
    private int returnSlot = -1;
    private int idleTicks;
    private int cooldown;
    private boolean lunged;

    public AutoMace() {
        super(
            "Auto Mace", "Mace smashes the nearest target every time you fall onto it, with spear reach, stun slams and wind charge launches.", Category.COMBAT
        );
        this.restoreOnLoad = false;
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

    private void select(LocalPlayer me, int slot) {
        if (me.getInventory().getSelectedSlot() != slot) {
            if (this.returnSlot < 0) {
                this.returnSlot = me.getInventory().getSelectedSlot();
            }

            me.getInventory().setSelectedSlot(slot);
        }
    }

    private static int tier(ItemStack s) {
        if (s.is(Items.NETHERITE_SPEAR) || s.is(Items.NETHERITE_AXE)) {
            return 6;
        } else if (s.is(Items.DIAMOND_SPEAR) || s.is(Items.DIAMOND_AXE)) {
            return 5;
        } else {
            return !s.is(Items.IRON_SPEAR) && !s.is(Items.IRON_AXE) ? 1 : 4;
        }
    }

    private static int maceSlot(LocalPlayer me) {
        int best = -1;
        int bestScore = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack s = me.getInventory().getItem(i);
            if (s.is(Items.MACE)) {
                int score = Gear.level(s, Enchantments.DENSITY) * 10 + Gear.level(s, Enchantments.BREACH);
                if (score > bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
        }

        return best;
    }

    private static int spearSlot(LocalPlayer me) {
        int best = -1;
        int bestScore = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack s = me.getInventory().getItem(i);
            if (s.has(DataComponents.ATTACK_RANGE) && s.has(DataComponents.PIERCING_WEAPON)) {
                int score = tier(s) * 10 + Gear.level(s, Enchantments.LUNGE);
                if (score > bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
        }

        return best;
    }

    private static int axeSlot(LocalPlayer me) {
        int best = -1;
        int bestTier = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack s = me.getInventory().getItem(i);
            if (s.is(ItemTags.AXES) && tier(s) > bestTier) {
                bestTier = tier(s);
                best = i;
            }
        }

        return best;
    }

    private static boolean bringAxe(LocalPlayer me) {
        if (me.containerMenu == me.inventoryMenu && me.containerMenu.getCarried().isEmpty()) {
            int from = -1;

            for (int i = 9; i < 36; i++) {
                if (me.getInventory().getItem(i).is(ItemTags.AXES)) {
                    from = i;
                    break;
                }
            }

            if (from < 0) {
                return false;
            }

            int to = -1;

            for (int i = 0; i < 9 && to < 0; i++) {
                if (me.getInventory().getItem(i).isEmpty()) {
                    to = i;
                }
            }

            for (int i = 8; i >= 0 && to < 0; i--) {
                ItemStack s = me.getInventory().getItem(i);
                if (!s.is(Items.MACE) && !s.is(Items.WIND_CHARGE) && !s.is(Items.TOTEM_OF_UNDYING) && !s.has(DataComponents.PIERCING_WEAPON)) {
                    to = i;
                }
            }

            if (to < 0) {
                return false;
            }

            MC.gameMode.handleInventoryMouseClick(me.inventoryMenu.containerId, AutoArmor.menuSlot(from), to, ClickType.SWAP, me);
            return true;
        } else {
            return false;
        }
    }

    private static int windSlot(LocalPlayer me) {
        for (int i = 0; i < 9; i++) {
            if (me.getInventory().getItem(i).is(Items.WIND_CHARGE)) {
                return i;
            }
        }

        return -1;
    }

    private LivingEntity nearestTarget(LocalPlayer me, double range) {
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

    private static void look(LocalPlayer me, Vec3 at) {
        Vec3 eye = me.getEyePosition();
        double dx = at.x - eye.x;
        double dy = at.y - eye.y;
        double dz = at.z - eye.z;
        float yaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float pitch = (float)(-(Mth.atan2(dy, Math.hypot(dx, dz)) * (180.0 / Math.PI)));
        me.setYRot(yaw);
        me.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
        me.setYHeadRot(yaw);
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me != null && MC.level != null && MC.gameMode != null) {
            if (this.cooldown > 0) {
                this.cooldown--;
            }

            if (me.onGround()) {
                this.lunged = false;
            }

            boolean busy = MC.screen != null
                || me.isSpectator()
                || me.isDeadOrDying()
                || me.isUsingItem()
                || Modules.freecam != null && Modules.freecam.isActive()
                || Modules.autoEat != null && Modules.autoEat.isEating();
            double search = Math.max(Math.max((Double)this.launchRange.get(), (Double)this.lungeRange.get()), 4.5) + 2.0;
            this.target = busy ? null : this.nearestTarget(me, search);
            if (this.target == null) {
                if (++this.idleTicks > 20) {
                    this.restoreSlot();
                }
            } else {
                this.idleTicks = 0;
                LivingEntity victim = this.target;
                int mace = maceSlot(me);
                if (mace >= 0) {
                    int spear = !this.spearMace.get() && !this.lungeDash.get() ? -1 : spearSlot(me);
                    int hold = this.spearMace.get() && spear >= 0 ? spear : mace;
                    AutoMace.StunSlam mode = this.stunSlam.get();
                    if (mode != AutoMace.StunSlam.OFF && axeSlot(me) < 0 && this.cooldown == 0 && bringAxe(me)) {
                        this.cooldown = 2;
                    } else {
                        AABB box = victim.getBoundingBox();
                        Vec3 eye = me.getEyePosition();
                        double toBox = CrystalMath.distToBox(eye.x, eye.y, eye.z, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
                        boolean holdingSpear = spear >= 0 && me.getInventory().getSelectedSlot() == spear;
                        boolean inReach = toBox <= me.entityInteractionRange();
                        if (!inReach && holdingSpear && (Boolean)this.spearMace.get()) {
                            AttackRange range = me.getInventory().getItem(spear).get(DataComponents.ATTACK_RANGE);
                            inReach = range != null && range.isInRange(me, box, 0.0);
                        }

                        if (MaceItem.canSmashAttack(me) && me.fallDistance >= (Double)this.minFall.get() && inReach && me.hasLineOfSight(victim)) {
                            look(me, box.getCenter());
                            int axe = axeSlot(me);
                            if (axe >= 0 && (mode == AutoMace.StunSlam.ALWAYS || mode == AutoMace.StunSlam.SHIELD && victim.isBlocking())) {
                                this.select(me, axe);
                                MC.gameMode.attack(me, victim);
                                me.swing(InteractionHand.MAIN_HAND);
                            }

                            this.select(me, mace);
                            MC.gameMode.attack(me, victim);
                            me.swing(InteractionHand.MAIN_HAND);
                            this.select(me, hold);
                            this.cooldown = 2;
                        } else {
                            if ((Boolean)this.lungeDash.get()
                                && spear >= 0
                                && !this.lunged
                                && this.cooldown == 0
                                && !me.onGround()
                                && !me.isFallFlying()
                                && !me.isInWater()
                                && !me.isPassenger()) {
                                ItemStack stack = me.getInventory().getItem(spear);
                                double horizontal = Math.hypot(victim.getX() - me.getX(), victim.getZ() - me.getZ());
                                PiercingWeapon jab = stack.get(DataComponents.PIERCING_WEAPON);
                                if (Gear.level(stack, Enchantments.LUNGE) > 0 && jab != null && !inReach && horizontal <= (Double)this.lungeRange.get()) {
                                    if (!holdingSpear) {
                                        this.select(me, spear);
                                        return;
                                    }

                                    if (!me.cannotAttackWithItem(stack, 0)) {
                                        look(me, box.getCenter());
                                        me.connection.send(new Rot(me.getYRot(), me.getXRot(), me.onGround(), me.horizontalCollision));
                                        MC.gameMode.piercingAttack(jab);
                                        me.swing(InteractionHand.MAIN_HAND);
                                        this.lunged = true;
                                        this.cooldown = 3;
                                        return;
                                    }
                                }
                            }

                            if ((Boolean)this.windCharge.get()
                                && this.cooldown == 0
                                && me.onGround()
                                && Math.sqrt(me.distanceToSqr(victim)) <= (Double)this.launchRange.get()) {
                                int wind = windSlot(me);
                                if (wind >= 0 && !me.getCooldowns().isOnCooldown(me.getInventory().getItem(wind))) {
                                    this.select(me, wind);
                                    me.setXRot(90.0F);
                                    MC.gameMode.useItem(me, InteractionHand.MAIN_HAND);
                                    me.swing(InteractionHand.MAIN_HAND);
                                    this.select(me, hold);
                                    this.cooldown = 10;
                                    return;
                                }
                            }

                            if (this.cooldown == 0) {
                                this.select(me, hold);
                            }
                        }
                    }
                }
            }
        } else {
            this.target = null;
        }
    }

    public enum StunSlam {
        OFF("Off"),
        SHIELD("Shield"),
        ALWAYS("Always");

        private final String label;

        StunSlam(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
