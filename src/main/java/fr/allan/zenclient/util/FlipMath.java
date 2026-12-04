package fr.allan.zenclient.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Price maths for the auction flipper. Plain Java with no game classes, so it can be checked on its own.
 */
public final class FlipMath {
    private FlipMath() {
    }

    /** Rounded down to 3 significant digits (37,917 → 37,900), so it shows exactly as "$ 37.9K" and stays under the price it was taken from. */
    public static long listPrice(double v) {
        if (!(v >= 1.0)) {
            return 1L;
        }
        double step = Math.pow(10.0, Math.floor(Math.log10(v)) - 2.0);
        return Math.max(1L, (long)(Math.floor(v / step + 1e-9) * step));
    }

    /** Rounded up to 3 significant digits (25,362 → 25,400), for a price that must not go under {@code v}. */
    public static long listPriceUp(double v) {
        if (!(v >= 1.0)) {
            return 1L;
        }
        double step = Math.pow(10.0, Math.floor(Math.log10(v)) - 2.0);
        return Math.max(1L, (long)(Math.ceil(v / step - 1e-9) * step));
    }

    /**
     * Sniping: the cheapest listing per item, and what it would bring relisted {@code undercut}% under the next cheapest one,
     * after the server's {@code fee}%. Needs at least 3 listings, so the next cheapest is not the only other one. Null otherwise.
     */
    public static Snipe snipe(double[] price, int[] count, double undercut, double fee) {
        int n = price.length;
        if (n < 3) {
            return null;
        }
        int cheapest = 0;
        for (int i = 1; i < n; i++) {
            if (price[i] / count[i] < price[cheapest] / count[cheapest]) {
                cheapest = i;
            }
        }
        List<Double> others = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (i != cheapest) {
                others.add(price[i] / count[i]);
            }
        }
        Collections.sort(others);
        double next = others.get(0);
        // The next cheapest must be a real market price, not one lone (or misread) listing: the one after it has to be
        // close (within DEPTH). Otherwise one dear listing makes an ordinary price look like a bargain.
        if (others.get(1) > next * DEPTH) {
            return null;
        }
        long total = listPrice(next * (1.0 - undercut / 100.0) * count[cheapest]);
        double gain = total * (1.0 - fee / 100.0) - price[cheapest];
        return new Snipe(cheapest, next, total, gain, gain / price[cheapest] * 100.0);
    }

    /**
     * Rough profit of buying {@code count} items for {@code price} and relisting them {@code undercut}% under the second
     * cheapest of the prices per item seen lately for that item (the second, so one bargain that sold long ago does not
     * hide new ones), after the server's {@code fee}%. NaN with under 3 prices to go by.
     */
    public static double estimate(List<Double> otherUnits, int count, double price, double undercut, double fee) {
        List<Double> units = withoutOutliers(otherUnits);
        if (units.size() < 3) {
            return Double.NaN;
        }
        long total = listPrice(units.get(1) * (1.0 - undercut / 100.0) * count);
        return total * (1.0 - fee / 100.0) - price;
    }

    /** How close the second cheapest other listing must be to the cheapest other one for a snipe (25% dearer at most). */
    static final double DEPTH = 1.25;
    /** Prices further than this factor from the median are taken as misreads or trolls and ignored. */
    static final double OUTLIER = 8.0;

    /** The prices sorted, without those more than OUTLIER times over or under their median. */
    public static List<Double> withoutOutliers(List<Double> values) {
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        if (sorted.size() < 3) {
            return sorted;
        }
        double median = sorted.get(sorted.size() / 2);
        List<Double> out = new ArrayList<>();
        for (double v : sorted) {
            if (v > 0.0 && v <= median * OUTLIER && v >= median / OUTLIER) {
                out.add(v);
            }
        }
        return out;
    }

    /** {@code index} of the listing to buy, the next cheapest price per item, the relist price for the whole listing, its profit and profit in %. */
    public record Snipe(int index, double nextUnit, long total, double gain, double margin) {
    }
}
