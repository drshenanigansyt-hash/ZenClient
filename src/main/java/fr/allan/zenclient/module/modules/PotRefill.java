package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Pot refill: between fights, moves splash potions from your inventory into your hotbar so Auto Pot (or you) always has
 * some at hand. Healing first, then (with "Buffs") Strength, Speed and Fire Resistance, into empty hotbar slots only, one
 * every few ticks. It waits while an enemy is close, unless your inventory is open (you chose to stop and refill).
 */
public class PotRefill extends Module {
    private final Setting.Number keep = this.add(new Setting.Number("Healing in hotbar", "Keep this many Healing splash stacks in the hotbar", 2.0, 1.0, 6.0));
    private final Setting.Bool buffs = this.add(new Setting.Bool("Buffs", "Also keep one Strength, Speed and Fire Resistance splash in the hotbar", true));
    private final Setting.Number calm = this.add(new Setting.Number("Enemy distance", "Only refill with no enemy closer than this, in blocks (inventory open: always)", 10.0, 0.0, 40.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two moves", 3.0, 1.0, 20.0));
    private int wait;

    public PotRefill() {
        super("Pot Refill", "Between fights, moves splash potions from your inventory into empty hotbar slots: Healing first, then buffs (SMP kit).", Category.COMBAT);
    }

    private static Predicate<ItemStack> splash(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        return s -> AutoPot.potionWith(s, Items.SPLASH_POTION, effect);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || p.isCreative()) {
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        boolean open = MC.screen instanceof InventoryScreen;
        if (MC.screen != null && !open || !open && (CombatUtil.busy() || CombatUtil.nearestEnemy(this.calm.get()) != null)) {
            return;
        }
        int empty = -1;
        for (int i = 0; i < 9; i++) {
            if (p.getInventory().getItem(i).isEmpty()) {
                empty = i;
                break;
            }
        }
        if (empty < 0) {
            return;
        }
        Predicate<ItemStack> heal = splash(MobEffects.INSTANT_HEALTH);
        Predicate<ItemStack> want = null;
        if (CombatUtil.hotbarCount(heal) < this.keep.get().intValue()) {
            want = heal;
        } else if (this.buffs.get()) {
            for (var effect : java.util.List.of(MobEffects.STRENGTH, MobEffects.SPEED, MobEffects.FIRE_RESISTANCE)) {
                Predicate<ItemStack> buff = splash(effect);
                if (CombatUtil.hotbar(buff) < 0 && this.inInventory(p, buff) >= 0) {
                    want = buff;
                    break;
                }
            }
        }
        if (want == null) {
            return;
        }
        int from = this.inInventory(p, want);
        if (from >= 0) {
            // SWAP with a hotbar button: the inventory slot and the (empty) hotbar slot trade places
            MC.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, from, empty, ClickType.SWAP, p);
            this.wait = this.delay.get().intValue();
        }
    }

    /** Menu slot (9-35 in the player's inventory menu) of a matching item outside the hotbar, or -1. */
    private int inInventory(LocalPlayer p, Predicate<ItemStack> wanted) {
        for (int i = 9; i < 36; i++) {
            if (wanted.test(p.getInventory().getItem(i))) {
                return i;
            }
        }
        return -1;
    }
}
