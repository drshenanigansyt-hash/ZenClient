package fr.allan.zenclient.gui;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/**
 * Dev-only check of the ClickGUI: runs only when the environment variable ZC_GUITEST=1 is set (never in a normal game).
 * Opens the menu over the title screen, goes through its views, records FPS and the menu's own CPU time per frame,
 * saves a screenshot of each view, writes zc_guitest.txt in the game folder and closes the game.
 */
public final class GuiSelfTest {
    private static final boolean ON = "1".equals(System.getenv("ZC_GUITEST"));
    private static final String[][] PHASES = phases();

    /** ZC_GUITEST_STYLES=NEBULA,SAKURA,... : one phase per interface style (module list with one module unfolded). */
    private static String[][] phases() {
        String styles = System.getenv("ZC_GUITEST_STYLES");
        if (styles != null && !styles.isBlank()) {
            String[] names = styles.split(",");
            String[][] out = new String[names.length + 1][];
            out[0] = new String[]{"title", ""};
            for (int i = 0; i < names.length; i++) {
                out[i + 1] = new String[]{"s_" + names[i].trim(), System.getenv().getOrDefault("ZC_GUITEST_EXTRA", "open")};
            }
            return out;
        }
        return new String[][]{
            {"title", ""}, {"modules", ""}, {"expanded", "open"}, {"grid", "grid"}, {"settings", ""}, {"theme", ""}, {"configs", ""},
            {"friends", ""}, {"keybinds", ""}
        };
    }
    private static int ticks;
    private static int phase = -1;
    private static int phaseTicks;
    private static long fpsSum;
    private static int fpsN;
    private static final List<String> report = new ArrayList<>();

    private GuiSelfTest() {
    }

    public static void tick(Minecraft mc) {
        if (!ON) {
            return;
        }
        ticks++;
        if (phase < 0) {
            if (mc.screen instanceof TitleScreen && ticks > 60) {
                String size = System.getenv("ZC_GUITEST_SIZE"); // e.g. 2560x1316
                int w = 1600;
                int h = 900;
                if (size != null && size.matches("\\d+x\\d+")) {
                    w = Integer.parseInt(size.split("x")[0]);
                    h = Integer.parseInt(size.split("x")[1]);
                }
                GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
                phase = 0;
                phaseTicks = 0;
            }
            return;
        }
        if (phase >= PHASES.length) {
            return;
        }
        phaseTicks++;
        if (phaseTicks == 1) {
            start(mc, phase);
        }
        // 150 ms after the menu opens: half way through its 600 ms zoom and fade, so the shot shows whether it animates
        if (phaseTicks == 3 && PHASES[phase][0].equals("modules")) {
            Screenshot.grab(mc.gameDirectory, "zc_test_opening.png", mc.getMainRenderTarget(), 1, msg -> {
            });
        }
        if (phaseTicks > 30) { // measure the last 2.5 s of each phase
            fpsSum += mc.getFps();
            fpsN++;
        }
        if (phaseTicks == 80) {
            String name = PHASES[phase][0];
            double ms = ClickGuiScreen.testRenderCount == 0 ? 0.0 : ClickGuiScreen.testRenderNanos / 1.0E6 / ClickGuiScreen.testRenderCount;
            report.add(String.format("%-9s fps=%4d  menu cpu=%.2f ms/frame (%d frames)", name, fpsN == 0 ? 0 : fpsSum / fpsN, ms, ClickGuiScreen.testRenderCount));
            Screenshot.grab(mc.gameDirectory, "zc_test_" + name + ".png", mc.getMainRenderTarget(), 1, msg -> {
            });
        }
        if (phaseTicks >= 90) {
            phase++;
            phaseTicks = 0;
            if (phase >= PHASES.length) {
                try {
                    Files.writeString(new File(mc.gameDirectory, "zc_guitest.txt").toPath(), String.join("\n", report) + "\n", StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                }
                mc.stop();
            }
        }
    }

    private static void start(Minecraft mc, int p) {
        fpsSum = 0L;
        fpsN = 0;
        String name = PHASES[p][0];
        if (name.equals("title")) {
            ClickGuiScreen.testRenderNanos = 0L;
            ClickGuiScreen.testRenderCount = 0;
            return;
        }
        String st = System.getenv("ZC_GUITEST_STYLE");
        if (st != null && !st.isEmpty()) {
            try {
                ClickGuiScreen.style = fr.allan.zenclient.gui.UiStyle.valueOf(st);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (!(mc.screen instanceof ClickGuiScreen)) {
            mc.setScreen(new ClickGuiScreen());
        }
        if (name.startsWith("s_")) {
            ClickGuiScreen.testStyle(name.substring(2));
            ClickGuiScreen.testSet("modules", PHASES[p][1]);
        } else {
            ClickGuiScreen.testSet(name, PHASES[p][1]);
        }
        ClickGuiScreen.testRenderNanos = 0L;
        ClickGuiScreen.testRenderCount = 0;
    }
}
