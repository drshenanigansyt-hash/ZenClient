package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Gear;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.Equippable;

public class AutoArmor extends Module {
    private static final EquipmentSlot[] SLOTS = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private final Setting.Choice<AutoArmor.Prefer> prefer = this.add(
        new Setting.Choice<>(
            "Prefer",
            "Which protection counts more when two pieces are close: Blast for crystal and anchor PvP, Protection for everything else",
            AutoArmor.Prefer.BLAST
        )
    );
    private final Setting.Number swapAt = this.add(
        new Setting.Number("Swap at uses left", "Swap a worn piece for another one when it has this many uses left or fewer (0 = never)", 10.0, 0.0, 200.0)
    );
    private final Setting.Bool keepElytra = this.add(new Setting.Bool("Keep elytra", "Never swap a worn elytra for a chestplate", true));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two swaps", 2.0, 0.0, 20.0));
    private int wait;

    public AutoArmor() {
        super("Auto Armor", "Wears the best armour you carry and swaps out pieces that are about to break.", Category.COMBAT);
    }

    private double score(ItemStack stack, EquipmentSlot slot) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable != null && equippable.slot() == slot && !stack.has(DataComponents.GLIDER)) {
            ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            double armor = mods.compute(Attributes.ARMOR, 0.0, slot);
            double toughness = mods.compute(Attributes.ARMOR_TOUGHNESS, 0.0, slot);
            if (armor <= 0.0 && toughness <= 0.0) {
                return Double.NaN;
            }

            boolean blastFirst = this.prefer.get() == AutoArmor.Prefer.BLAST;
            double s = armor * 10.0 + toughness * 4.0;
            s += Gear.level(stack, Enchantments.PROTECTION) * (blastFirst ? 2.0 : 3.5);
            s += Gear.level(stack, Enchantments.BLAST_PROTECTION) * (blastFirst ? 3.5 : 1.0);
            s += Gear.level(stack, Enchantments.FIRE_PROTECTION) + Gear.level(stack, Enchantments.PROJECTILE_PROTECTION);
            s += Gear.level(stack, Enchantments.UNBREAKING) * 0.2 + Gear.level(stack, Enchantments.MENDING) * 0.3;
            if (Gear.level(stack, Enchantments.BINDING_CURSE) > 0) {
                s -= 500.0;
            }

            int limit = ((Double)this.swapAt.get()).intValue();
            if (limit > 0 && Gear.usesLeft(stack) <= limit) {
                s -= 1000.0;
            }

            return s;
        } else {
            return Double.NaN;
        }
    }

    private static int armorMenuSlot(EquipmentSlot slot) {
        switch (slot) {
            case HEAD:
                return 5;
            case CHEST:
                return 6;
            case LEGS:
                return 7;
            default:
                return 8;
        }
    }

    static int menuSlot(int index) {
        return index < 9 ? 36 + index : index;
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player != null && MC.gameMode != null && !player.isCreative() && !player.isSpectator() && player.isAlive()) {
            if (this.wait > 0) {
                this.wait--;
            } else if (player.containerMenu == player.inventoryMenu && player.containerMenu.getCarried().isEmpty()) {
                for (EquipmentSlot slot : SLOTS) {
                    ItemStack worn = player.getItemBySlot(slot);
                    if ((slot != EquipmentSlot.CHEST || !worn.has(DataComponents.GLIDER) || !(Boolean)this.keepElytra.get())
                        && (worn.isEmpty() || Gear.level(worn, Enchantments.BINDING_CURSE) <= 0)) {
                        double wornScore;
                        if (worn.isEmpty()) {
                            wornScore = -1.0E9;
                        } else {
                            wornScore = this.score(worn, slot);
                            if (Double.isNaN(wornScore)) {
                                continue;
                            }
                        }

                        int best = -1;
                        double bestScore = wornScore + 0.5;

                        for (int i = 0; i < 36; i++) {
                            double s = this.score(player.getInventory().getItem(i), slot);
                            if (!Double.isNaN(s) && s > bestScore) {
                                bestScore = s;
                                best = i;
                            }
                        }

                        if (best >= 0) {
                            int id = player.inventoryMenu.containerId;
                            int from = menuSlot(best);
                            int to = armorMenuSlot(slot);
                            MC.gameMode.handleInventoryMouseClick(id, from, 0, ClickType.PICKUP, player);
                            MC.gameMode.handleInventoryMouseClick(id, to, 0, ClickType.PICKUP, player);
                            MC.gameMode.handleInventoryMouseClick(id, from, 0, ClickType.PICKUP, player);
                            this.wait = ((Double)this.delay.get()).intValue();
                            return;
                        }
                    }
                }
            }
        }
    }

    public enum Prefer {
        BLAST("Blast"),
        PROTECTION("Protection");

        private final String label;

        Prefer(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
