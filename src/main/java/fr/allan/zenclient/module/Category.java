package fr.allan.zenclient.module;

public enum Category {
    RENDER("Render"),
    CAMERA("Camera"),
    HUD("HUD"),
    TRAINING("Training"),
    BUILD("Build"),
    STYLE("Style"),
    COMBAT("Combat"),
    UTILITY("Utility"),
    MOVEMENT("Movement"),
    BEDWARS("Bed Wars");

    public final String title;

    Category(String title) {
        this.title = title;
    }
}
