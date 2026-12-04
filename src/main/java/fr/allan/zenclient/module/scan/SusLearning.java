package fr.allan.zenclient.module.scan;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;

public final class SusLearning {
    public static final int CHUNKS = 2000;
    public static final int HITS = 6;
    public static final double RATE = 5.0E-4;
    private static final SusSignals.Signal[] BY_PREVALENCE = new SusSignals.Signal[]{
        SusSignals.Signal.SAPLINGS, SusSignals.Signal.PLACED_LEAVES, SusSignals.Signal.ROTATED_DEEPSLATE, SusSignals.Signal.NETHER_ROOF,
        SusSignals.Signal.CUT_KELP, SusSignals.Signal.LONG_VINES, SusSignals.Signal.STACKED_BAMBOO
    };
    public int chunks;
    public final int[] chunksWith = new int[SusSignals.Signal.values().length];
    public final Map<String, Integer> listedChunks = new HashMap<>();
    public int nests;
    public int nestsWithHoney;
    public int bushes;
    public int bushesPicked;
    public int kelpTips;
    public int kelpGrown;
    public int plantTops;
    public int plantsTicked;

    public void chunk(
        int[] raw,
        Collection<String> listed,
        int nests,
        int nestsWithHoney,
        int bushes,
        int bushesPicked,
        int kelpTips,
        int kelpGrown,
        int plantTops,
        int plantsTicked
    ) {
        this.chunks++;

        for (int i = 0; i < raw.length && i < this.chunksWith.length; i++) {
            if (raw[i] > 0) {
                this.chunksWith[i]++;
            }
        }

        if (listed != null) {
            for (String id : listed) {
                this.listedChunks.merge(id, 1, Integer::sum);
            }
        }

        this.nests += nests;
        this.nestsWithHoney += nestsWithHoney;
        this.bushes += bushes;
        this.bushesPicked += bushesPicked;
        this.kelpTips += kelpTips;
        this.kelpGrown += kelpGrown;
        this.plantTops += plantTops;
        this.plantsTicked += plantsTicked;
    }

    public List<Object> decide(EnumSet<SusSignals.Signal> natural, Set<String> naturalBlocks) {
        List<Object> newly = new ArrayList<>();
        if (this.chunks >= 2000) {
            double rate = this.chunks * 5.0E-4;

            for (SusSignals.Signal s : BY_PREVALENCE) {
                int hits = this.chunksWith[s.ordinal()];
                if (!natural.contains(s) && hits >= 6 && hits >= rate) {
                    natural.add(s);
                    newly.add(s);
                }
            }

            for (Entry<String, Integer> e : this.listedChunks.entrySet()) {
                if (!naturalBlocks.contains(e.getKey()) && e.getValue() >= 6 && e.getValue().intValue() >= rate) {
                    naturalBlocks.add(e.getKey());
                    newly.add(e.getKey());
                }
            }
        }

        if (!natural.contains(SusSignals.Signal.HONEY_NEST) && this.nestsWithHoney >= 5 && this.nestsWithHoney * 2 >= this.nests) {
            natural.add(SusSignals.Signal.HONEY_NEST);
            newly.add(SusSignals.Signal.HONEY_NEST);
        }

        if (!natural.contains(SusSignals.Signal.PICKED_BERRIES) && this.bushesPicked >= 10 && this.bushesPicked * 2 >= this.bushes) {
            natural.add(SusSignals.Signal.PICKED_BERRIES);
            newly.add(SusSignals.Signal.PICKED_BERRIES);
        }

        if (!natural.contains(SusSignals.Signal.GROWN_KELP) && this.kelpTips >= 3000 && this.kelpGrown >= this.kelpTips * 0.3) {
            natural.add(SusSignals.Signal.GROWN_KELP);
            newly.add(SusSignals.Signal.GROWN_KELP);
        }

        if (!natural.contains(SusSignals.Signal.TICKED_PLANTS) && this.plantTops >= 300 && this.plantsTicked * 2 >= this.plantTops) {
            natural.add(SusSignals.Signal.TICKED_PLANTS);
            newly.add(SusSignals.Signal.TICKED_PLANTS);
        }

        return newly;
    }
}
