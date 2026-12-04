package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class AutoEat extends Module {
    private final Setting.Number hunger = this.add(
        new Setting.Number("Hunger", "Eat food when the hunger bar is at or below this (out of 20; 0 = never eat for hunger)", 14.0, 0.0, 19.0)
    );
    private final Setting.Number gappleHealth = this.add(
        new Setting.Number("Gapple health", "Eat a golden apple at or below this much health + absorption (0 = never)", 10.0, 0.0, 19.0)
    );
    private final Setting.Bool enchantedFirst = this.add(
        new Setting.Bool("Enchanted first", "When health is low, eat an enchanted golden apple before a normal one", false)
    );
    private final Setting.Bool gapplesForHunger = this.add(
        new Setting.Bool("Gapples for hunger", "Also eat golden apples when only hungry (off: keep them for low health)", false)
    );
    private boolean eating;
    private InteractionHand hand;
    private int eatSlot;
    private int prevSlot = -1;
    private int started;
    private int ticks;
    private int cooldown;

    public AutoEat() {
        super("Auto Eat", "Eats food when you are hungry and a golden apple when your health is low, then goes back to your slot.", Category.COMBAT);
    }

    private static boolean harmful(ItemStack s) {
        return s.is(Items.ROTTEN_FLESH)
            || s.is(Items.SPIDER_EYE)
            || s.is(Items.POISONOUS_POTATO)
            || s.is(Items.PUFFERFISH)
            || s.is(Items.CHORUS_FRUIT)
            || s.is(Items.SUSPICIOUS_STEW);
    }

    private static boolean gapple(ItemStack s) {
        return s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private double foodScore(ItemStack s) {
        FoodProperties food = s.get(DataComponents.FOOD);
        return food != null && !harmful(s) && (!gapple(s) || this.gapplesForHunger.get()) ? food.nutrition() * 2.0 + food.saturation() : -1.0;
    }

    private double gappleScore(ItemStack s) {
        if (s.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            return this.enchantedFirst.get() ? 2.0 : 1.0;
        } else if (s.is(Items.GOLDEN_APPLE)) {
            return this.enchantedFirst.get() ? 1.0 : 2.0;
        } else {
            return -1.0;
        }
    }

    private int pick(Inventory inv, boolean forHealth) {
        int best = -1;
        double bestScore = 0.0;
        ItemStack off = inv.getItem(40);
        double offScore = forHealth ? this.gappleScore(off) : this.foodScore(off);
        if (offScore > 0.0) {
            best = 40;
            bestScore = offScore;
        }

        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            double score = forHealth ? this.gappleScore(s) : this.foodScore(s);
            if (score > bestScore) {
                best = i;
                bestScore = score;
            }
        }

        return best;
    }

    private static boolean physicallyDown() {
        Key key = KeyBindingHelper.getBoundKeyOf(MC.options.keyUse);
        long window = MC.getWindow().handle();
        return key.getType() == Type.MOUSE
            ? GLFW.glfwGetMouseButton(window, key.getValue()) == 1
            : key.getType() == Type.KEYSYM && key.getValue() > 0 && GLFW.glfwGetKey(window, key.getValue()) == 1;
    }

    private void stop(LocalPlayer player) {
        if (this.eating) {
            this.eating = false;
            MC.options.keyUse.setDown(physicallyDown());
            if (player != null && player.isUsingItem() && MC.gameMode != null) {
                MC.gameMode.releaseUsingItem(player);
            }

            if (player != null && this.hand == InteractionHand.MAIN_HAND && this.prevSlot >= 0 && player.getInventory().getSelectedSlot() == this.eatSlot) {
                player.getInventory().setSelectedSlot(this.prevSlot);
            }

            this.prevSlot = -1;
            this.cooldown = 10;
        }
    }

    @Override
    public void onDisable() {
        this.stop(MC.player);
    }

    public boolean isEating() {
        return this.eating;
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player != null && MC.gameMode != null && MC.level != null) {
            this.ticks++;
            if (this.eating) {
                boolean slotMoved = this.hand == InteractionHand.MAIN_HAND && player.getInventory().getSelectedSlot() != this.eatSlot;
                if (MC.screen == null
                    && !slotMoved
                    && player.isAlive()
                    && this.ticks - this.started <= 80
                    && (this.ticks - this.started <= 3 || player.isUsingItem())) {
                    MC.options.keyUse.setDown(true);
                } else {
                    this.stop(player);
                }
            } else if (this.cooldown > 0) {
                this.cooldown--;
            } else if (MC.screen == null
                && !player.isUsingItem()
                && !player.isCreative()
                && !player.isSpectator()
                && player.isAlive()
                && (Modules.freecam == null || !Modules.freecam.isActive())) {
                Inventory inv = player.getInventory();
                int slot = -1;
                double hp = player.getHealth() + player.getAbsorptionAmount();
                double gappleAt = (Double)this.gappleHealth.get();
                if (gappleAt > 0.0 && hp <= gappleAt) {
                    slot = this.pick(inv, true);
                }

                if (slot < 0 && (Double)this.hunger.get() > 0.0 && player.getFoodData().getFoodLevel() <= ((Double)this.hunger.get()).intValue()) {
                    slot = this.pick(inv, false);
                }

                if (slot >= 0) {
                    this.hand = slot == 40 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                    if (this.hand == InteractionHand.MAIN_HAND) {
                        this.prevSlot = inv.getSelectedSlot();
                        this.eatSlot = slot;
                        inv.setSelectedSlot(slot);
                    }

                    MC.gameMode.useItem(player, this.hand);
                    if (!player.isUsingItem()) {
                        if (this.hand == InteractionHand.MAIN_HAND && this.prevSlot >= 0) {
                            inv.setSelectedSlot(this.prevSlot);
                        }

                        this.prevSlot = -1;
                        this.cooldown = 20;
                    } else {
                        this.eating = true;
                        this.started = this.ticks;
                        MC.options.keyUse.setDown(true);
                    }
                }
            }
        } else {
            this.eating = false;
        }
    }
}
