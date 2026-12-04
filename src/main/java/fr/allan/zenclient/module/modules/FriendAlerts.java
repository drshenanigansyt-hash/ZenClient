package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Friends;
import fr.allan.zenclient.util.Lang;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Tells you (chat and a sound) when one of your friends (Friends module) joins or leaves the server, from the tab list. */
public class FriendAlerts extends Module {
    private final Setting.Bool leaves = this.add(new Setting.Bool("Leaves too", "Also tell when a friend leaves", true));
    private final Setting.Bool sound = this.add(new Setting.Bool("Sound", "", true));
    private Set<String> online;
    private long ticks;

    public FriendAlerts() {
        super("Friend Alerts", "A message and a sound when one of your friends joins or leaves the server.", Category.UTILITY);
    }

    @Override
    public void onDisable() {
        this.online = null;
    }

    @Override
    public void onTick() {
        if (MC.getConnection() == null || MC.player == null) {
            this.online = null;
            return;
        }
        if (++this.ticks % 20L != 0L) {
            return;
        }
        Set<String> now = new HashSet<>();
        for (PlayerInfo info : MC.getConnection().getOnlinePlayers()) {
            String name = info.getProfile().name();
            if (Friends.is(name)) {
                now.add(name);
            }
        }
        // the first look after joining only learns who is there
        if (this.online != null) {
            for (String n : now) {
                if (!this.online.contains(n)) {
                    this.tell(Lang.f("%s joined", n), true);
                }
            }
            if (this.leaves.get()) {
                for (String n : this.online) {
                    if (!now.contains(n)) {
                        this.tell(Lang.f("%s left", n), false);
                    }
                }
            }
        }
        this.online = now;
    }

    private void tell(String text, boolean joined) {
        MC.player.displayClientMessage(Component.literal("[Friends] " + text), false);
        if (this.sound.get()) {
            MC.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8F, joined ? 1.5F : 0.8F);
        }
    }
}
