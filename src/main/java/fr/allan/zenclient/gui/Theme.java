package fr.allan.zenclient.gui;

import com.google.gson.JsonObject;

public class Theme {
    public String name = "zenith";
    public int dim = -2013265920;
    public int panel = -266988768;
    public int header = -14410182;
    public int headerText = -1;
    public int text = -1513739;
    public int textDim = -7567448;
    public int accent = -8626945;
    public int accent2 = -53609;
    public int hover = 872415231;
    public int settingBg = -14870224;
    public int track = -13752248;
    public int border = -12962984;

    public void copyFrom(Theme o) {
        this.dim = o.dim;
        this.panel = o.panel;
        this.header = o.header;
        this.headerText = o.headerText;
        this.text = o.text;
        this.textDim = o.textDim;
        this.accent = o.accent;
        this.accent2 = o.accent2;
        this.hover = o.hover;
        this.settingBg = o.settingBg;
        this.track = o.track;
        this.border = o.border;
    }

    public static Theme fromJson(String fileName, JsonObject json) {
        Theme t = new Theme();
        t.name = json.has("name") ? json.get("name").getAsString() : fileName;
        t.dim = color(json, "dim", t.dim);
        t.panel = color(json, "panel", t.panel);
        t.header = color(json, "header", t.header);
        t.headerText = color(json, "headerText", t.headerText);
        t.text = color(json, "text", t.text);
        t.textDim = color(json, "textDim", t.textDim);
        t.accent = color(json, "accent", t.accent);
        t.accent2 = color(json, "accent2", t.accent2);
        t.hover = color(json, "hover", t.hover);
        t.settingBg = color(json, "settingBg", t.settingBg);
        t.track = color(json, "track", t.track);
        t.border = color(json, "border", t.border);
        return t;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("name", this.name);
        o.addProperty("dim", hex(this.dim));
        o.addProperty("panel", hex(this.panel));
        o.addProperty("header", hex(this.header));
        o.addProperty("headerText", hex(this.headerText));
        o.addProperty("text", hex(this.text));
        o.addProperty("textDim", hex(this.textDim));
        o.addProperty("accent", hex(this.accent));
        o.addProperty("accent2", hex(this.accent2));
        o.addProperty("hover", hex(this.hover));
        o.addProperty("settingBg", hex(this.settingBg));
        o.addProperty("track", hex(this.track));
        o.addProperty("border", hex(this.border));
        return o;
    }

    private static String hex(int argb) {
        return String.format("#%08X", argb);
    }

    private static int color(JsonObject json, String key, int fallback) {
        if (!json.has(key)) {
            return fallback;
        }

        try {
            String s = json.get(key).getAsString().trim();
            if (s.startsWith("#")) {
                s = s.substring(1);
            }

            long v = Long.parseLong(s, 16);
            return s.length() <= 6 ? (int)(4278190080L | v) : (int)v;
        } catch (RuntimeException var6) {
            return fallback;
        }
    }
}
