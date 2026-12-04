package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.network.chat.Component;

/** Holds the friend list (see util/Friends): friends are never targeted by the combat modules, green in Player ESP, ignored by Base Alarm. */
public class Friends extends Module {
    private final Setting.Text names = this.add(
        new Setting.Text("Names", "Your friends' names, comma separated (or use /friend add <name> in chat)", "")
    );

    public Friends() {
        super(
            "Friends",
            "Friends are never targeted by Aim Assist, Trigger Bot, Crystal Aura, Anchor Aura or Auto Mace, show green in Player ESP and don't set off Base Alarm. /friend add, remove, list.",
            Category.UTILITY
        );
    }

    public String namesText() {
        return this.names.get();
    }

    public void setNames(String text) {
        this.names.set(text);
        fr.allan.zenclient.config.Config.save();
    }

    public void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Friends] " + text), false);
        }
    }

    @Override
    public String info() {
        return String.valueOf(fr.allan.zenclient.util.Friends.names().size());
    }
}
