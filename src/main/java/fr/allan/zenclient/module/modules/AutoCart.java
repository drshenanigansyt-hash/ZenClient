package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Cart combo (TNT minecart tech): a rail under the enemy, a TNT minecart on it, and a Flame arrow into the cart, which
 * makes it blow up at once. Started from its key in Controls ("Cart combo") or /zen cart, on the enemy under your
 * crosshair (or the closest one in front of you). Your head really turns to shoot (you see it), and your hotbar slot comes
 * back at the end. Needs rails, a TNT minecart, a bow with Flame and arrows in your inventory.
 */
public class AutoCart extends Module {
    private static AutoCart instance;
    private final Setting.Number range = this.add(new Setting.Number("Range", "Reach to the enemy's feet, in blocks", 4.5, 3.0, 5.0));
    private final Setting.Number charge = this.add(new Setting.Number("Bow charge", "Ticks to draw the bow (more = straighter, slower shot)", 6.0, 3.0, 20.0));
    private final Setting.Number turnSpeed = this.add(new Setting.Number("Turn speed", "Max degrees your head turns per tick to aim the shot", 45.0, 10.0, 180.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held at the end", true));
    private Stage stage = Stage.IDLE;
    private LivingEntity target;
    private BlockPos spot;
    private int held = -1;
    private int ticks;

    private enum Stage {
        IDLE,
        RAIL,
        CART,
        DRAW,
        RELEASE,
        RESTORE
    }

    public AutoCart() {
        super("Auto Cart", "Rail, TNT minecart and a Flame arrow on the enemy in front of you, from one key (cart tech).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    public static AutoCart get() {
        return instance;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Auto Cart] " + Lang.t(text)), true);
        }
    }

    private static int flameBow(LocalPlayer p) {
        var flame = MC.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FLAME);
        for (int i = 0; i < 9; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.BOW) && EnchantmentHelper.getItemEnchantmentLevel(flame, s) > 0) {
                return i;
            }
        }
        return -1;
    }

    /** Starts the combo. Returns false (and says why when {@code tell}) when it cannot. */
    public boolean start(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || this.stage != Stage.IDLE) {
            return false;
        }
        LivingEntity t = CombatUtil.aimed();
        if (t == null) {
            LivingEntity near = CombatUtil.nearestTarget(this.range.get() + 1.0, false);
            if (near != null && CombatUtil.offCrosshair(near.position()) < 35.0) {
                t = near;
            }
        }
        if (t == null) {
            if (tell) {
                this.say("No enemy in front of you");
            }
            return false;
        }
        BlockPos feet = t.blockPosition();
        if (!MC.level.getBlockState(feet).canBeReplaced() && !MC.level.getBlockState(feet).is(BlockTags.RAILS)
            || MC.level.getBlockState(feet.below()).canBeReplaced()) {
            if (tell) {
                this.say("They are not standing on a floor a rail can go on");
            }
            return false;
        }
        if (Safety.isOn() && p.position().distanceTo(Vec3.atBottomCenterOf(feet)) < 3.0) {
            if (tell) {
                this.say("Too close: the blast would hit you too (Safeguards)");
            }
            return false;
        }
        int bow = flameBow(p);
        boolean rails = CombatUtil.hotbar(s -> s.is(ItemTags.RAILS)) >= 0 || MC.level.getBlockState(feet).is(BlockTags.RAILS);
        boolean cart = CombatUtil.hotbar(s -> s.is(Items.TNT_MINECART)) >= 0;
        if (!rails || !cart || bow < 0 || p.getProjectile(p.getInventory().getItem(bow)).isEmpty()) {
            if (tell) {
                this.say("Needs rails, a TNT minecart and a Flame bow in your hotbar, and arrows");
            }
            return false;
        }
        this.target = t;
        this.spot = feet.immutable();
        this.held = p.getInventory().getSelectedSlot();
        this.stage = MC.level.getBlockState(feet).is(BlockTags.RAILS) ? Stage.CART : Stage.RAIL;
        this.ticks = 0;
        return true;
    }

    private void finish() {
        LocalPlayer p = MC.player;
        CombatUtil.release(MC.options.keyUse);
        if (p != null && this.switchBack.get() && this.held >= 0) {
            p.getInventory().setSelectedSlot(this.held);
        }
        this.stage = Stage.IDLE;
        this.target = null;
        this.spot = null;
        this.held = -1;
    }

    @Override
    public void onDisable() {
        if (this.stage != Stage.IDLE) {
            this.finish();
        }
    }

    private boolean place(LocalPlayer p, int slot, BlockPos on) {
        var inv = p.getInventory();
        inv.setSelectedSlot(slot);
        Vec3 hit = new Vec3(on.getX() + 0.5, on.getY() + 1.0, on.getZ() + 0.5);
        boolean ok = MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, on, false)).consumesAction();
        if (ok) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        return ok;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.stage == Stage.IDLE) {
            return;
        }
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.target == null || !this.target.isAlive()
            || this.ticks++ > 60) {
            this.finish();
            return;
        }
        switch (this.stage) {
            case RAIL -> {
                int rail = CombatUtil.hotbar(s -> s.is(ItemTags.RAILS));
                if (rail < 0 || p.getEyePosition().distanceTo(Vec3.atCenterOf(this.spot)) > this.range.get() + 0.5) {
                    this.finish();
                } else if (this.place(p, rail, this.spot.below())) {
                    this.stage = Stage.CART;
                }
            }
            case CART -> {
                int cart = CombatUtil.hotbar(s -> s.is(Items.TNT_MINECART));
                if (cart < 0 || !MC.level.getBlockState(this.spot).is(BlockTags.RAILS)) {
                    this.finish(); // no cart left, or the rail did not go down
                } else if (this.place(p, cart, this.spot)) { // a cart goes on by clicking the rail itself
                    this.stage = Stage.DRAW;
                    this.ticks = 0;
                }
            }
            case DRAW -> {
                int bow = flameBow(p);
                if (bow < 0) {
                    this.finish();
                    return;
                }
                p.getInventory().setSelectedSlot(bow);
                this.aim(p);
                MC.options.keyUse.setDown(true); // vanilla draws the bow while the use key is down
                if (p.isUsingItem() && p.getTicksUsingItem() >= this.charge.get().intValue()) {
                    this.stage = Stage.RELEASE;
                }
            }
            case RELEASE -> {
                this.aim(p);
                CombatUtil.release(MC.options.keyUse); // key up: vanilla lets the arrow go next tick
                CombatUtil.acted();
                this.stage = Stage.RESTORE;
            }
            case RESTORE -> this.finish(); // a tick later: swapping off the bow before the release would cancel the shot
            default -> this.finish();
        }
    }

    /** A real head turn towards the cart, a little high for the arrow's drop. */
    private void aim(LocalPlayer p) {
        Vec3 at = Vec3.atBottomCenterOf(this.spot).add(0.0, 0.35, 0.0);
        double dist = p.getEyePosition().distanceTo(at);
        float[] angles = CombatUtil.anglesTo(at.add(0.0, dist * 0.04, 0.0));
        CombatUtil.turnTowards(angles[0], angles[1], 100.0, this.turnSpeed.get());
    }

    @Override
    public String info() {
        return this.stage == Stage.IDLE ? "" : this.stage.name().toLowerCase();
    }
}
