package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * SMP potions in a fight:
 * - Healing splash at your feet when you drop low, two in a row when you are about to die.
 * - Strength, Speed and Fire Resistance thrown again just before they run out; drinkable ones are drunk instead when
 *   nobody is close enough to punish the 1.6 s drink.
 * It throws from the ground (from mid-jump the splash lands far below you and is mostly wasted), never while you are
 * eating (a gapple must not be cut short), and pulls potions from your inventory into the hotbar when it runs out.
 */
public class AutoPot extends Module {
    private final Setting.Number heal = this.add(new Setting.Number("Heal below", "Throw a Healing splash under this much health (20 = full)", 10.0, 2.0, 19.0));
    private final Setting.Number twice = this.add(new Setting.Number("Double below", "Throw two Healing splashes in a row under this much health", 6.0, 0.0, 15.0));
    private final Setting.Bool buffs = this.add(new Setting.Bool("Buffs", "Re-apply Strength, Speed and Fire Resistance when they wear off", true));
    private final Setting.Number refresh = this.add(new Setting.Number("Refresh at", "Re-apply a buff when it has this many seconds left", 3.0, 0.0, 30.0));
    private final Setting.Bool drink = this.add(new Setting.Bool("Drink buffs", "Drink buff potions too, when no enemy is close", true));
    private final Setting.Number drinkSafe = this.add(new Setting.Number("Drink safe distance", "Only drink with no enemy closer than this, in blocks", 8.0, 0.0, 32.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two throws", 8.0, 2.0, 40.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private int wait;
    private boolean secondHeal;
    private int drinking = -1;
    private int drinkSlot = -1;
    private int drinkFrom = -1;
    private Holder<MobEffect> drinkingFor;

    public AutoPot() {
        super("Auto Pot", "Throws Healing splashes when you are low and keeps Strength, Speed and Fire Resistance up (SMP kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    static boolean potionWith(ItemStack s, Item kind, Holder<MobEffect> effect) {
        if (!s.is(kind)) {
            return false;
        }
        PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
        if (pc == null) {
            return false;
        }
        for (MobEffectInstance e : pc.getAllEffects()) {
            if (e.getEffect().equals(effect)) {
                return true;
            }
        }
        return false;
    }

    private boolean needs(LocalPlayer p, Holder<MobEffect> e) {
        MobEffectInstance have = p.getEffect(e);
        return have == null || !have.isInfiniteDuration() && have.getDuration() < this.refresh.get() * 20.0;
    }

    private void stopDrinking(LocalPlayer p) {
        if (this.drinking >= 0) {
            MC.options.keyUse.setDown(false);
            if (p != null && p.isUsingItem() && MC.gameMode != null) {
                MC.gameMode.releaseUsingItem(p);
            }
            if (p != null && (Boolean)this.switchBack.get() && this.drinkFrom >= 0 && p.getInventory().getSelectedSlot() == this.drinkSlot) {
                p.getInventory().setSelectedSlot(this.drinkFrom);
            }
        }
        this.drinking = -1;
        this.drinkSlot = -1;
        this.drinkFrom = -1;
        this.drinkingFor = null;
    }

    @Override
    public void onDisable() {
        this.stopDrinking(MC.player);
        this.secondHeal = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        // drinking a buff: keep holding use until it is done; give up if an enemy closes in or it takes too long
        if (this.drinking >= 0) {
            this.drinking++;
            boolean threat = CombatUtil.threatNear(this.drinkSafe.get() * 0.6);
            boolean done = this.drinkingFor != null && !this.needs(p, this.drinkingFor);
            if (threat || done || this.drinking > 50 || this.drinking > 4 && !p.isUsingItem()
                || p.getInventory().getSelectedSlot() != this.drinkSlot || p.getHealth() < this.heal.get()) {
                this.stopDrinking(p);
                this.wait = 4;
            } else {
                MC.options.keyUse.setDown(true);
                CombatUtil.acted();
            }
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        if (CombatUtil.busy()) {
            return;
        }
        boolean grounded = p.onGround() || p.isInWater();
        // healing first
        if (p.getHealth() < this.heal.get() || this.secondHeal) {
            if (!grounded && p.getHealth() > this.twice.get()) {
                return; // wait to land, unless it is now or never
            }
            int slot = CombatUtil.hotbarOrRefill(s -> potionWith(s, Items.SPLASH_POTION, MobEffects.INSTANT_HEALTH));
            if (slot >= 0) {
                CombatUtil.useDown(slot, (Boolean)this.switchBack.get());
                boolean again = !this.secondHeal && p.getHealth() < this.twice.get()
                    && CombatUtil.hotbarCount(s -> potionWith(s, Items.SPLASH_POTION, MobEffects.INSTANT_HEALTH)) > 1;
                this.secondHeal = again;
                this.wait = again ? 1 : this.delay.get().intValue();
            } else {
                this.secondHeal = false;
            }
            return;
        }
        if (!(Boolean)this.buffs.get() || !grounded) {
            return;
        }
        for (Holder<MobEffect> e : List.of(MobEffects.STRENGTH, MobEffects.SPEED, MobEffects.FIRE_RESISTANCE)) {
            if (!this.needs(p, e)) {
                continue;
            }
            int splash = CombatUtil.hotbar(s -> potionWith(s, Items.SPLASH_POTION, e));
            if (splash >= 0) {
                CombatUtil.useDown(splash, (Boolean)this.switchBack.get());
                this.wait = this.delay.get().intValue();
                return;
            }
            if ((Boolean)this.drink.get() && !CombatUtil.threatNear(this.drinkSafe.get())) {
                int potion = CombatUtil.hotbar(s -> potionWith(s, Items.POTION, e));
                if (potion >= 0) {
                    this.drinkFrom = p.getInventory().getSelectedSlot();
                    this.drinkSlot = potion;
                    p.getInventory().setSelectedSlot(potion);
                    this.drinkingFor = e;
                    this.drinking = 0;
                    MC.options.keyUse.setDown(true);
                    CombatUtil.acted();
                    return;
                }
            }
            // none in the hotbar: bring a splash one up for next time
            CombatUtil.hotbarOrRefill(s -> potionWith(s, Items.SPLASH_POTION, e));
        }
    }
}
