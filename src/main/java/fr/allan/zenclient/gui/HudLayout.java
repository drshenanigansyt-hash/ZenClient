package fr.allan.zenclient.gui;

import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

public final class HudLayout {
    private static final Map<String, HudLayout.Placement> PLACEMENTS = new LinkedHashMap<>();
    private static final Map<String, HudLayout.Frame> FRAMES = new LinkedHashMap<>();
    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    public static boolean editing;

    private HudLayout() {
    }

    public static HudLayout.Placement placement(String id) {
        return PLACEMENTS.computeIfAbsent(id, k -> new HudLayout.Placement());
    }

    private static int depth;

    public static int depth() {
        return depth;
    }

    /** After a HUD element failed half-way: pops the moves it left open. */
    public static void unwind(GuiGraphics g, int to) {
        while (depth > to) {
            pop(g);
        }
    }

    public static void push(GuiGraphics g, String id, int x, int y, int w, int h) {
        HudLayout.Placement p = placement(id);
        depth++;
        g.pose().pushMatrix();
        g.pose().translate(x + p.dx, y + p.dy);
        g.pose().scale(p.scale, p.scale);
        g.pose().translate(-x, -y);
        FRAMES.put(id, new HudLayout.Frame(id, Math.round(x + p.dx), Math.round(y + p.dy), Math.round(w * p.scale), Math.round(h * p.scale)));
        SEEN.put(id, System.currentTimeMillis());
    }

    public static void pop(GuiGraphics g) {
        depth = Math.max(0, depth - 1);
        g.pose().popMatrix();
    }

    public static Iterable<HudLayout.Frame> frames() {
        long now = System.currentTimeMillis();
        return FRAMES.values().stream().filter(f -> now - SEEN.getOrDefault(f.id(), 0L) < 500L).toList();
    }

    public static void reset(String id) {
        PLACEMENTS.remove(id);
    }

    public static void resetAll() {
        PLACEMENTS.clear();
    }

    public static JsonObject save() {
        JsonObject root = new JsonObject();
        PLACEMENTS.forEach((id, p) -> {
            JsonObject o = new JsonObject();
            o.addProperty("dx", p.dx);
            o.addProperty("dy", p.dy);
            o.addProperty("scale", p.scale);
            root.add(id, o);
        });
        return root;
    }

    public static void load(JsonObject root) {
        PLACEMENTS.clear();

        for (String id : root.keySet()) {
            JsonObject o = root.getAsJsonObject(id);
            HudLayout.Placement p = placement(id);
            p.dx = o.has("dx") ? o.get("dx").getAsFloat() : 0.0F;
            p.dy = o.has("dy") ? o.get("dy").getAsFloat() : 0.0F;
            p.scale = o.has("scale") ? Math.max(0.3F, Math.min(4.0F, o.get("scale").getAsFloat())) : 1.0F;
        }
    }

    public record Frame(String id, int x, int y, int w, int h) {
    }

    public static final class Placement {
        public float dx;
        public float dy;
        public float scale = 1.0F;
    }
}
