package fr.allan.zenclient.gui;

import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** 2048: slide the tiles with the arrow keys (or WASD / ZQSD), equal tiles merge; reach 2048. */
public class Game2048Screen extends Screen {
    private static final int N = 4;
    private static final int TILE = 34;
    private static final int GAP = 4;
    private static int best;
    private final Screen parent;
    private final Random random = new Random();
    private final int[][] grid = new int[N][N];
    private int score;
    private boolean over;
    private boolean won;

    public Game2048Screen(Screen parent) {
        super(Component.literal("2048"));
        this.parent = parent;
        this.restart();
    }

    private void restart() {
        for (int[] row : this.grid) {
            java.util.Arrays.fill(row, 0);
        }
        this.score = 0;
        this.over = false;
        this.won = false;
        this.spawn();
        this.spawn();
    }

    private void spawn() {
        List<int[]> empty = new ArrayList<>();
        for (int r = 0; r < N; r++) {
            for (int c = 0; c < N; c++) {
                if (this.grid[r][c] == 0) {
                    empty.add(new int[]{r, c});
                }
            }
        }
        if (!empty.isEmpty()) {
            int[] p = empty.get(this.random.nextInt(empty.size()));
            this.grid[p[0]][p[1]] = this.random.nextInt(10) == 0 ? 4 : 2;
        }
    }

    /** Slides one line towards index 0, merging pairs once; true if anything moved. */
    private boolean slide(int[] line) {
        int[] out = new int[N];
        int k = 0;
        int last = 0;
        for (int v : line) {
            if (v == 0) {
                continue;
            }
            if (last == v) {
                out[k - 1] = v * 2;
                this.score += v * 2;
                if (v * 2 == 2048) {
                    this.won = true;
                }
                last = 0;
            } else {
                out[k++] = v;
                last = v;
            }
        }
        boolean moved = !java.util.Arrays.equals(out, line);
        System.arraycopy(out, 0, line, 0, N);
        return moved;
    }

    /** dir: 0 left, 1 right, 2 up, 3 down. */
    private void move(int dir) {
        boolean moved = false;
        for (int i = 0; i < N; i++) {
            int[] line = new int[N];
            for (int j = 0; j < N; j++) {
                int jj = dir == 1 || dir == 3 ? N - 1 - j : j;
                line[j] = dir < 2 ? this.grid[i][jj] : this.grid[jj][i];
            }
            moved |= this.slide(line);
            for (int j = 0; j < N; j++) {
                int jj = dir == 1 || dir == 3 ? N - 1 - j : j;
                if (dir < 2) {
                    this.grid[i][jj] = line[j];
                } else {
                    this.grid[jj][i] = line[j];
                }
            }
        }
        if (moved) {
            this.spawn();
        }
        best = Math.max(best, this.score);
        this.over = !this.canMove();
    }

    private boolean canMove() {
        for (int r = 0; r < N; r++) {
            for (int c = 0; c < N; c++) {
                if (this.grid[r][c] == 0 || c + 1 < N && this.grid[r][c] == this.grid[r][c + 1] || r + 1 < N && this.grid[r][c] == this.grid[r + 1][c]) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int colour(int v) {
        int level = Integer.numberOfTrailingZeros(Math.max(2, v));
        // from cool purple to hot gold as tiles grow
        int[] colours = {0xFF2A2A40, 0xFF3B2FA6, 0xFF4B3FC0, 0xFF6A4DE0, 0xFF8A5CF0, 0xFFB05CE0, 0xFFD05CB0, 0xFFE0607A, 0xFFF07A50, 0xFFF0A040, 0xFFF0C840, 0xFFFFE070};
        return colours[Math.min(colours.length - 1, level)];
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        int size = N * TILE + (N + 1) * GAP;
        int x = (this.width - size) / 2;
        int y = (this.height - size) / 2 + 10;
        g.fill(0, 0, this.width, this.height, 0xE0080812);
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, t.accent | 0xFF000000);
        g.fill(x, y, x + size, y + size, 0xFF141420);
        for (int r = 0; r < N; r++) {
            for (int c = 0; c < N; c++) {
                int tx = x + GAP + c * (TILE + GAP);
                int ty = y + GAP + r * (TILE + GAP);
                int v = this.grid[r][c];
                g.fill(tx, ty, tx + TILE, ty + TILE, v == 0 ? 0xFF1E1E2E : colour(v));
                if (v != 0) {
                    String s = String.valueOf(v);
                    g.drawCenteredString(this.font, s, tx + TILE / 2, ty + TILE / 2 - 4, 0xFFFFFFFF);
                }
            }
        }
        PixelFont.draw(g, "2048", x, y - 22, 2, new int[]{t.accent | 0xFF000000}, Integer.MAX_VALUE);
        String scoreText = Lang.f("Score %d   Best %d", this.score, best);
        g.drawString(this.font, scoreText, x + size - this.font.width(scoreText), y - 14, t.headerText);
        if (this.over || this.won) {
            g.fill(x, y + size / 2 - 16, x + size, y + size / 2 + 16, 0xD0000000);
            g.drawCenteredString(this.font, Lang.t(this.won ? "2048! You win" : "GAME OVER"), x + size / 2, y + size / 2 - 11, this.won ? 0xFFFFE070 : 0xFFFF5C5C);
            g.drawCenteredString(this.font, Lang.t("Space to play again, Esc to leave"), x + size / 2, y + size / 2 + 2, t.text);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == 32 && (this.over || this.won)) {
            this.restart();
            return true;
        }
        if (this.over || this.won) {
            return super.keyPressed(event);
        }
        if (key == 263 || key == 65 || key == 81) {
            this.move(0);
        } else if (key == 262 || key == 68) {
            this.move(1);
        } else if (key == 265 || key == 87 || key == 90) {
            this.move(2);
        } else if (key == 264 || key == 83) {
            this.move(3);
        } else {
            return super.keyPressed(event);
        }
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}
