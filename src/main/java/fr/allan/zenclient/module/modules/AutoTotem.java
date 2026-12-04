package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AutoTotem extends Module {
    private final Setting.Number delay = this.add(
        new Setting.Number(
            "Delay", "Ticks to wait after the offhand loses its totem before the next one goes in (0 = straight away, 20 = one second)", 0.0, 0.0, 20.0
        )
    );
    private final Setting.Bool replace = this.add(
        new Setting.Bool(
            "Replace offhand", "Also swap out what you hold in your offhand (a shield, food...) for a totem. Off: only fill an empty offhand", true
        )
    );
    private final Setting.Number health = this.add(
        new Setting.Number("Below health", "Only put a totem in at or below this much health + absorption (20 = always)", 20.0, 1.0, 20.0)
    );
    private final Setting.Bool hotbar = this.add(
        new Setting.Bool(
            "Use hotbar", "Also take totems from the hotbar. Off: only from the rest of the inventory, so the hotbar ones stay where you put them", true
        )
    );
    private final Setting.Bool alerts = this.add(
        new Setting.Bool("Alerts", "Tell you when a totem pops and how many are left, and warn you when there are none", true)
    );
    private int waited;
    private int cooldown;
    private boolean hadTotem;
    private boolean warned;
    private String infoText = "0";

    public AutoTotem() {
        super("Auto Totem", "Keeps a totem of undying in your offhand: the next one goes in as soon as one pops.", Category.COMBAT);
    }

    @Override
    public void onEnable() {
        this.waited = 0;
        this.cooldown = 0;
        this.warned = false;
        this.hadTotem = MC.player != null && MC.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    private static int count(Inventory inv) {
        int n = 0;

        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.TOTEM_OF_UNDYING)) {
                n += s.getCount();
            }
        }

        ItemStack off = inv.getItem(40);
        return off.is(Items.TOTEM_OF_UNDYING) ? n + off.getCount() : n;
    }

    private void tell(String text, int color) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Auto Totem", text, color);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Auto Totem] " + text), true);
        }
    }

    private int findTotemSlot(LocalPlayer player, AbstractContainerMenu menu) {
        Inventory inv = player.getInventory();
        int hotbarSlot = -1;

        for (int i = 0; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            if (slot.container == inv && slot.getItem().is(Items.TOTEM_OF_UNDYING)) {
                int index = slot.getContainerSlot();
                if (index >= 9 && index < 36) {
                    return i;
                }

                if (index >= 0 && index < 9 && hotbarSlot < 0) {
                    hotbarSlot = i;
                }
            }
        }

        return this.hotbar.get() ? hotbarSlot : -1;
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player != null && MC.gameMode != null) {
            Inventory inv = player.getInventory();
            int total = count(inv);
            this.infoText = String.valueOf(total);
            boolean holding = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
            if (this.hadTotem && !holding && player.isAlive() && (player.hurtTime > 0 || player.getHealth() <= 2.0F) && (Boolean)this.alerts.get()) {
                this.tell(total > 0 ? Lang.f("Totem popped, %d left", total) : Lang.t("Totem popped, none left!"), total > 0 ? -10934 : -43674);
                this.warned = total == 0;
            }

            this.hadTotem = holding;
            if (this.cooldown > 0) {
                this.cooldown--;
            } else if (holding || player.isDeadOrDying() || player.isSpectator() || player.isCreative()) {
                this.waited = 0;
            } else if (player.getOffhandItem().isEmpty() || (Boolean)this.replace.get()) {
                double limit = (Double)this.health.get();
                if (!(limit < 20.0) || !(player.getHealth() + player.getAbsorptionAmount() > limit)) {
                    if (this.waited < ((Double)this.delay.get()).intValue()) {
                        this.waited++;
                    } else {
                        AbstractContainerMenu menu = player.containerMenu;
                        int slot = this.findTotemSlot(player, menu);
                        if (slot < 0) {
                            if (!this.warned && total == 0 && (Boolean)this.alerts.get()) {
                                this.tell(Lang.t("No totems left!"), -43674);
                            }

                            this.warned = total == 0;
                        } else {
                            MC.gameMode.handleInventoryMouseClick(menu.containerId, slot, 40, ClickType.SWAP, player);
                            this.waited = 0;
                            this.warned = false;
                            this.cooldown = 2;
                        }
                    }
                }
            }
        }
    }

    @Override
    public String info() {
        return this.infoText;
    }
}
