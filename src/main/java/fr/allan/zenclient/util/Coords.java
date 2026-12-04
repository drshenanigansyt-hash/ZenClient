package fr.allan.zenclient.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Coords {
    private static final Pattern TOKEN = Pattern.compile("~(-?\\d+(?:\\.\\d+)?)?|-?\\d+(?:\\.\\d+)?");
    public static final double MAX_XZ = 3.0E7;
    public static final double MAX_Y = 4096.0;

    private Coords() {
    }

    public static double[] parse(String text, double px, double py, double pz) {
        if (text == null) {
            return null;
        }

        List<Double> values = new ArrayList<>();
        List<Boolean> relative = new ArrayList<>();
        Matcher m = TOKEN.matcher(text);

        while (m.find()) {
            String t = m.group();
            if (t.startsWith("~")) {
                relative.add(true);
                values.add(m.group(1) == null ? 0.0 : Double.parseDouble(m.group(1)));
            } else {
                relative.add(false);
                values.add(Double.parseDouble(t));
            }
        }

        boolean[] rel;
        double[] base;
        if (values.size() == 3) {
            base = new double[]{values.get(0), values.get(1), values.get(2)};
            rel = new boolean[]{relative.get(0), relative.get(1), relative.get(2)};
        } else {
            if (values.size() != 2) {
                return null;
            }

            base = new double[]{values.get(0), 0.0, values.get(1)};
            rel = new boolean[]{relative.get(0), true, relative.get(1)};
        }

        double[] own = new double[]{px, py, pz};
        double[] out = new double[3];

        for (int i = 0; i < 3; i++) {
            double v = rel[i] ? own[i] + base[i] : base[i];
            out[i] = Math.floor(v);
        }

        return !(Math.abs(out[0]) > 3.0E7) && !(Math.abs(out[2]) > 3.0E7) && !(Math.abs(out[1]) > 4096.0) ? out : null;
    }

    public static String format(double[] c) {
        return (long)c[0] + " " + (long)c[1] + " " + (long)c[2];
    }
}
