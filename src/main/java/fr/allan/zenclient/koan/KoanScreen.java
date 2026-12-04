package fr.allan.zenclient.koan;

import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** The question box: type, Enter to ask, Esc to close. The last questions and answers show above it. */
public class KoanScreen extends Screen {
    private EditBox box;

    public KoanScreen() {
        super(Component.literal("Koan"));
    }

    @Override
    protected void init() {
        int w = Math.min(360, this.width - 40);
        this.box = new EditBox(this.font, (this.width - w) / 2, this.height - 60, w, 20, Component.literal(""));
        this.box.setMaxLength(300);
        this.box.setHint(Component.literal(Lang.f("Ask %s anything...", Modules.koan.assistantName())));
        this.addRenderableWidget(this.box);
        this.setInitialFocus(this.box);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 257 || event.key() == 335) {
            String q = this.box.getValue();
            this.onClose();
            Modules.koan.ask(q);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        int acc = ThemeManager.current().accent | 0xFF000000;
        int w = Math.min(360, this.width - 40);
        int x = (this.width - w) / 2;
        g.drawString(this.font, Modules.koan.statusText(), x, this.height - 74, Modules.koan.online() ? 0xFF8FE3A8 : 0xFFFF9F8A, false);
        // the conversation so far, newest at the bottom
        List<String> h = Modules.koan.history();
        int y = this.height - 84;
        for (int i = h.size() - 1; i >= 0 && y > 40; i--) {
            boolean answer = i % 2 == 1;
            List<FormattedCharSequence> lines = this.font.split(Component.literal((answer ? Modules.koan.assistantName() + ": " : Lang.t("You") + ": ") + h.get(i)), w);
            y -= lines.size() * 10 + 4;
            int ly = y;
            for (FormattedCharSequence s : lines) {
                g.drawString(this.font, s, x, ly, answer ? acc : 0xFFDDE2F5, false);
                ly += 10;
            }
        }
    }
}
