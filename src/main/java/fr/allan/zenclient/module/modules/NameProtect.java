package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Streamer mode: every piece of text the game draws (chat, tab list, scoreboard, nametags, ZenClient's own HUD) shows
 * "Alias" where your account name would be; optionally your own coordinates (F3 screen, Info HUD, chat) show "???" and
 * the server address shows "server". Only your screen changes: the server and other players still see the real values,
 * and nothing is sent anywhere.
 */
public class NameProtect extends Module {
    private static NameProtect instance;
    private final Setting.Text alias = this.add(new Setting.Text("Alias", "Shown instead of your name", "You"));
    private final Setting.Text others = this.add(
        new Setting.Text("Also hide", "More names to hide (friends on stream), comma separated; they show as \"Player\"", "")
    );
    private final Setting.Bool hideCoords = this.add(
        new Setting.Bool("Hide coordinates", "Your own position shows as ??? (F3 screen, Info HUD, chat lines that contain your coordinates)", false)
    );
    private final Setting.Bool hideServer = this.add(
        new Setting.Bool("Hide server address", "The address of the server you are on shows as \"server\" everywhere it is drawn", false)
    );
    private String cachedOthers = null;
    private String[] otherNames = new String[0];

    // replacement rules, rebuilt only when one of their inputs changes
    private String[] from = new String[0];
    private String[] to = new String[0];
    private boolean[] bounded = new boolean[0]; // coordinate rules: must not touch a longer number
    private String keySelf, keyAlias, keyOthers, keyServer;
    private boolean keyCoords;
    private int keyX, keyY, keyZ;

    public NameProtect() {
        super("NameProtect", "Streamer mode: hides your name (and others you list), optionally your coordinates and the server address, everywhere on your screen. Good for recording.", Category.RENDER);
        instance = this;
    }

    @Override
    public boolean showInList() {
        return false; // the module list would show the module name, not your name, but keep the screen clean anyway
    }

    private static String self() {
        return MC.getUser() == null ? null : MC.getUser().getName();
    }

    private String[] others() {
        String raw = this.others.get();
        if (!raw.equals(this.cachedOthers)) {
            this.cachedOthers = raw;
            List<String> names = new ArrayList<>();
            for (String part : raw.split(",")) {
                if (part.trim().length() >= 3) {
                    names.add(part.trim());
                }
            }
            this.otherNames = names.toArray(new String[0]);
        }
        return this.otherNames;
    }

    /** True when the module is on and "Hide coordinates" is set (for HUD code that knows exactly what it draws). */
    public static boolean hideCoords() {
        return instance != null && instance.isActive() && instance.hideCoords.get();
    }

    private static boolean same(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    /** Rebuilds the rule list when the name, alias, list, position or server changed. */
    private void refresh() {
        String self = self();
        String alias = this.alias.get();
        String others = this.others.get();
        boolean coords = this.hideCoords.get() && MC.player != null;
        int x = coords ? MC.player.getBlockX() : 0;
        int y = coords ? MC.player.getBlockY() : 0;
        int z = coords ? MC.player.getBlockZ() : 0;
        String server = this.hideServer.get() && MC.getCurrentServer() != null ? MC.getCurrentServer().ip : null;
        if (same(self, this.keySelf) && same(alias, this.keyAlias) && same(others, this.keyOthers) && same(server, this.keyServer)
            && coords == this.keyCoords && x == this.keyX && y == this.keyY && z == this.keyZ) {
            return;
        }
        this.keySelf = self;
        this.keyAlias = alias;
        this.keyOthers = others;
        this.keyServer = server;
        this.keyCoords = coords;
        this.keyX = x;
        this.keyY = y;
        this.keyZ = z;
        List<String> f = new ArrayList<>();
        List<String> t = new ArrayList<>();
        List<Boolean> b = new ArrayList<>();
        if (self != null && !self.isEmpty()) {
            f.add(self);
            t.add(alias);
            b.add(false);
        }
        for (String other : this.others()) {
            f.add(other);
            t.add("Player");
            b.add(false);
        }
        if (server != null && server.length() >= 3) {
            f.add(server);
            t.add("server");
            b.add(false);
            int colon = server.lastIndexOf(':');
            if (colon >= 3) { // the host without its port
                f.add(server.substring(0, colon));
                t.add("server");
                b.add(false);
            }
        }
        if (coords) {
            String[] seps = {" ", ", ", ",", " / ", "/"};
            for (String sep : seps) {
                f.add(x + sep + y + sep + z);
                t.add("???");
                b.add(true);
            }
        }
        this.from = f.toArray(new String[0]);
        this.to = t.toArray(new String[0]);
        this.bounded = new boolean[b.size()];
        for (int i = 0; i < this.bounded.length; i++) {
            this.bounded[i] = b.get(i);
        }
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                return true;
            }
        }
        return false;
    }

    private static boolean numberChar(char c) {
        return (c >= '0' && c <= '9') || c == '-' || c == '.';
    }

    /** The rule that matches at index i of text, or -1. */
    private int matchAt(String text, int i, boolean digits) {
        for (int r = 0; r < this.from.length; r++) {
            if (this.bounded[r] && !digits) {
                continue;
            }
            if (text.startsWith(this.from[r], i)) {
                if (this.bounded[r]) {
                    int end = i + this.from[r].length();
                    if ((i > 0 && numberChar(text.charAt(i - 1))) || (end < text.length() && numberChar(text.charAt(end)))) {
                        continue;
                    }
                }
                return r;
            }
        }
        return -1;
    }

    private boolean anyHit(String text, boolean digits) {
        for (int i = 0; i < text.length(); i++) {
            if (matchAt(text, i, digits) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Plain strings (drawString with a String, width of a String). */
    public static String filter(String text) {
        NameProtect np = instance;
        if (np == null || text == null || text.isEmpty() || !np.isActive()) {
            return text;
        }
        np.refresh();
        if (np.from.length == 0) {
            return text;
        }
        boolean digits = hasDigit(text);
        if (!np.anyHit(text, digits)) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            int r = np.matchAt(text, i, digits);
            if (r >= 0) {
                out.append(np.to[r]);
                i += np.from[r].length();
            } else {
                out.append(text.charAt(i++));
            }
        }
        return out.toString();
    }

    /** Styled text (chat lines, tab list, nametags): rebuilt only when it holds something to hide. */
    public static FormattedCharSequence filter(FormattedCharSequence seq) {
        NameProtect np = instance;
        if (np == null || seq == null || !np.isActive()) {
            return seq;
        }
        np.refresh();
        if (np.from.length == 0) {
            return seq;
        }
        StringBuilder plain = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        seq.accept((index, style, codePoint) -> {
            int before = plain.length();
            plain.appendCodePoint(codePoint);
            for (int i = before; i < plain.length(); i++) {
                styles.add(style);
            }
            return true;
        });
        String text = plain.toString();
        boolean digits = hasDigit(text);
        if (!np.anyHit(text, digits)) {
            return seq;
        }
        // replace each match, keeping the style of its first letter
        StringBuilder outText = new StringBuilder();
        List<Style> outStyles = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            int r = np.matchAt(text, i, digits);
            if (r >= 0) {
                String with = np.to[r];
                Style s = styles.get(i);
                outText.append(with);
                for (int k = 0; k < with.length(); k++) {
                    outStyles.add(s);
                }
                i += np.from[r].length();
            } else {
                outText.append(text.charAt(i));
                outStyles.add(styles.get(i));
                i++;
            }
        }
        String result = outText.toString();
        return sink -> {
            int index = 0;
            for (int k = 0; k < result.length(); ) {
                int cp = result.codePointAt(k);
                if (!sink.accept(index++, outStyles.get(k), cp)) {
                    return false;
                }
                k += Character.charCount(cp);
            }
            return true;
        };
    }

    // ---- F3 screen ----

    private static final String[] POSITION_LINES = {"XYZ:", "Block:", "Chunk:", "Targeted Block:", "Targeted Fluid:"};

    private static String maskLine(String line) {
        if (line != null) {
            // "Targeted Block:" / "Targeted Fluid:" come with a formatting code in front (underlined): compare without it
            String plain = net.minecraft.ChatFormatting.stripFormatting(line);
            for (String prefix : POSITION_LINES) {
                if (plain != null && plain.startsWith(prefix)) {
                    int at = line.indexOf(prefix);
                    return line.substring(0, Math.max(0, at)) + prefix + " ???";
                }
            }
        }
        return line;
    }

    /** Wraps the F3 line collector so the position lines come out as "XYZ: ???" (used by DebugCoordsMixin). */
    public static DebugScreenDisplayer wrapDebug(DebugScreenDisplayer real) {
        if (real == null || !hideCoords()) {
            return real;
        }
        return new DebugScreenDisplayer() {
            @Override
            public void addPriorityLine(String line) {
                real.addPriorityLine(maskLine(line));
            }

            @Override
            public void addLine(String line) {
                real.addLine(maskLine(line));
            }

            @Override
            public void addToGroup(Identifier group, Collection<String> lines) {
                List<String> out = new ArrayList<>(lines.size());
                for (String l : lines) {
                    out.add(maskLine(l));
                }
                real.addToGroup(group, out);
            }

            @Override
            public void addToGroup(Identifier group, String line) {
                real.addToGroup(group, maskLine(line));
            }
        };
    }
}
