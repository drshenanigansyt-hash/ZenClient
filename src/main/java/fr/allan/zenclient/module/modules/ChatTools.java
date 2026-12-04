package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Chat helpers: a time in front of each message, hiding messages with words you don't want, and a sound (plus a gold
 * mark) when a message mentions your name or one of your highlight words.
 */
public class ChatTools extends Module {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final Setting.Bool timestamps = this.add(new Setting.Bool("Timestamps", "Show the time in front of each message", true));
    private final Setting.Text hide = this.add(new Setting.Text("Hide words", "Hide messages containing any of these words, comma separated (e.g. vote, discord.gg)", ""));
    private final Setting.Text words = this.add(new Setting.Text("Highlight words", "Besides your name, words that make a sound and mark the message, comma separated", ""));
    private final Setting.Bool mentionSound = this.add(new Setting.Bool("Mention sound", "Play a sound when a message mentions you", true));

    public ChatTools() {
        super("Chat Tools", "Timestamps on chat messages, hide messages with words you choose, and a sound when someone mentions you.", Category.UTILITY);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !this.hidden(message));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !this.hidden(message));
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : this.decorate(message));
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> this.mention(message));
    }

    private static List<String> list(String text) {
        List<String> out = new ArrayList<>();
        for (String w : text.split(",")) {
            String t = w.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    private boolean hidden(Component message) {
        if (!this.isActive()) {
            return false;
        }
        String text = message.getString().toLowerCase(Locale.ROOT);
        for (String w : list(this.hide.get())) {
            if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private boolean mentions(Component message) {
        String text = message.getString().toLowerCase(Locale.ROOT);
        List<String> all = list(this.words.get());
        if (MC.player != null) {
            all.add(MC.player.getName().getString().toLowerCase(Locale.ROOT));
        }
        for (String w : all) {
            if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private void mention(Component message) {
        if (this.isActive() && this.mentionSound.get() && MC.player != null && this.mentions(message)) {
            MC.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.6F);
        }
    }

    /** Server messages (most chat on plugin servers): time in front, gold mark and sound on a mention. */
    private Component decorate(Component message) {
        if (!this.isActive()) {
            return message;
        }
        boolean mentioned = this.mentions(message);
        if (mentioned) {
            this.mention(message);
        }
        if (!this.timestamps.get() && !mentioned) {
            return message;
        }
        var out = Component.empty();
        if (this.timestamps.get()) {
            out.append(Component.literal("[" + LocalTime.now().format(TIME) + "] ").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (mentioned) {
            out.append(Component.literal("» ").withStyle(ChatFormatting.GOLD));
        }
        return out.append(message);
    }
}
