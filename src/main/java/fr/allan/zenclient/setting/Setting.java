package fr.allan.zenclient.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public abstract class Setting<T> {
    public final String name;
    public final String description;
    protected T value;
    private final T defaultValue;

    protected Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description;
        this.value = defaultValue;
        this.defaultValue = defaultValue;
    }

    public T get() {
        return this.value;
    }

    public void set(T value) {
        this.value = value;
    }

    public void reset() {
        this.value = this.defaultValue;
    }

    public boolean persistent() {
        return true;
    }

    public abstract String display();

    public abstract JsonElement save();

    public abstract void load(JsonElement jsonElement);

    public static class Action extends Setting<Boolean> {
        private final Runnable action;

        public Action(String name, String description, Runnable action) {
            super(name, description, false);
            this.action = action;
        }

        public void run() {
            this.action.run();
        }

        @Override
        public boolean persistent() {
            return false;
        }

        @Override
        public String display() {
            return "click";
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(false);
        }

        @Override
        public void load(JsonElement element) {
        }
    }

    public static class BlockList extends Setting<Set<String>> {
        public BlockList(String name, String description, String... defaults) {
            super(name, description, new LinkedHashSet<>(List.of(defaults)));
        }

        @Override
        public void reset() {
            this.value.clear();
        }

        @Override
        public String display() {
            int var10000 = this.value.size();
            return var10000 + (this.value.size() == 1 ? " block" : " blocks");
        }

        @Override
        public JsonElement save() {
            JsonArray array = new JsonArray();
            this.value.forEach(array::add);
            return array;
        }

        @Override
        public void load(JsonElement element) {
            this.value.clear();
            element.getAsJsonArray().forEach(e -> this.value.add(e.getAsString()));
        }
    }

    /**
     * Items picked from a list (the same picker as {@link BlockList}, over every item). Ids are saved as
     * "minecraft:diamond". It also reads the old comma-separated text these settings used to be, so saved lists carry over.
     */
    public static class ItemList extends BlockList {
        public ItemList(String name, String description, String... defaults) {
            super(name, description, defaults);
        }

        @Override
        public String display() {
            return this.value.size() + (this.value.size() == 1 ? " item" : " items");
        }

        @Override
        public void load(JsonElement element) {
            if (element.isJsonPrimitive()) {
                this.value.clear();
                for (String token : element.getAsString().split("[,;]")) {
                    String t = token.trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
                    if (!t.isEmpty()) {
                        this.value.add(t.contains(":") ? t : "minecraft:" + t);
                    }
                }
            } else {
                super.load(element);
            }
        }

        /** The picked ids without "minecraft:" (diamond, netherite_ingot...). */
        public List<String> paths() {
            List<String> out = new java.util.ArrayList<>();
            for (String id : this.value) {
                out.add(id.startsWith("minecraft:") ? id.substring(10) : id);
            }
            return out;
        }
    }

    public static class Bool extends Setting<Boolean> {
        public Bool(String name, String description, boolean def) {
            super(name, description, def);
        }

        @Override
        public String display() {
            return this.value ? "ON" : "OFF";
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(this.value);
        }

        @Override
        public void load(JsonElement element) {
            this.value = element.getAsBoolean();
        }
    }

    public static class Choice<E extends Enum<E>> extends Setting<E> {
        private final E[] values;

        public Choice(String name, String description, E def) {
            super(name, description, def);
            this.values = def.getDeclaringClass().getEnumConstants();
        }

        public void cycle() {
            this.value = this.values[(this.value.ordinal() + 1) % this.values.length];
        }

        @Override
        public String display() {
            return this.value.toString();
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(this.value.name());
        }

        @Override
        public void load(JsonElement element) {
            for (E e : this.values) {
                if (e.name().equals(element.getAsString())) {
                    this.value = e;
                }
            }
        }
    }

    public static class Color extends Setting<Integer> {
        public static final int[] PALETTE = new int[]{-8626945, -41860, -10682448, -11684, -10696449, -1, -26052, -1680129};

        public Color(String name, String description, int def) {
            super(name, description, def);
        }

        public void cycle() {
            int i = 0;

            for (int k = 0; k < PALETTE.length; k++) {
                if (PALETTE[k] == this.value) {
                    i = k + 1;
                }
            }

            this.value = PALETTE[i % PALETTE.length];
        }

        @Override
        public String display() {
            return String.format("#%06X", this.value & 16777215);
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(this.value);
        }

        @Override
        public void load(JsonElement element) {
            this.value = element.getAsInt();
        }
    }

    public static class Number extends Setting<Double> {
        public final double min;
        public final double max;
        private double curve = 1.0;

        public Number(String name, String description, double def, double min, double max) {
            super(name, description, def);
            this.min = min;
            this.max = max;
        }

        public Setting.Number curved(double exponent) {
            this.curve = exponent;
            return this;
        }

        public void set(Double value) {
            if (!value.isNaN()) {
                this.value = Math.max(this.min, Math.min(this.max, value));
            }
        }

        public double ratio() {
            if (this.min < 0.0 && this.max > 0.0) {
                double zero = -this.min / (this.max - this.min);
                return this.value >= 0.0
                    ? zero + (1.0 - zero) * Math.pow(this.value / this.max, 1.0 / this.curve)
                    : zero - zero * Math.pow(this.value / this.min, 1.0 / this.curve);
            } else {
                return Math.pow((this.value - this.min) / (this.max - this.min), 1.0 / this.curve);
            }
        }

        public void setRatio(double ratio) {
            double r = Math.max(0.0, Math.min(1.0, ratio));
            if (this.min < 0.0 && this.max > 0.0) {
                double zero = -this.min / (this.max - this.min);
                this.set(r >= zero ? this.max * Math.pow((r - zero) / (1.0 - zero), this.curve) : this.min * Math.pow((zero - r) / zero, this.curve));
            } else {
                this.set(this.min + (this.max - this.min) * Math.pow(r, this.curve));
            }
        }

        @Override
        public String display() {
            double size = Math.abs(this.value);
            return String.format(size >= 100.0 ? "%.0f" : (size > 0.0 && size < 1.0 ? "%.2f" : "%.1f"), this.value);
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(this.value);
        }

        @Override
        public void load(JsonElement element) {
            this.set(element.getAsDouble());
        }
    }

    public static class Text extends Setting<String> {
        public Text(String name, String description, String def) {
            super(name, description, def);
        }

        @Override
        public String display() {
            String var1;
            if (this.value.length() > 14) {
                var1 = this.value;
                var1 = var1.substring(0, 13) + "...";
            } else {
                var1 = this.value;
            }

            return var1;
        }

        @Override
        public JsonElement save() {
            return new JsonPrimitive(this.value);
        }

        @Override
        public void load(JsonElement element) {
            this.value = element.getAsString();
        }
    }
}
