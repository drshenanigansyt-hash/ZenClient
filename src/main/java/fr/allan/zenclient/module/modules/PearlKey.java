package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;

/**
 * Pearl key: one key throws an ender pearl from your hotbar where you are looking, and puts your hotbar slot back the same
 * tick. Started from its key in Controls or /zen pearl.
 */
public class PearlKey extends Module {
    private static PearlKey instance;
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held after the throw", true));

    public PearlKey() {
        super("Pearl Key", "Throws an ender pearl from your hotbar where you look, from one key, and swaps back (pearl tech).", Category.COMBAT);
        this.restoreOnLoad = false;
        instance = this;
    }

    public static PearlKey get() {
        return instance;
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Pearl Key] " + Lang.t(text)), true);
        }
    }

    /** Throws one pearl. Returns false (and says why when {@code tell}) when it cannot. */
    public boolean start(boolean tell) {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || p.isUsingItem()) {
            return false;
        }
        int slot = CombatUtil.hotbar(s -> s.is(Items.ENDER_PEARL));
        if (slot < 0) {
            if (tell) {
                this.say("No ender pearl in your hotbar");
            }
            return false;
        }
        if (p.getCooldowns().isOnCooldown(p.getInventory().getItem(slot))) {
            if (tell) {
                this.say("The pearl is still on cooldown");
            }
            return false;
        }
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(slot);
        boolean ok = MC.gameMode.useItem(p, InteractionHand.MAIN_HAND).consumesAction();
        if (ok) {
            p.swing(InteractionHand.MAIN_HAND);
            CombatUtil.acted();
        }
        if (this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
        return ok;
    }
}
