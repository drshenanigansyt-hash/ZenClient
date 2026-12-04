package fr.allan.zenclient.util;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads prices and amounts out of shop menu text (auction listings, buy orders).
 * Plain Java with no game classes, so it can be checked on its own.
 */
public final class FlipText {
    // Small capitals some servers use as a font, and the letters they stand for (there is no small capital x).
    private static final String FANCY = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡʏᴢ";
    private static final String PLAIN = "abcdefghijklmnopqrstuvwyz";
    private static final String AMOUNT = "(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:([kmbt])(?![a-z]))?";
    private static final Pattern DOLLARS = Pattern.compile("\\$\\s*" + AMOUNT);
    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.,])" + AMOUNT);
    // "120/640", but not "$1.2K/$5K" (money paid so far)
    private static final Pattern PROGRESS = Pattern.compile("(?<![$\\d.,])" + AMOUNT + "\\s*/\\s*" + AMOUNT);
    private static final String[] PROGRESS_WORDS = {"deliver", "fill", "progress", "amount", "collected", "left"};

    private FlipText() {
    }

    /** Lower case, small capitals turned into letters, colour codes dropped, odd spaces made plain. */
    public static String plain(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') {
                i++;
                continue;
            }
            int k = FANCY.indexOf(c);
            if (k >= 0) {
                b.append(PLAIN.charAt(k));
            } else if (Character.isSpaceChar(c)) {
                b.append(' ');
            } else {
                b.append(Character.toLowerCase(c));
            }
        }
        return b.toString();
    }

    /** "1,500" / "1.5" / "1,5" with an optional k / m / b / t multiplier. NaN if it isn't a number. */
    static double value(String digits, String suffix) {
        String d = digits.replaceAll(",+$", "");
        d = d.matches("\\d{1,3}(,\\d{3})+(\\.\\d+)?") ? d.replace(",", "") : d.replace(',', '.');
        double v;
        try {
            v = Double.parseDouble(d);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
        if (suffix == null) {
            return v;
        }
        return v * switch (suffix) {
            case "k" -> 1e3;
            case "m" -> 1e6;
            case "b" -> 1e9;
            default -> 1e12;
        };
    }

    /** First $ amount on the line, NaN if none. */
    public static double money(String line) {
        Matcher m = DOLLARS.matcher(plain(line));
        return m.find() ? value(m.group(1), m.group(2)) : Double.NaN;
    }

    /** First $ amount on any line, NaN if none. */
    public static double firstMoney(List<String> lines) {
        for (String line : lines) {
            double v = money(line);
            if (!Double.isNaN(v)) {
                return v;
            }
        }
        return Double.NaN;
    }

    /** How many $ amounts there are across all lines. */
    public static int moneyCount(List<String> lines) {
        int n = 0;
        for (String line : lines) {
            Matcher m = DOLLARS.matcher(plain(line));
            while (m.find()) {
                n++;
            }
        }
        return n;
    }

    /**
     * The amount on the first line that contains {@code word} (like "price" or "each"): the $ amount closest to the
     * word, else the first number after it. NaN if no line has both.
     */
    public static double priceOn(List<String> lines, String word) {
        String w = plain(word).trim();
        if (w.isEmpty()) {
            return Double.NaN;
        }
        for (String line : lines) {
            String p = plain(line);
            int at = p.indexOf(w);
            if (at < 0) {
                continue;
            }
            Matcher m = DOLLARS.matcher(p);
            double best = Double.NaN;
            int bestDistance = Integer.MAX_VALUE;
            while (m.find()) {
                int distance = m.start() > at ? m.start() - (at + w.length()) : at - m.end();
                if (Math.abs(distance) < bestDistance) {
                    bestDistance = Math.abs(distance);
                    best = value(m.group(1), m.group(2));
                }
            }
            if (!Double.isNaN(best)) {
                return best;
            }
            m = NUMBER.matcher(p);
            if (m.find(at + w.length())) {
                return value(m.group(1), m.group(2));
            }
        }
        return Double.NaN;
    }

    /** "120/640" style progress, as {done, total}. Lines that talk about delivering come first. Null if none. */
    public static long[] progress(List<String> lines) {
        for (int pass = 0; pass < 2; pass++) {
            for (String line : lines) {
                String p = plain(line);
                if (pass == 0 && !mentionsAny(p, PROGRESS_WORDS)) {
                    continue;
                }
                Matcher m = PROGRESS.matcher(p);
                if (m.find()) {
                    double a = value(m.group(1), m.group(2));
                    double b = value(m.group(3), m.group(4));
                    if (!Double.isNaN(a) && !Double.isNaN(b) && Math.max(a, b) > 0) {
                        return new long[]{(long)Math.min(a, b), (long)Math.max(a, b)};
                    }
                }
            }
        }
        return null;
    }

    /** True if any line contains the text (compared as plain text). */
    public static boolean mentions(List<String> lines, String text) {
        String t = plain(text).trim();
        if (t.isEmpty()) {
            return false;
        }
        for (String line : lines) {
            if (plain(line).contains(t)) {
                return true;
            }
        }
        return false;
    }

    private static boolean mentionsAny(String plainLine, String[] words) {
        for (String w : words) {
            if (plainLine.contains(w)) {
                return true;
            }
        }
        return false;
    }

    /** $1.25K style. */
    public static String format(double v) {
        double a = Math.abs(v);
        String suffix = "";
        if (a >= 1e9) {
            a /= 1e9;
            suffix = "B";
        } else if (a >= 1e6) {
            a /= 1e6;
            suffix = "M";
        } else if (a >= 1e3) {
            a /= 1e3;
            suffix = "K";
        }
        String n = String.format(Locale.ROOT, "%.2f", a).replaceAll("\\.?0+$", "");
        return (v < 0 ? "-$" : "$") + n + suffix;
    }
}
