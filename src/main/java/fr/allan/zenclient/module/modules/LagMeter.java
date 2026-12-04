package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class LagMeter extends Module {
    private static final int SAMPLES = 5;
    private final Setting.Number warnBelow = this.add(
        new Setting.Number("Warn below", "Warn once when the server runs slower than this many ticks per second", 15.0, 5.0, 19.5)
    );
    private final Setting.Bool freezeWarning = this.add(
        new Setting.Bool("Freeze warning", "Show at the top of the screen when the server has not answered for a while", true)
    );
    private final double[] samples = new double[5];
    private int count;
    private int next;
    private long lastGameTime = -1L;
    private long lastMessage;
    private boolean warned;

    public LagMeter() {
        super("Lag Meter", "Works out how fast the server runs (TPS, shown in Info HUD) and warns you when it lags.", Category.HUD);
    }

    @Override
    public void onReload() {
        this.count = 0;
        this.next = 0;
        this.lastGameTime = -1L;
        this.warned = false;
    }

    public void onTimeUpdate(long gameTime) {
        long now = System.nanoTime();
        if (this.lastGameTime >= 0L && gameTime > this.lastGameTime) {
            double seconds = (now - this.lastMessage) / 1.0E9;
            if (seconds > 0.05) {
                this.samples[this.next] = Math.min(20.0, (gameTime - this.lastGameTime) / seconds);
                this.next = (this.next + 1) % 5;
                this.count = Math.min(this.count + 1, 5);
            }
        }

        this.lastGameTime = gameTime;
        this.lastMessage = now;
    }

    public double tps() {
        if (this.count == 0) {
            return 20.0;
        }

        double sum = 0.0;

        for (int i = 0; i < this.count; i++) {
            sum += this.samples[i];
        }

        return sum / this.count;
    }

    public double silentFor() {
        return this.lastGameTime < 0L ? 0.0 : (System.nanoTime() - this.lastMessage) / 1.0E9;
    }

    public static int color(double tps) {
        return tps >= 18.0 ? -10682502 : (tps >= 12.0 ? -11684 : -41892);
    }

    @Override
    public void onTick() {
        if (this.count >= 3) {
            double tps = this.tps();
            if (tps < (Double)this.warnBelow.get() && !this.warned) {
                this.warned = true;
                if (Modules.notifications != null) {
                    Modules.notifications.push(this.name, Lang.f("The server is lagging: %.1f TPS", tps), color(tps));
                }
            } else if (tps > (Double)this.warnBelow.get() + 1.0) {
                this.warned = false;
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.freezeWarning.get() && MC.level != null && !MC.isPaused() && !MC.options.hideGui) {
            double silent = this.silentFor();
            if (!(silent < 2.5)) {
                Component text = HudText.of(Lang.f("Server not responding: %.1f s", silent));
                int w = MC.font.width(text);
                int x = (g.guiWidth() - w) / 2;
                HudLayout.push(g, "Lag Meter", x - 6, 46, w + 12, 14);
                g.fill(x - 6, 46, x + w + 6, 60, -1070594040);
                g.fill(x - 6, 59, x + w + 6, 60, -41892);
                g.drawString(MC.font, text, x, 49, -36752);
                HudLayout.pop(g);
            }
        }
    }
}
