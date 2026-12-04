package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public class AutoSell extends Module {
    private static final int COLOR = -10682448;
    private static final int OPEN_TIMEOUT_TICKS = 40;
    private static final int CONFIRM_DELAY_TICKS = 3;
    private static final int CLOSE_DELAY_TICKS = 3;
    private final Setting.Bool repeat = this.add(
        new Setting.Bool("Repeat", "Keep selling whenever enough items build up. Off = sell once, then switch off", true)
    );
    private final Setting.Number minStacks = this.add(
        new Setting.Number("Min stacks", "Start a sale once at least this many stacks can be sold", 1.0, 1.0, 36.0)
    );
    private final Setting.Number clicksPerTick = this.add(
        new Setting.Number("Clicks per tick", "Items moved into the menu each tick (lower it if the server kicks you)", 12.0, 1.0, 40.0)
    );
    private final Setting.Number cooldown = this.add(
        new Setting.Number("Cooldown", "Ticks to wait after a sale before the next one (20 = 1 second)", 20.0, 2.0, 200.0)
    );
    private final Setting.Bool keepHotbar = this.add(new Setting.Bool("Keep hotbar", "Never sell items in your hotbar", true));
    private final Setting.Bool skipGear = this.add(new Setting.Bool("Skip gear", "Never sell tools, weapons and armour (anything with durability)", true));
    private final Setting.ItemList skipItems = this.add(
        new Setting.ItemList(
            "Skip items",
            "Click to choose the items to keep (Shulker Box keeps every colour)",
            "minecraft:totem_of_undying",
            "minecraft:elytra",
            "minecraft:shulker_box"
        )
    );
    private final Setting.Text confirmText = this.add(
        new Setting.Text("Confirm button", "Text on the menu's confirm button. Leave empty if closing the menu already sells", "confirm")
    );
    private final Setting.Number confirmSlot = this.add(
        new Setting.Number("Confirm slot", "Menu slot to click instead of searching by text (-1 = search by text)", -1.0, -1.0, 53.0)
    );
    private final Setting.Text server = this.add(new Setting.Text("Server", "Only run on servers whose address contains this (empty = any server)", "donutsmp"));
    private final Setting.Action sellNow = this.add(new Setting.Action("Sell now", "Sell once right now, then switch off", this::requestSale));
    private AutoSell.Phase phase = AutoSell.Phase.IDLE;
    private int ticks;
    private int menuBaseline;
    private boolean warnedNoButton;
    private boolean sellRequested;
    private boolean singleShot;
    private final ArrayDeque<Integer> queue = new ArrayDeque<>();

    public AutoSell() {
        super("Auto Sell", "Runs /sell and moves everything sellable into the menu in a few ticks.", Category.UTILITY);
        this.restoreOnLoad = false;
        this.defaultKey(86);
    }

    private void requestSale() {
        this.sellRequested = true;
        if (!this.isActive()) {
            this.singleShot = true;
            this.setActive(true);
        }
    }

    @Override
    public void onEnable() {
        this.reset();
        if (!this.serverAllowed()) {
            this.say(Lang.f("This only runs on servers matching \"%s\" (see the Server setting)", ((String)this.server.get()).trim()), true);
            this.sellRequested = false;
            this.singleShot = false;
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        if (this.phase != AutoSell.Phase.IDLE && this.phase != AutoSell.Phase.COOLDOWN && MC.screen instanceof AbstractContainerScreen) {
            MC.screen.onClose();
        }

        this.reset();
        this.sellRequested = false;
        this.singleShot = false;
    }

    @Override
    public void onReload() {
        this.reset();
    }

    private void reset() {
        this.phase = AutoSell.Phase.IDLE;
        this.ticks = 0;
        this.queue.clear();
    }

    private void go(AutoSell.Phase next) {
        this.phase = next;
        this.ticks = 0;
    }

    @Override
    public String info() {
        return this.phase != AutoSell.Phase.IDLE && this.phase != AutoSell.Phase.COOLDOWN ? Lang.t("selling") : "";
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player != null && MC.level != null && MC.gameMode != null && player.connection != null) {
            this.ticks++;
            switch (this.phase) {
                case IDLE:
                    this.tickIdle(player);
                    break;
                case WAIT_OPEN:
                    this.tickWaitOpen(player);
                    break;
                case FILL:
                    this.tickFill(player);
                    break;
                case CONFIRM_WAIT:
                    this.tickConfirmWait(player);
                    break;
                case AFTER_CONFIRM:
                    if (this.ticks >= 3) {
                        if (this.menuOpen(player)) {
                            MC.screen.onClose();
                        }

                        this.go(AutoSell.Phase.COOLDOWN);
                    }
                    break;
                case COOLDOWN:
                    this.tickCooldown(player);
            }
        } else {
            this.reset();
        }
    }

    private void tickIdle(LocalPlayer player) {
        if (this.serverAllowed() && MC.screen == null) {
            int stacks = this.sellableStacks(player);
            boolean forced = this.sellRequested;
            if (stacks >= (forced ? 1 : ((Double)this.minStacks.get()).intValue())) {
                this.sellRequested = false;
                player.connection.sendCommand("sell");
                this.go(AutoSell.Phase.WAIT_OPEN);
            } else {
                if (forced || !(Boolean)this.repeat.get()) {
                    this.say(Lang.t("Nothing to sell"), false);
                    this.finish();
                }
            }
        }
    }

    private void tickWaitOpen(LocalPlayer player) {
        if (this.menuOpen(player)) {
            this.queue.clear();
            AbstractContainerMenu menu = player.containerMenu;
            this.menuBaseline = this.menuItemCount(menu, player);

            for (Slot slot : menu.slots) {
                if (slot.container == player.getInventory() && this.canSell(slot.getContainerSlot(), slot.getItem())) {
                    this.queue.add(slot.index);
                }
            }

            this.go(AutoSell.Phase.FILL);
        } else if (this.ticks > 40) {
            this.say(Lang.t("The /sell menu did not open"), false);
            this.go(AutoSell.Phase.COOLDOWN);
        }
    }

    private void tickFill(LocalPlayer player) {
        if (!this.menuOpen(player)) {
            this.go(AutoSell.Phase.COOLDOWN);
        } else {
            AbstractContainerMenu menu = player.containerMenu;

            for (int n = ((Double)this.clicksPerTick.get()).intValue(); n > 0 && !this.queue.isEmpty(); n--) {
                MC.gameMode.handleInventoryMouseClick(menu.containerId, this.queue.poll(), 0, ClickType.QUICK_MOVE, player);
            }

            if (this.queue.isEmpty()) {
                this.go(AutoSell.Phase.CONFIRM_WAIT);
            }
        }
    }

    private void tickConfirmWait(LocalPlayer player) {
        if (!this.menuOpen(player)) {
            this.go(AutoSell.Phase.COOLDOWN);
        } else if (this.ticks >= 3) {
            if (this.menuItemCount(player.containerMenu, player) <= this.menuBaseline) {
                MC.screen.onClose();
                this.say(Lang.t("The /sell menu took none of the items, so Auto Sell switched off"), true);
                this.finish();
            } else {
                this.confirm(player);
                this.go(AutoSell.Phase.AFTER_CONFIRM);
            }
        }
    }

    private void tickCooldown(LocalPlayer player) {
        if (this.ticks >= ((Double)this.cooldown.get()).intValue()) {
            if (!this.singleShot && (Boolean)this.repeat.get()) {
                this.go(AutoSell.Phase.IDLE);
            } else {
                this.finish();
            }
        }
    }

    private void finish() {
        this.sellRequested = false;
        this.singleShot = false;
        this.setActive(false);
    }

    private void confirm(LocalPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        int target = ((Double)this.confirmSlot.get()).intValue();
        if (target < 0) {
            target = this.findConfirm(menu, player);
        }

        if (target >= 0 && target < menu.slots.size()) {
            MC.gameMode.handleInventoryMouseClick(menu.containerId, target, 0, ClickType.PICKUP, player);
        } else {
            if (!((String)this.confirmText.get()).isBlank() && !this.warnedNoButton) {
                this.warnedNoButton = true;
                this.say(
                    Lang.f(
                        "No button matching \"%s\" in the menu, so it is closed instead (fine if this server pays out on close). Menu: %s",
                        ((String)this.confirmText.get()).trim(),
                        this.describe(menu, player)
                    ),
                    true
                );
            }

            MC.screen.onClose();
        }
    }

    private int findConfirm(AbstractContainerMenu menu, LocalPlayer player) {
        String needle = ((String)this.confirmText.get()).trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return -1;
        }

        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory()
                && slot.hasItem()
                && slot.getItem().getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)) {
                return slot.index;
            }
        }

        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory() && slot.hasItem()) {
                ItemLore lore = slot.getItem().get(DataComponents.LORE);
                if (lore != null && lore.lines().stream().anyMatch(line -> line.getString().toLowerCase(Locale.ROOT).contains(needle))) {
                    return slot.index;
                }
            }
        }

        return -1;
    }

    private String describe(AbstractContainerMenu menu, LocalPlayer player) {
        List<String> parts = new ArrayList<>();

        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory() && slot.hasItem() && parts.size() < 8) {
                parts.add(slot.index + "=" + slot.getItem().getHoverName().getString());
            }
        }

        return parts.isEmpty() ? Lang.t("(empty)") : String.join(", ", parts);
    }

    private boolean menuOpen(LocalPlayer player) {
        return MC.screen instanceof AbstractContainerScreen<?> screen
            && screen.getMenu() != player.inventoryMenu
            && screen.getMenu().containerId == player.containerMenu.containerId;
    }

    private boolean serverAllowed() {
        if (!Safety.isOn()) {
            return true;
        }

        String filter = ((String)this.server.get()).trim().toLowerCase(Locale.ROOT);
        if (filter.isEmpty()) {
            return true;
        }

        ServerData data = MC.getCurrentServer();
        return data != null && data.ip.toLowerCase(Locale.ROOT).contains(filter);
    }

    private boolean canSell(int inventorySlot, ItemStack stack) {
        if (!stack.isEmpty() && inventorySlot >= 0 && inventorySlot <= 35) {
            if (!Safety.isOn()) {
                return true;
            }

            if (inventorySlot < 9 && (Boolean)this.keepHotbar.get()) {
                return false;
            }

            if ((Boolean)this.skipGear.get() && stack.isDamageableItem()) {
                return false;
            }

            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();

            for (String token : this.skipItems.paths()) {
                String t = token.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty() && id.contains(t)) {
                    return false;
                }
            }

            return true;
        } else {
            return false;
        }
    }

    private int sellableStacks(LocalPlayer player) {
        int stacks = 0;

        for (int i = 0; i < 36; i++) {
            if (this.canSell(i, player.getInventory().getItem(i))) {
                stacks++;
            }
        }

        return stacks;
    }

    private int menuItemCount(AbstractContainerMenu menu, LocalPlayer player) {
        int items = 0;

        for (Slot slot : menu.slots) {
            if (slot.container != player.getInventory()) {
                items += slot.getItem().getCount();
            }
        }

        return items;
    }

    private void say(String text, boolean chat) {
        if (MC.player != null) {
            if (chat) {
                MC.player.displayClientMessage(Component.literal("[Auto Sell] " + text), false);
            } else if (Modules.notifications != null && Modules.notifications.isActive()) {
                Modules.notifications.push("Auto Sell", text, -10682448);
            } else {
                MC.player.displayClientMessage(Component.literal("[Auto Sell] " + text), true);
            }
        }
    }

    private enum Phase {
        IDLE,
        WAIT_OPEN,
        FILL,
        CONFIRM_WAIT,
        AFTER_CONFIRM,
        COOLDOWN;
    }
}
