package fr.allan.zenclient.module;

import fr.allan.zenclient.util.Friends;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shared bits of the kit modules (Auto Pot, Shield Breaker, Auto XP, MLG Water, Auto Web): hotbar search and refill,
 * enemy checks, "throw / use straight down", and one "busy" check so two modules never act in the same tick or cut a
 * gapple short. Looking down is a real head turn (kept for a tick, then put back), like Auto Mace's wind charges.
 */
public final class CombatUtil {
    private static final Minecraft MC = Minecraft.getInstance();
    private static float restorePitch = Float.NaN;
    private static long actedTick = -1;
    private static long tick;
    private static long refillTick = -100;

    private CombatUtil() {
    }

    public static int hotbar(Predicate<ItemStack> wanted) {
        LocalPlayer p = MC.player;
        if (p == null) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            if (wanted.test(p.getInventory().getItem(i))) {
                return i;
            }
        }
        return -1;
    }

    /** How many hotbar slots hold a matching item. */
    public static int hotbarCount(Predicate<ItemStack> wanted) {
        LocalPlayer p = MC.player;
        int n = 0;
        for (int i = 0; p != null && i < 9; i++) {
            if (wanted.test(p.getInventory().getItem(i))) {
                n++;
            }
        }
        return n;
    }

    /**
     * The hotbar slot of a matching item; when there is none, swaps one in from the inventory (into an empty hotbar slot,
     * else the last one) and returns -1 this tick: the server has it in hand from the next tick on.
     */
    public static int hotbarOrRefill(Predicate<ItemStack> wanted) {
        int slot = hotbar(wanted);
        LocalPlayer p = MC.player;
        if (slot >= 0 || p == null || MC.gameMode == null || MC.screen != null || tick - refillTick < 4) {
            return slot;
        }
        var inv = p.getInventory();
        for (int i = 9; i < 36; i++) {
            if (wanted.test(inv.getItem(i))) {
                int target = 8;
                for (int h = 0; h < 9; h++) {
                    if (inv.getItem(h).isEmpty()) {
                        target = h;
                        break;
                    }
                }
                if (target == inv.getSelectedSlot()) {
                    target = target == 8 ? 7 : 8; // never swap out what you are holding
                }
                MC.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, target, ClickType.SWAP, p);
                refillTick = tick;
                return -1;
            }
        }
        return -1;
    }

    public static boolean enemy(Player p) {
        LocalPlayer me = MC.player;
        return me != null && p != me && p.isAlive() && !p.isSpectator() && !p.isCreative() && !teammate(p) && !Friends.is(p)
            && !fr.allan.zenclient.module.modules.AntiBot.filtered(p);
    }

    /**
     * A real teammate: allied the vanilla way, except a shared scoreboard team that allows friendly fire. Practice / bot
     * servers put everyone (bots included) in one team just to colour names or turn collisions off; members of that team
     * can still hit each other, so they are not teammates.
     */
    public static boolean teammate(net.minecraft.world.entity.Entity e) {
        LocalPlayer me = MC.player;
        if (me == null || e == null || !me.isAlliedTo(e)) {
            return false;
        }
        var team = me.getTeam();
        return !(team != null && team == e.getTeam() && team.isAllowFriendlyFire());
    }

    /** Why {@link #enemy} rejects this player, or null when it is a valid target (for /zen why). */
    public static String whyNot(Player p) {
        LocalPlayer me = MC.player;
        if (me == null || p == me) {
            return "it is you";
        }
        if (!p.isAlive()) {
            return "dead (health " + p.getHealth() + ")";
        }
        if (p.isSpectator()) {
            return "the server lists it in spectator mode";
        }
        if (p.isCreative()) {
            return "the server lists it in creative mode";
        }
        if (teammate(p)) {
            return "same team as you (" + me.getTeam().getName() + ", friendly fire off)";
        }
        if (Friends.is(p)) {
            return "it is on your friends list";
        }
        String bot = fr.allan.zenclient.module.modules.AntiBot.why(p);
        if (bot != null) {
            return "Anti Bot: " + bot;
        }
        return null;
    }

    /**
     * A mob worth fighting: hostile ones only (monsters, slimes, ghasts, phantoms, hoglins, shulkers... vanilla's Enemy).
     * Never animals, villagers, iron golems or tamed pets, whatever the "Mobs" setting.
     */
    public static boolean hostile(net.minecraft.world.entity.Entity e) {
        return e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof net.minecraft.world.entity.LivingEntity l && l.isAlive()
            && !Friends.is(e);
    }

    /** The closest enemy player, or (with {@code mobs}) hostile mob, within range. */
    public static net.minecraft.world.entity.LivingEntity nearestTarget(double range, boolean mobs) {
        LocalPlayer me = MC.player;
        if (me == null || MC.level == null) {
            return null;
        }
        net.minecraft.world.entity.LivingEntity best = nearestEnemy(range);
        if (mobs) {
            for (net.minecraft.world.entity.Mob m : MC.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, me.getBoundingBox().inflate(range), CombatUtil::hostile)) {
                if (m.distanceTo(me) <= range && (best == null || m.distanceTo(me) < best.distanceTo(me))) {
                    best = m;
                }
            }
        }
        return best;
    }

    /** An enemy player or hostile mob within range (for "wait until it is calm" checks). */
    public static boolean threatNear(double range) {
        return nearestTarget(range, true) != null;
    }

    /** The enemy player under the crosshair, if any. */
    public static Player aimed() {
        if (MC.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Player p && enemy(p)) {
            return p;
        }
        return null;
    }

    public static Player nearestEnemy(double range) {
        LocalPlayer me = MC.player;
        Player best = null;
        if (me == null || MC.level == null) {
            return null;
        }
        for (Player p : MC.level.players()) {
            if (enemy(p) && p.distanceTo(me) <= range && (best == null || p.distanceTo(me) < best.distanceTo(me))) {
                best = p;
            }
        }
        return best;
    }

    /**
     * Something else has the hands this tick: you are eating or drinking (a gapple must not be cut short), a kit module
     * already acted, or the head is still turned from a throw.
     */
    public static boolean busy() {
        LocalPlayer p = MC.player;
        return p == null || p.isUsingItem() || actedTick == tick || !Float.isNaN(restorePitch)
            || Modules.autoEat != null && Modules.autoEat.isEating();
    }

    /** Marks this tick as used, for {@link #busy()}. */
    public static void acted() {
        actedTick = tick;
    }

    /** Uses the item in hotbar slot {@code slot} while looking straight down (splash potions, XP bottles, buckets). */
    public static void useDown(int slot, boolean switchBack) {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || slot < 0) {
            return;
        }
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(slot);
        if (Float.isNaN(restorePitch)) {
            restorePitch = p.getXRot();
        }
        p.setXRot(90.0F);
        MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        if (switchBack) {
            inv.setSelectedSlot(prev);
        }
        acted();
    }

    /** Called every tick before the modules: puts the head back one tick after a useDown. */
    public static void tick() {
        tick++;
        LocalPlayer p = MC.player;
        if (!Float.isNaN(restorePitch) && p != null) {
            p.setXRot(restorePitch);
        }
        restorePitch = Float.NaN;
    }

    /** Whether the key bound to {@code mapping} is really held on the keyboard / mouse right now. */
    public static boolean physicallyDown(net.minecraft.client.KeyMapping mapping) {
        var key = net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.getBoundKeyOf(mapping);
        long window = MC.getWindow().handle();
        return switch (key.getType()) {
            case MOUSE -> org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            case KEYSYM -> key.getValue() > 0 && org.lwjgl.glfw.GLFW.glfwGetKey(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
            default -> false;
        };
    }

    /** Lets go of a movement key a module was holding: back to whatever your finger is doing. */
    public static void release(net.minecraft.client.KeyMapping mapping) {
        mapping.setDown(physicallyDown(mapping));
    }

    /**
     * Turns the head part of the way to (yaw, pitch): {@code strength} % of what is left, at most {@code maxSpeed}
     * degrees a tick, like Aim Assist (the game smooths it between ticks). Returns the error left, in degrees.
     */
    public static double turnTowards(float yaw, float pitch, double strength, double maxSpeed) {
        LocalPlayer p = MC.player;
        if (p == null) {
            return 180.0;
        }
        float dy = net.minecraft.util.Mth.wrapDegrees(yaw - p.getYRot());
        float dp = pitch - p.getXRot();
        float k = (float)(strength / 100.0);
        float sy = net.minecraft.util.Mth.clamp(dy * k, (float)-maxSpeed, (float)maxSpeed);
        float sp = net.minecraft.util.Mth.clamp(dp * k, (float)-maxSpeed, (float)maxSpeed);
        p.setYRot(p.getYRot() + sy);
        p.setXRot(net.minecraft.util.Mth.clamp(p.getXRot() + sp, -90.0F, 90.0F));
        return Math.hypot(dy - sy, dp - sp);
    }

    /** Yaw / pitch from your eyes to a point. */
    public static float[] anglesTo(net.minecraft.world.phys.Vec3 at) {
        LocalPlayer p = MC.player;
        net.minecraft.world.phys.Vec3 d = at.subtract(p.getEyePosition());
        float yaw = (float)(Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
        float pitch = (float)-Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        return new float[]{yaw, pitch};
    }

    /** How far off the crosshair a point is, in degrees. */
    public static double offCrosshair(net.minecraft.world.phys.Vec3 at) {
        LocalPlayer p = MC.player;
        net.minecraft.world.phys.Vec3 to = at.subtract(p.getEyePosition()).normalize();
        return Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, p.getViewVector(1.0F).dot(to)))));
    }

    public static boolean looking() {
        return !Float.isNaN(restorePitch);
    }

    /**
     * Exact height of your feet above the first solid surface under you (blocks, with fractions: slabs, the top of a
     * block), up to {@code max}; {@code max} when nothing is that close.
     */
    public static double heightAboveGround(double max) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null) {
            return max;
        }
        double feet = p.getY();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int top = (int)Math.floor(feet);
        for (int y = top; y >= top - (int)Math.ceil(max) - 1; y--) {
            at.set(p.getBlockX(), y, p.getBlockZ());
            BlockState s = MC.level.getBlockState(at);
            VoxelShape shape = s.getCollisionShape(MC.level, at);
            if (!shape.isEmpty()) {
                double surface = y + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (surface <= feet + 0.01) {
                    return Math.max(0.0, feet - surface);
                }
            }
        }
        return max;
    }
}
