package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Gear;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;

public class AutoTool extends Module {
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you were on when you stop mining", true));
    private final Setting.Number keep = this.add(
        new Setting.Number("Keep uses", "Do not use a tool with this many uses left or fewer, so it does not break (0 = use it up)", 5.0, 0.0, 100.0)
    );
    private int prevSlot = -1;
    private int switchedTo = -1;
    private int idle;

    public AutoTool() {
        super("Auto Tool", "Switches to the right tool for the block you are mining, then back.", Category.UTILITY);
    }

    private double score(ItemStack stack, BlockState state) {
        int keepUses = ((Double)this.keep.get()).intValue();
        if (keepUses > 0 && stack.isDamageableItem() && Gear.usesLeft(stack) <= keepUses) {
            return -1.0;
        }

        double speed = stack.getDestroySpeed(state);
        if (speed > 1.0) {
            int efficiency = Gear.level(stack, Enchantments.EFFICIENCY);
            if (efficiency > 0) {
                speed += efficiency * efficiency + 1;
            }
        }

        boolean drops = !state.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(state);
        return (drops ? 1000.0 : 0.0) + speed;
    }

    private void restore(LocalPlayer player) {
        if (this.prevSlot >= 0 && player.getInventory().getSelectedSlot() == this.switchedTo && (Boolean)this.switchBack.get()) {
            player.getInventory().setSelectedSlot(this.prevSlot);
        }

        this.prevSlot = -1;
        this.switchedTo = -1;
    }

    @Override
    public void onDisable() {
        if (MC.player != null) {
            this.restore(MC.player);
        }
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player != null && MC.level != null && MC.gameMode != null) {
            boolean mining = MC.screen == null
                && MC.options.keyAttack.isDown()
                && !player.isCreative()
                && !player.isSpectator()
                && MC.hitResult instanceof BlockHitResult hit
                && hit.getType() == Type.BLOCK
                && (Modules.autoEat == null || !Modules.autoEat.isEating());
            if (!mining) {
                if (this.prevSlot >= 0 && ++this.idle > 5) {
                    this.restore(player);
                }
            } else {
                this.idle = 0;
                BlockState state = MC.level.getBlockState(((BlockHitResult)MC.hitResult).getBlockPos());
                if (!state.isAir()) {
                    Inventory inv = player.getInventory();
                    int current = inv.getSelectedSlot();
                    int best = current;
                    double bestScore = this.score(inv.getItem(current), state);

                    for (int i = 0; i < 9; i++) {
                        double s = this.score(inv.getItem(i), state);
                        if (s > bestScore + 0.001) {
                            best = i;
                            bestScore = s;
                        }
                    }

                    if (best != current) {
                        if (this.prevSlot < 0) {
                            this.prevSlot = current;
                        }

                        this.switchedTo = best;
                        inv.setSelectedSlot(best);
                    }
                }
            }
        }
    }
}
