package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The menu's icons as SVG paths (24 x 24 view box, the same ones as the design mockup), rasterised with Java2D
 * anti-aliasing at the exact pixel size they are shown at. Ui caches the result as a texture.
 */
public final class Icons {
    private record Def(String path, boolean fill, float stroke) {
    }

    private static final Map<String, Def> DEFS = Map.ofEntries(
        Map.entry("BEDWARS", new Def("M2 19v-8a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v8M2 15h20M2 19v2M22 19v2M6 9V6a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v3", false, 2.0F)),
        Map.entry("MOVEMENT", new Def("M13 4a2 2 0 1 0 0-.01M7 21l3-6 3 2v5M10 15l1-6 4 3 3 1M11 9l-4 2-1 3M3 8h4M2 12h3", false, 2.0F)),
        Map.entry("COMBAT", new Def("M14.5 17.5L3 6V3h3l11.5 11.5M13 19l6-6M16 16l4 4M19 21l2-2", false, 2.0F)),
        Map.entry("RENDER", new Def("M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12zM12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", false, 2.0F)),
        Map.entry("HUD", new Def("M3 5h18v12H3zM8 21h8M12 17v4", false, 2.0F)),
        Map.entry("CAMERA", new Def("M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2zM12 17a4 4 0 1 0 0-8 4 4 0 0 0 0 8z", false, 2.0F)),
        Map.entry("BUILD", new Def("M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.8-3.8a6 6 0 0 1-7.9 7.9l-6.9 6.9a2.1 2.1 0 0 1-3-3l6.9-6.9a6 6 0 0 1 7.9-7.9z", false, 2.0F)),
        Map.entry("STYLE", new Def("M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6-4.5-4.2 6.1-.7z", false, 2.0F)),
        Map.entry("TRAINING", new Def("M6 9H4.5a2.5 2.5 0 0 1 0-5H6M18 9h1.5a2.5 2.5 0 0 0 0-5H18M4 22h16M10 14.7V17c0 .6-.5 1-1 1.2-1.2.5-2 2-2 3.8M14 14.7V17c0 .6.5 1 1 1.2 1.2.5 2 2 2 3.8M18 2H6v7a6 6 0 0 0 12 0z", false, 2.0F)),
        Map.entry("UTILITY", new Def("M12 2v4M12 18v4M4.9 4.9l2.8 2.8M16.3 16.3l2.8 2.8M2 12h4M18 12h4M4.9 19.1l2.8-2.8M16.3 7.7l2.8-2.8", false, 2.0F)),
        Map.entry("SETTINGS", new Def("M4 6h16M4 12h16M4 18h16", false, 2.0F)),
        Map.entry("THEME", new Def("M12 2a10 10 0 1 0 0 20c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.4-.5-.8-.5-1.3 0-1.1.9-2 2-2h2.4A5.6 5.6 0 0 0 22 9.8C22 5.5 17.5 2 12 2zM7 12h.01M9 7h.01M15 7h.01", false, 2.0F)),
        Map.entry("CONFIGS", new Def("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", false, 2.0F)),
        Map.entry("FRIENDS", new Def("M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM23 21v-2a4 4 0 0 0-3-3.9M16 3.1a4 4 0 0 1 0 7.8", false, 2.0F)),
        Map.entry("KEYBINDS", new Def("M3 6h18v12H3zM7 10h.01M11 10h.01M15 10h.01M7 14h10", false, 2.0F)),
        Map.entry("SEARCH", new Def("M18 11a7 7 0 1 1-14 0 7 7 0 0 1 14 0zM20 20l-3.5-3.5", false, 2.0F)),
        Map.entry("CHEVRON", new Def("M9 6l6 6-6 6", false, 2.2F)),
        Map.entry("LIST", new Def("M4 6h16M4 12h16M4 18h16", false, 2.2F)),
        Map.entry("GRID", new Def("M5.5 4h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 4 9.5v-4A1.5 1.5 0 0 1 5.5 4zM14.5 4h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 13 9.5v-4A1.5 1.5 0 0 1 14.5 4zM5.5 13h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4A1.5 1.5 0 0 1 4 18.5v-4A1.5 1.5 0 0 1 5.5 13zM14.5 13h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5h-4a1.5 1.5 0 0 1-1.5-1.5v-4a1.5 1.5 0 0 1 1.5-1.5z", true, 0.0F)),
        Map.entry("TRASH", new Def("M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14", false, 2.0F)),
        Map.entry("CLOSE", new Def("M6 6l12 12M18 6L6 18", false, 2.0F)),
        Map.entry("LOTUS", new Def("M12 3c2.2 2.4 3.3 5 3.3 7.6 0 1.8-.6 3.4-1.6 4.7 2.4-.6 4.6-2.2 6.3-4.6 0 5.2-3.6 9.3-8 9.3s-8-4.1-8-9.3c1.7 2.4 3.9 4 6.3 4.6-1-1.3-1.6-2.9-1.6-4.7C8.7 8 9.8 5.4 12 3z", true, 0.0F))
    );

    private Icons() {
    }

    public static boolean has(String name) {
        return DEFS.containsKey(name);
    }

    /** White icon on transparent, size x size pixels (null if this Java can't draw). */
    public static NativeImage render(String name, int size) {
        Def def = DEFS.get(name);
        if (def == null) {
            return null;
        }
        try {
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setColor(Color.WHITE);
            g.scale(size / 24.0, size / 24.0);
            Path2D path = parse(def.path());
            if (def.fill()) {
                g.fill(path);
            } else {
                g.setStroke(new BasicStroke(def.stroke(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(path);
            }
            g.dispose();
            NativeImage out = new NativeImage(size, size, false);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int alpha = img.getRGB(x, y) >>> 24;
                    out.setPixel(x, y, alpha << 24 | 0xFFFFFF);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ minimal SVG path parser

    private static final Pattern TOKEN = Pattern.compile("[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");

    static Path2D parse(String d) {
        List<String> t = new ArrayList<>();
        Matcher m = TOKEN.matcher(d);
        while (m.find()) {
            t.add(m.group());
        }
        Path2D.Double p = new Path2D.Double();
        double x = 0, y = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char cmd = 'M';
        char prev = ' ';
        int i = 0;
        while (i < t.size()) {
            String tok = t.get(i);
            if (Character.isLetter(tok.charAt(0))) {
                cmd = tok.charAt(0);
                i++;
                if (cmd == 'Z' || cmd == 'z') {
                    p.closePath();
                    x = sx;
                    y = sy;
                    prev = cmd;
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(cmd);
            double ox = rel ? x : 0;
            double oy = rel ? y : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M' -> {
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.moveTo(x, y);
                    sx = x;
                    sy = y;
                    cmd = rel ? 'l' : 'L';
                }
                case 'L' -> {
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.lineTo(x, y);
                }
                case 'H' -> {
                    x = ox + num(t, i++);
                    p.lineTo(x, y);
                }
                case 'V' -> {
                    y = oy + num(t, i++);
                    p.lineTo(x, y);
                }
                case 'C' -> {
                    double x1 = ox + num(t, i++), y1 = oy + num(t, i++), x2 = ox + num(t, i++), y2 = oy + num(t, i++);
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    lcx = x2;
                    lcy = y2;
                }
                case 'S' -> {
                    char pu = Character.toUpperCase(prev);
                    double x1 = pu == 'C' || pu == 'S' ? 2 * x - lcx : x;
                    double y1 = pu == 'C' || pu == 'S' ? 2 * y - lcy : y;
                    double x2 = ox + num(t, i++), y2 = oy + num(t, i++);
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    lcx = x2;
                    lcy = y2;
                }
                case 'Q' -> {
                    double x1 = ox + num(t, i++), y1 = oy + num(t, i++);
                    x = ox + num(t, i++);
                    y = oy + num(t, i++);
                    p.quadTo(x1, y1, x, y);
                    lcx = x1;
                    lcy = y1;
                }
                case 'A' -> {
                    double rx = num(t, i++), ry = num(t, i++);
                    i++; // x-axis rotation: 0 in every icon here
                    boolean large = num(t, i++) != 0;
                    boolean sweep = num(t, i++) != 0;
                    double nx = ox + num(t, i++), ny = oy + num(t, i++);
                    arc(p, x, y, rx, ry, large, sweep, nx, ny);
                    x = nx;
                    y = ny;
                }
                default -> i++;
            }
            prev = cmd;
        }
        return p;
    }

    private static double num(List<String> t, int i) {
        return Double.parseDouble(t.get(i));
    }

    /** SVG elliptical arc (no rotation) as cubic curves. */
    private static void arc(Path2D p, double x1, double y1, double rx, double ry, boolean large, boolean sweep, double x2, double y2) {
        if (rx == 0 || ry == 0 || (x1 == x2 && y1 == y2)) {
            p.lineTo(x2, y2);
            return;
        }
        rx = Math.abs(rx);
        ry = Math.abs(ry);
        double dx = (x1 - x2) / 2.0, dy = (y1 - y2) / 2.0;
        double lambda = dx * dx / (rx * rx) + dy * dy / (ry * ry);
        if (lambda > 1) {
            rx *= Math.sqrt(lambda);
            ry *= Math.sqrt(lambda);
        }
        double num = rx * rx * ry * ry - rx * rx * dy * dy - ry * ry * dx * dx;
        double den = rx * rx * dy * dy + ry * ry * dx * dx;
        double coef = (large == sweep ? -1 : 1) * Math.sqrt(Math.max(0, num / den));
        double cxp = coef * rx * dy / ry;
        double cyp = -coef * ry * dx / rx;
        double cx = cxp + (x1 + x2) / 2.0, cy = cyp + (y1 + y2) / 2.0;
        double a1 = Math.atan2((dy - cyp) / ry, (dx - cxp) / rx);
        double a2 = Math.atan2((-dy - cyp) / ry, (-dx - cxp) / rx);
        double da = a2 - a1;
        if (sweep && da < 0) {
            da += Math.PI * 2;
        } else if (!sweep && da > 0) {
            da -= Math.PI * 2;
        }
        int segs = (int)Math.ceil(Math.abs(da) / (Math.PI / 2) - 1e-9);
        double step = da / Math.max(1, segs);
        double a = a1;
        for (int s = 0; s < Math.max(1, segs); s++) {
            double b = a + step;
            double k = 4.0 / 3.0 * Math.tan((b - a) / 4.0);
            double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
            p.curveTo(cx + rx * (ca - k * sa), cy + ry * (sa + k * ca), cx + rx * (cb + k * sb), cy + ry * (sb - k * cb), cx + rx * cb, cy + ry * sb);
            a = b;
        }
    }
}
