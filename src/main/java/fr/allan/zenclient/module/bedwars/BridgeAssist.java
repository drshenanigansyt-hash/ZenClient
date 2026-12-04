package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.setting.Setting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;

/**
 * Safe Walk only while bridging: you stop at the edge like when sneaking, but only when you hold blocks and look down,
 * so normal walking and fighting feel untouched (see {@code mixin/PlayerMixin}).
 */
public class BridgeAssist extends BwModule {
    public static BridgeAssist instance;
    private final Setting.Number pitch = this.add(new Setting.Number("Look down", "How far down you must look (degrees) for it to work", 50.0, 20.0, 90.0));

    public BridgeAssist() {
        super("Bridge Assist", "You can't walk off the edge while holding blocks and looking down, so bridging is safe at full speed.");
        instance = this;
    }

    public static boolean holds(Player p) {
        BridgeAssist b = instance;
        return b != null && b.isActive() && p.onGround() && p.getMainHandItem().getItem() instanceof BlockItem && p.getXRot() >= b.pitch.get();
    }
}
