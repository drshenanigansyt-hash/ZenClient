package fr.allan.zenclient.module.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

public final class BaseSignals {
    private BaseSignals() {
    }

    public enum Signal {
        SHULKER("shulker box", "shulker boxes", 8.0, 48.0),
        ENDER_CHEST("ender chest", "ender chests", 5.0, 15.0),
        BEACON("beacon", "beacons", 15.0, 30.0),
        CONDUIT("conduit", "conduits", 10.0, 10.0),
        CHEST("chest", "chests", 1.0, 8.0),
        BARREL("barrel", "barrels", 1.5, 9.0),
        HOPPER("hopper", "hoppers", 2.5, 20.0),
        FURNACE("furnace", "furnaces", 1.0, 6.0),
        BREWING("brewing stand", "brewing stands", 2.0, 6.0),
        ENCHANTING("enchanting table", "enchanting tables", 4.0, 8.0),
        SIGN("sign", "signs", 1.5, 9.0),
        BED("bed", "beds", 1.0, 2.0),
        BANNER("banner", "banners", 1.0, 3.0),
        JUKEBOX("jukebox", "jukeboxes", 2.0, 4.0),
        CRAFTER("crafter", "crafters", 2.0, 8.0),
        SHELF("shelf", "shelves", 2.0, 8.0),
        SKULL("head", "heads", 2.0, 6.0),
        SPAWNER("spawner", "spawners", 1.0, 2.0),
        ITEM_FRAME("item frame", "item frames", 3.0, 24.0),
        ARMOR_STAND("armour stand", "armour stands", 3.0, 12.0),
        PAINTING("painting", "paintings", 2.0, 8.0),
        END_CRYSTAL("end crystal", "end crystals", 4.0, 12.0),
        NAMED("named mob", "named mobs", 3.0, 12.0),
        TAMED("tamed pet", "tamed pets", 3.0, 12.0),
        VILLAGERS("extra villager", "extra villagers", 0.5, 10.0),
        ANIMAL_PEN("penned animal", "penned animals", 0.3, 6.0),
        DROPPED_ITEMS("dropped item", "dropped items", 0.5, 6.0),
        LEASH("leash knot", "leash knots", 2.0, 6.0),
        LIGHTS("lit section", "lit sections", 1.5, 6.0),
        GLASS("glass section", "glass sections", 1.5, 4.5),
        CONCRETE("concrete section", "concrete sections", 3.0, 9.0),
        VALUABLE("valuable block section", "valuable block sections", 5.0, 15.0),
        LIT_PORTAL("lit nether portal", "lit nether portals", 4.0, 8.0),
        REDSTONE("redstone section", "redstone sections", 3.0, 9.0),
        OBSIDIAN("obsidian section", "obsidian sections", 1.0, 4.0),
        BUSY_SECTION("very busy section", "very busy sections", 5.0, 15.0),
        PLAYER_NOW("player here now", "players here now", 6.0, 18.0),
        PLAYER_SEEN("player seen here", "players seen here", 3.0, 12.0),
        LOGOUT("logout spot", "logout spots", 6.0, 12.0);

        public final String one;
        public final String many;
        public final double weight;
        public final double cap;

        Signal(String one, String many, double weight, double cap) {
            this.one = one;
            this.many = many;
            this.weight = weight;
            this.cap = cap;
        }
    }

    public static final class Tally {
        private final int[] counts = new int[BaseSignals.Signal.values().length];
        public double multiplier = 1.0;

        public void add(BaseSignals.Signal s) {
            this.counts[s.ordinal()]++;
        }

        public void add(BaseSignals.Signal s, int n) {
            this.counts[s.ordinal()] += Math.max(0, n);
        }

        public int count(BaseSignals.Signal s) {
            return this.counts[s.ordinal()];
        }

        private static double part(BaseSignals.Signal s, int n) {
            return Math.min(n * s.weight, s.cap);
        }

        public double score() {
            double total = 0.0;

            for (BaseSignals.Signal s : BaseSignals.Signal.values()) {
                total += part(s, this.counts[s.ordinal()]);
            }

            return total * this.multiplier;
        }

        public String reasons(int max, UnaryOperator<String> translate) {
            List<BaseSignals.Signal> present = new ArrayList<>();

            for (BaseSignals.Signal s : BaseSignals.Signal.values()) {
                if (this.counts[s.ordinal()] > 0) {
                    present.add(s);
                }
            }

            present.sort((a, b) -> Double.compare(part(b, this.counts[b.ordinal()]), part(a, this.counts[a.ordinal()])));
            StringBuilder sb = new StringBuilder();

            for (int i = 0; i < present.size() && i < max; i++) {
                BaseSignals.Signal s = present.get(i);
                int n = this.counts[s.ordinal()];
                if (sb.length() > 0) {
                    sb.append(", ");
                }

                sb.append(n).append(' ').append(translate.apply(n == 1 ? s.one : s.many));
            }

            return sb.toString();
        }
    }
}
