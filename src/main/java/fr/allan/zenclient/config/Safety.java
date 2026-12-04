package fr.allan.zenclient.config;

public final class Safety {
    private static boolean on = true;

    private Safety() {
    }

    public static boolean isOn() {
        return on;
    }

    public static void set(boolean value) {
        on = value;
    }
}
