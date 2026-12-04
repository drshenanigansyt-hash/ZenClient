package fr.allan.zenclient.module;

import fr.allan.zenclient.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

public abstract class Module {
    protected static final Minecraft MC = Minecraft.getInstance();
    public final String name;
    public final String description;
    public final Category category;
    public final List<Setting<?>> settings = new ArrayList<>();
    public int keybind = -1;
    public int keyMods;
    public boolean favorite;
    protected boolean restoreOnLoad = true;
    public boolean startsEnabled;
    private boolean active;

    protected void defaultKey(int key) {
        this.keybind = key;
    }

    protected Module(String name, String description, Category category) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    protected <S extends Setting<?>> S add(S setting) {
        this.settings.add(setting);
        return setting;
    }

    public boolean showInList() {
        return true;
    }

    public boolean holdsKey() {
        return false;
    }

    public boolean restoresOnLoad() {
        return this.restoreOnLoad;
    }

    public boolean isActive() {
        return this.active;
    }

    public void toggle() {
        this.setActive(!this.active);
    }

    public void setActive(boolean value) {
        if (value != this.active) {
            this.active = value;
            Modules.noteSwitched(this);
            try {
                if (value) {
                    this.onEnable();
                } else {
                    this.onDisable();
                }
            } catch (OutOfMemoryError e) {
                throw e;
            } catch (Throwable t) {
                fr.allan.zenclient.util.Safe.fail(this, value ? "switching on" : "switching off", t);
            }
        }
    }

    /** Switches off after an error, without letting a second error escape. */
    public void crashOff() {
        if (this.active) {
            this.active = false;
            try {
                this.onDisable();
            } catch (Throwable ignored) {
            }
        }
    }

    public void onEnable() {
    }

    public void onReload() {
    }

    public void onDisable() {
    }

    public String info() {
        return "";
    }

    public void onTick() {
    }
}
