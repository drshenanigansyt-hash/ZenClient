package fr.allan.zenclient.gui;

/** The whole look of the menu (Theme > Interface style). Each one has its own colours, corners, fonts and layout touches. */
public enum UiStyle {
    ZEN("Zen", 0xFF3DBBFF),
    AURORA("Aurora Glass", 0xFF38B6FF),
    TERMINAL("Terminal", 0xFF5CF2C4),
    DAYLIGHT("Daylight", 0xFF2563EB),
    EMBER("Ember", 0xFFFF8A5C),
    NEBULA("Nebula", 0xFFB98CFF),
    SAKURA("Sakura", 0xFFE85D8F),
    FOREST("Forest", 0xFF7BD88F),
    OCEAN("Ocean", 0xFF2DD4BF),
    MONO("Mono", 0xFFFFFFFF),
    SYNTHWAVE("Synthwave", 0xFFFF4FD8),
    CRIMSON("Crimson", 0xFFFF3B4E),
    VELVET("Velvet", 0xFF7C5CFF),
    HALO("Halo", 0xFF38C6FF),
    SILK("Silk", 0xFFFF8FB3),
    FROST("Frost", 0xFF7FD0FF),
    OBSIDIAN("Obsidian", 0xFFE8C98A),
    LUMEN("Lumen", 0xFF3DF5C8),
    // "signature" styles: each one has its own trick
    ORBIT("Orbit", 0xFF4FB6FF),
    DECK("Deck", 0xFFFF5CB8),
    PULSE("Pulse", 0xFF3DF5B0),
    PRESETS("Presets", 0xFF9B7BFF),
    TILT("Spotlight Tilt", 0xFF7CC8FF),
    PREVIEW("Live Preview", 0xFF5B9DFF),
    ISLAND("Island", 0xFF5EE0FF),
    FOCUS("Focus", 0xFFB08CFF),
    // V151: see-through frosted panel with a liquid rim (the blurred world shows through)
    LIQUID("Liquid Glass", 0xFF7FE3FF);

    public boolean light() {
        return this == DAYLIGHT || this == SAKURA;
    }

    /** Card columns when modules show as cards (0 = rows, the user's grid button then gives 2). */
    public int cols() {
        return switch (this) {
            case AURORA, FROST, LUMEN, DECK, TILT, LIQUID -> 3;
            case HALO, PULSE -> 2;
            default -> 0;
        };
    }

    /** 0 = sidebar, 1 = icon rail, 2 = top tabs with a sliding pill, 3 = top tabs with a glowing underline, 4 = category ring. */
    public int nav() {
        return switch (this) {
            case AURORA, FROST, LIQUID -> 1;
            case HALO, ISLAND -> 2;
            case LUMEN -> 3;
            case ORBIT -> 4;
            default -> 0;
        };
    }

    public boolean tabs() {
        return this.nav() == 2 || this.nav() == 3;
    }

    public final String label;
    public final int accent;

    UiStyle(String label, int accent) {
        this.label = label;
        this.accent = accent;
    }
}
