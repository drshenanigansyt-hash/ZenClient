package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;

/** Keeps you sprinting while you walk forwards, with the same rules as holding the sprint key (food, not sneaking, not using an item). */
public class AutoSprint extends Module {
    private final Setting.Bool whileUsing = this.add(new Setting.Bool("Keep while eating", "Stay sprinting while you eat, drink or block (vanilla stops you)", false));

    public AutoSprint() {
        super("Auto Sprint", "Sprints for you whenever you walk forwards, so you never have to hold the sprint key.", Category.MOVEMENT);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.screen != null && !(MC.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
            return;
        }
        boolean food = p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly;
        if (p.input.hasForwardImpulse() && food && !p.isShiftKeyDown() && !p.horizontalCollision && (!p.isUsingItem() || (Boolean)this.whileUsing.get())) {
            p.setSprinting(true);
        }
    }
}
