package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Walks up blocks without jumping, by raising your step height (vanilla: 0.6 blocks). Nothing hides it: the server sees
 * you rise a full block without a jump, so anticheats (Grim included) flag it.
 */
public class Step extends Module {
    private static final double VANILLA = 0.6;
    private final Setting.Number height = this.add(new Setting.Number("Height", "How high you can walk up without jumping, in blocks (vanilla 0.6)", 1.0, 0.6, 2.5));
    private final Setting.Bool notSneaking = this.add(new Setting.Bool("Not while sneaking", "Sneak to walk normally (handy at edges)", true));

    public Step() {
        super("Step", "Walk up full blocks without jumping. The server sees you rise without a jump, so anticheats flag it.", Category.MOVEMENT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null) {
            return;
        }
        AttributeInstance a = p.getAttribute(Attributes.STEP_HEIGHT);
        if (a != null) {
            double want = (Boolean)this.notSneaking.get() && p.isShiftKeyDown() ? VANILLA : this.height.get();
            if (a.getBaseValue() != want) {
                a.setBaseValue(want);
            }
        }
    }

    @Override
    public void onDisable() {
        LocalPlayer p = MC.player;
        AttributeInstance a = p == null ? null : p.getAttribute(Attributes.STEP_HEIGHT);
        if (a != null) {
            a.setBaseValue(VANILLA);
        }
    }
}
