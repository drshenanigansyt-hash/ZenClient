package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Reads incoming chat and game messages for coordinates ("100 64 -200", "x: 100 y: 64 z: -200", "base at 100 -200") and
 * prints a client-only line right after with a clickable [Add waypoint]. Never changes or cancels the message itself.
 */
public class ChatWaypoints extends Module {
    private static final String PREFIX = "[ZenClient] ";
    private static final Pattern LABELLED = Pattern.compile(
        "(?<![A-Za-z])x\\s*[:=]?\\s*(-?\\d{1,8})(?:\\.\\d+)?[\\s,;/]+y\\s*[:=]?\\s*(-?\\d{1,4})(?:\\.\\d+)?[\\s,;/]+z\\s*[:=]?\\s*(-?\\d{1,8})(?:\\.\\d+)?(?![\\w.])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern LABELLED_XZ = Pattern.compile(
        "(?<![A-Za-z])x\\s*[:=]?\\s*(-?\\d{1,8})(?:\\.\\d+)?[\\s,;/]+z\\s*[:=]?\\s*(-?\\d{1,8})(?:\\.\\d+)?(?![\\w.])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern TRIPLE = Pattern.compile(
        "(?<![\\w.:\\-])(-?\\d{1,8})(?:\\s*,\\s*|\\s+)(-?\\d{1,3})(?:\\s*,\\s*|\\s+)(-?\\d{1,8})(?![\\w.:\\-]|,\\s*\\d)");
    private static final Pattern PAIR = Pattern.compile(
        "(?<![\\w.:\\-])(-?\\d{2,8})(?:\\s*,\\s*|\\s+)(-?\\d{2,8})(?![\\w.:\\-]|,\\s*\\d)");
    private static final Pattern CONTEXT = Pattern.compile(
        "\\b(at|coords?|coordinates|base|located|location|loc|xz|spawn|home|stash|portal|farm|shop|meet|tp|go to|near)\\b",
        Pattern.CASE_INSENSITIVE);

    private final Setting.Bool yless = this.add(new Setting.Bool("Also y-less coordinates", "Also catch \"100 -200\" (x z) when the message has a word like at, coords or base; the waypoint then uses your current height", true));
    private final ArrayDeque<Component> pending = new ArrayDeque<>();

    public ChatWaypoints() {
        super("Chat Waypoints", "Spots coordinates in chat and adds a clickable [Add waypoint] line after the message.", Category.UTILITY);
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                this.scan(message.getString());
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            if (sender != null && MC.player != null && sender.id().equals(MC.player.getUUID())) {
                return;
            }
            this.scan(message.getString());
        });
    }

    private void scan(String text) {
        if (!this.isActive() || MC.player == null || text == null || text.startsWith(PREFIX) || this.pending.size() > 4) {
            return;
        }
        Matcher m = LABELLED.matcher(text);
        if (m.find()) {
            this.queue(parse(m.group(1)), parse(m.group(2)), parse(m.group(3)), false);
            return;
        }
        m = TRIPLE.matcher(text);
        while (m.find()) {
            int x = parse(m.group(1));
            int y = parse(m.group(2));
            int z = parse(m.group(3));
            if (y >= -64 && y <= 400 && Math.max(Math.abs(x), Math.abs(z)) >= 16) {
                this.queue(x, y, z, false);
                return;
            }
        }
        if (!this.yless.get()) {
            return;
        }
        m = LABELLED_XZ.matcher(text);
        if (m.find()) {
            this.queue(parse(m.group(1)), Integer.MIN_VALUE, parse(m.group(2)), true);
            return;
        }
        if (CONTEXT.matcher(text).find()) {
            m = PAIR.matcher(text);
            if (m.find()) {
                this.queue(parse(m.group(1)), Integer.MIN_VALUE, parse(m.group(2)), true);
            }
        }
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void queue(int x, int y, int z, boolean noY) {
        int useY = noY ? MC.player.blockPosition().getY() : y;
        String shown = x + " " + (noY ? "~" : String.valueOf(y)) + " " + z;
        MutableComponent button = Component.literal("[" + Lang.t("Add waypoint") + "]").setStyle(Style.EMPTY
            .withColor(ChatFormatting.GREEN)
            .withClickEvent(new ClickEvent.RunCommand("/zen waypoint at " + x + " " + useY + " " + z))
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(Lang.t("Save this spot as a waypoint")))));
        this.pending.add(Component.literal(PREFIX + shown + " ").withStyle(ChatFormatting.GRAY).append(button));
    }

    @Override
    public void onTick() {
        if (MC.player == null) {
            this.pending.clear();
            return;
        }
        Component c;
        while ((c = this.pending.poll()) != null) {
            MC.player.displayClientMessage(c, false); // next tick, so it lands after the message it came from
        }
    }

    /** Called by /zen waypoint at x y z [name]. */
    public static void add(int x, int y, int z, String name) {
        if (Modules.waypoints != null && MC.player != null && MC.level != null) {
            Modules.waypoints.addAt(name == null ? "" : name.trim(), x, y, z);
        }
    }

    @Override
    public String info() {
        return "";
    }
}
