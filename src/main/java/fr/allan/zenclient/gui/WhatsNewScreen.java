package fr.allan.zenclient.gui;

import fr.allan.zenclient.util.Lang;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public class WhatsNewScreen extends Screen {
    private static final int WIDTH = 330;
    private final Screen parent;
    private final List<WhatsNewScreen.Version> versions;
    private int scroll;

    public WhatsNewScreen(Screen parent) {
        super(Component.literal("What's new"));
        this.parent = parent;
        this.versions = read();
    }

    public static List<WhatsNewScreen.Version> read() {
        Lang.Language var10000 = Lang.current();
        String file = "/assets/zenclient/changelog_" + (var10000 == Lang.Language.FRENCH ? "fr" : "en") + ".txt";
        List<WhatsNewScreen.Version> versions = new ArrayList<>();

        try (InputStream in = WhatsNewScreen.class.getResourceAsStream(file)) {
            if (in == null) {
                Object var10 = versions;
                return (List<WhatsNewScreen.Version>)var10;
            }

            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String name = null;
            List<String> changes = new ArrayList<>();

            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.startsWith("# ")) {
                    if (name != null) {
                        versions.add(new WhatsNewScreen.Version(name, changes));
                    }

                    name = line.substring(2).trim();
                    changes = new ArrayList<>();
                } else if (line.startsWith("- ") && name != null) {
                    changes.add(line.substring(2).trim());
                }
            }

            if (name != null) {
                versions.add(new WhatsNewScreen.Version(name, changes));
            }

            return versions;
        } catch (IOException var9) {
            versions.clear();
            return versions;
        }
    }

    public static String newest() {
        List<WhatsNewScreen.Version> versions = read();
        return versions.isEmpty() ? "" : versions.getFirst().name();
    }

    private int windowHeight() {
        return Math.min(260, this.height - 16);
    }

    private int left() {
        return (this.width - 330) / 2;
    }

    private int top() {
        return (this.height - this.windowHeight()) / 2;
    }

    private List<Object[]> layout() {
        List<Object[]> lines = new ArrayList<>();

        for (int v = 0; v < this.versions.size(); v++) {
            WhatsNewScreen.Version version = this.versions.get(v);
            lines.add(new Object[]{version.name(), v == 0});

            for (String change : version.changes()) {
                boolean first = true;

                for (FormattedCharSequence part : this.font.split(Component.literal(change), 296)) {
                    lines.add(new Object[]{part, v == 0, first});
                    first = false;
                }
            }

            lines.add(new Object[]{"", false});
        }

        return lines;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        int y = this.top();
        int h = this.windowHeight();
        Draw.window(g, this.font, t, x, y, 330, h, Lang.t("WHAT'S NEW"));
        List<Object[]> lines = this.layout();
        int listTop = y + 24;
        int rows = (h - 42) / 11;
        this.scroll = Math.max(0, Math.min(Math.max(0, lines.size() - rows), this.scroll));

        for (int i = 0; i < rows && i + this.scroll < lines.size(); i++) {
            Object[] line = lines.get(i + this.scroll);
            boolean newest = (Boolean)line[1];
            int ly = listTop + i * 11;
            if (line[0] instanceof String title) {
                if (!title.isEmpty()) {
                    g.drawString(this.font, title, x + 10, ly, newest ? t.accent2 | 0xFF000000 : t.accent | 0xFF000000);
                }
            } else {
                if ((Boolean)line[2]) {
                    g.fill(x + 14, ly + 3, x + 16, ly + 5, newest ? t.accent | 0xFF000000 : t.textDim | 0xFF000000);
                }

                g.drawString(this.font, (FormattedCharSequence)line[0], x + 22, ly, newest ? t.text | 0xFF000000 : t.textDim | 0xFF000000);
            }
        }

        String hint = Lang.t("Scroll for older versions. Click or Esc to close");
        g.drawString(this.font, hint, x + 10, y + h - 13, t.textDim | 0xFF000000);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        this.scroll = this.scroll - (int)Math.signum(vertical) * 2;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.onClose();
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    public record Version(String name, List<String> changes) {
    }
}
