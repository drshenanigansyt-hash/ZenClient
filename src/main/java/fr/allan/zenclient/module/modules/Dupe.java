package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.mixin.ContainerScreenAccessor;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.Locale;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;

/**
 * Best-effort item dupe for servers whose item handling desyncs. It rapid shift-clicks the slot your mouse is over in
 * an open container, faster than a laggy server reconciles, so during the desync the client and server can disagree on
 * where the item is. HONEST: there is no universal client dupe. Dupes are server bugs; almost all are patched, and
 * whether this does anything depends entirely on the server. It is server-visible. This is the macro, not a magic
 * exploit: point it at a method/server that is known to desync. Off after a relaunch; with Safeguards on it only runs
 * on the server named in "Server".
 */
public class Dupe extends Module {
    private final Setting.Number clicksPerTick = this.add(
        new Setting.Number("Clicks per tick", "How many shift-clicks to send each tick on the hovered slot", 4.0, 1.0, 20.0)
    );
    private final Setting.Text server = this.add(
        new Setting.Text("Server", "Only run on a server whose address contains this (Safeguards). Leave as is if unsure", "")
    );
    private final Setting.Bool needHold = this.add(
        new Setting.Bool("Only while holding the key", "Only click while this module's keybind is held", false)
    );
    private int sent;
    private boolean warned;

    public Dupe() {
        super("Dupe", "Rapid shift-clicks the hovered container slot to exploit a desyncing server (experimental; most servers are patched).", Category.UTILITY);
        this.restoreOnLoad = false;
    }

    @Override
    public void onEnable() {
        this.sent = 0;
        if (!this.warned) {
            this.warned = true;
            this.say(Lang.t("Open a container and hover the item to dupe. This only works where the server's item handling desyncs."));
        }
    }

    @Override
    public boolean holdsKey() {
        return this.needHold.get();
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Dupe] " + text), false);
        }
    }

    private boolean serverAllowed() {
        if (!Safety.isOn()) {
            return true;
        }
        String filter = this.server.get().trim().toLowerCase(Locale.ROOT);
        if (filter.isEmpty()) {
            return false;
        }
        ServerData data = MC.getCurrentServer();
        return data != null && data.ip != null && data.ip.toLowerCase(Locale.ROOT).contains(filter);
    }

    @Override
    public void onTick() {
        LocalPlayer me = MC.player;
        if (me == null || MC.gameMode == null) {
            return;
        }
        if (!(MC.screen instanceof AbstractContainerScreen<?> screen) || screen.getMenu() == me.inventoryMenu) {
            return;
        }
        if (!this.serverAllowed()) {
            if (Safety.isOn()) {
                this.say(Lang.t("Safeguards on: set the Server field to this server's address to allow it, or turn Safeguards off."));
                this.setActive(false);
            }
            return;
        }
        Slot hovered = ((ContainerScreenAccessor)screen).zenclient$hoveredSlot();
        if (hovered == null || !hovered.hasItem() || hovered.container == me.getInventory()) {
            return;
        }
        int id = screen.getMenu().containerId;
        int n = this.clicksPerTick.get().intValue();
        for (int i = 0; i < n; i++) {
            MC.gameMode.handleInventoryMouseClick(id, hovered.index, 0, ClickType.QUICK_MOVE, me);
            this.sent++;
        }
    }

    @Override
    public String info() {
        return this.sent == 0 ? "" : String.valueOf(this.sent);
    }
}
