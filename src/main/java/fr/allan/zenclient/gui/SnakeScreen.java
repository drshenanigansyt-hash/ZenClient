package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.ZenSounds;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public class SnakeScreen extends Screen {
    private static final int COLS = 28;
    private static final int ROWS = 18;
    private static final int CELL = 8;
    private final Screen parent;
    private final Random random = new Random();
    private final Deque<int[]> body = new ArrayDeque<>();
    private int dx = 1;
    private int dy;
    private int nextDx = 1;
    private int nextDy;
    private int[] food;
    private int score;
    private boolean over;
    private long lastStep;
    private long ateAt;

    public SnakeScreen(Screen parent) {
        super(Component.literal("Snake"));
        this.parent = parent;
        this.restart();
    }

    private void restart() {
        this.body.clear();

        for (int i = 0; i < 4; i++) {
            this.body.addFirst(new int[]{6 + i, 9});
        }

        this.dx = 1;
        this.dy = 0;
        this.nextDx = 1;
        this.nextDy = 0;
        this.score = 0;
        this.over = false;
        this.placeFood();
    }

    private void placeFood() {
        while (true) {
            int[] f = new int[]{this.random.nextInt(28), this.random.nextInt(18)};
            if (this.body.stream().noneMatch(c -> c[0] == f[0] && c[1] == f[1])) {
                this.food = f;
                return;
            }
        }
    }

    private long stepMs() {
        return Math.max(55L, 140L - this.score * 4L);
    }

    private void step() {
        this.dx = this.nextDx;
        this.dy = this.nextDy;
        int[] head = this.body.peekFirst();
        int[] next = new int[]{head[0] + this.dx, head[1] + this.dy};
        boolean hitsWall = next[0] < 0 || next[1] < 0 || next[0] >= 28 || next[1] >= 18;
        boolean hitsSelf = this.body.stream().anyMatch(c -> c[0] == next[0] && c[1] == next[1]);
        if (!hitsWall && !hitsSelf) {
            this.body.addFirst(next);
            if (next[0] == this.food[0] && next[1] == this.food[1]) {
                this.score++;
                this.ateAt = System.currentTimeMillis();
                ZenSounds.play(ZenSounds.CLICK, 0.6F);
                if (this.score >= 20) {
                    Achievements.unlock(Achievements.SNAKE);
                }

                this.placeFood();
            } else {
                this.body.pollLast();
            }
        } else {
            this.over = true;
            ZenSounds.play(ZenSounds.TOGGLE_OFF, 0.6F);
            if (this.score > Config.snakeBest) {
                Config.snakeBest = this.score;
                Config.save();
            }
        }
    }

    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        long now = System.currentTimeMillis();
        if (!this.over && now - this.lastStep >= this.stepMs()) {
            this.lastStep = now;
            this.step();
        }

        Theme t = ThemeManager.current();
        int w = 224;
        int h = 144;
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2 + 8;
        g.fill(0, 0, this.width, this.height, -536542199);
        Draw.glow(g, x - 2, y - 2, x + w + 2, y + h + 2, t.accent, 4, 0.6F);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, t.accent | 0xFF000000);
        g.fill(x, y, x + w, y + h, -16053996);

        for (int c = 1; c < 28; c++) {
            g.fill(x + c * 8, y, x + c * 8 + 1, y + h, 285212671);
        }

        for (int r = 1; r < 18; r++) {
            g.fill(x, y + r * 8, x + w, y + r * 8 + 1, 285212671);
        }

        float pulse = 0.6F + 0.4F * (float)Math.sin(now / 120.0);
        int fx = x + this.food[0] * 8;
        int fy = y + this.food[1] * 8;
        g.fill(fx + 1, fy + 1, fx + 8 - 1, fy + 8 - 1, Draw.fade(t.accent2 | 0xFF000000, pulse));
        int i = 0;
        int n = this.body.size();

        for (int[] c : this.body) {
            int color = Draw.lerp(t.accent2 | 0xFF000000, t.accent | 0xFF000000, (float)i / Math.max(1, n - 1));
            if (now - this.ateAt < 200L) {
                color = Draw.lerp(color, -1, 1.0F - (float)(now - this.ateAt) / 200.0F);
            }

            g.fill(x + c[0] * 8 + 1, y + c[1] * 8 + 1, x + c[0] * 8 + 8 - 1, y + c[1] * 8 + 8 - 1, color);
            i++;
        }

        PixelFont.draw(g, "SNAKE", x, y - 20, 2, new int[]{t.accent | 0xFF000000}, Integer.MAX_VALUE);
        String scoreText = Lang.f("Score %d   Best %d", new Object[]{this.score, Math.max(this.score, Config.snakeBest)});
        g.drawString(this.font, scoreText, x + w - this.font.width(scoreText), y - 14, t.headerText);
        if (this.over) {
            g.fill(x, y + h / 2 - 16, x + w, y + h / 2 + 16, -805306368);
            g.drawCenteredString(this.font, Lang.t("GAME OVER"), x + w / 2, y + h / 2 - 11, -41892);
            g.drawCenteredString(this.font, Lang.t("Space to play again, Esc to leave"), x + w / 2, y + h / 2 + 2, t.text);
        }
    }

    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
    }

    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == 32 && this.over) {
            this.restart();
            return true;
        } else {
            if ((key == 265 || key == 87 || key == 90) && this.dy == 0) {
                this.nextDx = 0;
                this.nextDy = -1;
            } else if ((key == 264 || key == 83) && this.dy == 0) {
                this.nextDx = 0;
                this.nextDy = 1;
            } else if ((key == 263 || key == 65 || key == 81) && this.dx == 0) {
                this.nextDx = -1;
                this.nextDy = 0;
            } else {
                if (key != 262 && key != 68 || this.dx != 0) {
                    return super.keyPressed(event);
                }

                this.nextDx = 1;
                this.nextDy = 0;
            }

            return true;
        }
    }

    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}
