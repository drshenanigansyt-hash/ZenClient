package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Anchor macro (anchor tech): one key does place, charge, detonate on the block face under your crosshair, one action a
 * tick, using only what you aim at (no head turn). Needs a respawn anchor and glowstone in the hotbar. Started from its
 * key in Controls or /zen anchor.
 */
public class AnchorMacro extends Module {
    private static AnchorMacro instance;
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held at the end", true));
    private Stage stage = Stage.IDLE;
    private BlockPos anchor;
    private int held = -1;
    private int ticks;
    private boolean autoOn;

    private enum Stage {
        IDLE,
        CHARGE,
        DETONATE,
        RESTORE
    }

    public AnchorMacro() {
        super("Anchor Macro", "Place, charge and detonate a respawn anchor on the block under your crosshair, from one key (anchor tech).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    public static AnchorMacro get() {
        return instance;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Anchor Macro] " + Lang.t(text)), true);
        }
    }

    private static boolean popItem(ItemStack s) {
        return !s.is(Items.GLOWSTONE) && !s.is(Items.RESPAWN_ANCHOR);
    }

    /** Starts the macro. Returns false (and says why when {@code tell}) when it cannot. */
    public boolean start(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.stage != Stage.IDLE || CombatUtil.busy()) {
            return false;
        }
        if (MC.level.dimension() == Level.NETHER) {
            if (tell) {
                this.say("Respawn anchors do not explode in the Nether");
            }
            return false;
        }
        if (p.isShiftKeyDown()) {
            if (tell) {
                this.say("Stop sneaking: a sneaking click would not charge the anchor");
            }
            return false;
        }
        if (!(MC.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            if (tell) {
                this.say("Aim at a block");
            }
            return false;
        }
        int anchorSlot = CombatUtil.hotbar(s -> s.is(Items.RESPAWN_ANCHOR));
        int glow = CombatUtil.hotbar(s -> s.is(Items.GLOWSTONE));
        if (anchorSlot < 0 || glow < 0) {
            if (tell) {
                this.say("You need a respawn anchor and glowstone in your hotbar");
            }
            return false;
        }
        BlockPos clicked = hit.getBlockPos();
        BlockPos spot = MC.level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(hit.getDirection());
        if (!MC.level.getBlockState(spot).canBeReplaced()) {
            if (tell) {
                this.say("No room for an anchor there");
            }
            return false;
        }
        if (Safety.isOn() && p.getEyePosition().distanceTo(Vec3.atCenterOf(spot)) < 2.5) {
            if (tell) {
                this.say("Too close: the blast would hit you (Safeguards)");
            }
            return false;
        }
        var inv = p.getInventory();
        this.held = inv.getSelectedSlot();
        inv.setSelectedSlot(anchorSlot);
        boolean placed = MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit).consumesAction();
        if (!placed) {
            inv.setSelectedSlot(this.held);
            this.held = -1;
            if (tell) {
                this.say("The anchor could not be placed there");
            }
            return false;
        }
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
        this.anchor = spot.immutable();
        this.stage = Stage.CHARGE;
        this.ticks = 0;
        if (!this.isActive()) {
            this.autoOn = true;
            this.setActive(true);
        }
        return true;
    }

    private void finish() {
        LocalPlayer p = MC.player;
        if (p != null && this.switchBack.get() && this.held >= 0) {
            p.getInventory().setSelectedSlot(this.held);
        }
        this.stage = Stage.IDLE;
        this.anchor = null;
        this.held = -1;
        if (this.autoOn) {
            this.autoOn = false;
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        if (this.stage != Stage.IDLE) {
            this.autoOn = false;
            this.finish();
        }
    }

    private boolean click(LocalPlayer p, int slot) {
        p.getInventory().setSelectedSlot(slot);
        Vec3 c = Vec3.atCenterOf(this.anchor);
        net.minecraft.core.Direction face = net.minecraft.core.Direction.getApproximateNearest(p.getEyePosition().subtract(c));
        Vec3 at = c.add(face.getUnitVec3().scale(0.5));
        boolean ok = MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(at, face, this.anchor, false)).consumesAction();
        if (ok) {
            p.swing(InteractionHand.MAIN_HAND);
            CombatUtil.acted();
        }
        return ok;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.stage == Stage.IDLE) {
            return;
        }
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.ticks++ > 12 || p.isShiftKeyDown()
            || MC.level.dimension() == Level.NETHER) {
            this.finish();
            return;
        }
        var state = MC.level.getBlockState(this.anchor);
        switch (this.stage) {
            case CHARGE -> {
                if (!state.is(Blocks.RESPAWN_ANCHOR)) {
                    return; // the server has not confirmed the anchor yet
                }
                if (CombatUtil.busy()) {
                    return;
                }
                int glow = CombatUtil.hotbar(s -> s.is(Items.GLOWSTONE));
                if (glow < 0) {
                    this.finish();
                } else if (this.click(p, glow)) {
                    this.stage = Stage.DETONATE;
                }
            }
            case DETONATE -> {
                if (!state.is(Blocks.RESPAWN_ANCHOR) || state.getValue(RespawnAnchorBlock.CHARGE) <= 0) {
                    return; // wait for the charge to show up
                }
                if (CombatUtil.busy()) {
                    return;
                }
                int pop = CombatUtil.hotbar(AnchorMacro::popItem);
                if (pop < 0) {
                    // a full hotbar of anchors / glowstone: clicking again would only re-charge it
                    this.say("No free hotbar slot or other item to set the anchor off with");
                    this.finish();
                    return;
                }
                if (this.click(p, pop)) {
                    this.stage = Stage.RESTORE;
                }
            }
            default -> this.finish(); // a tick after the blast: back to the slot you held
        }
    }

    @Override
    public String info() {
        return this.stage == Stage.IDLE ? "" : this.stage.name().toLowerCase();
    }
}
