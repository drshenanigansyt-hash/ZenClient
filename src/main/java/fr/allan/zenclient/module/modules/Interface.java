package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.AchievementsScreen;
import fr.allan.zenclient.gui.HudEditorScreen;
import fr.allan.zenclient.gui.ServerHistoryScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Updater;
import fr.allan.zenclient.util.ZenSounds;

public class Interface extends Module {
    private final Setting.Bool startupAnimation = this.add(
        new Setting.Bool(
            "Start-up animation", "A boot sequence over the game's loading screen: the logo flies together, a boot log types itself, an energy bar fills", true
        )
    );
    private final Setting.Choice<Interface.MenuStyle> menuStyle = this.add(
        new Setting.Choice<>(
            "Menu style",
            "Which menu Right Shift opens: the classic one, or the Library (module cards and a settings panel, like the Companion window). Tab switches between them",
            Interface.MenuStyle.CLASSIC
        )
    );
    private final Setting.Bool startupSound = this.add(new Setting.Bool("Start-up sound", "A short chime when the title screen first shows", true));
    private final Setting.Bool startupIntro = this.add(
        new Setting.Bool("Start-up intro", "A short warp-tunnel intro with ZenClient's start-up report before the title screen first shows (click to skip)", true)
    );
    private final Setting.Bool titleScreen = this.add(
        new Setting.Bool("Title screen", "A synthwave scene and the neon logo on the title screen and the menus", true)
    );
    private final Setting.Bool seasons = this.add(
        new Setting.Bool("Seasonal touches", "Snow in winter, embers at Halloween, fireflies in summer on the title screen", true)
    );
    private final Setting.Bool welcome = this.add(new Setting.Bool("Greeting", "Say hello under the logo, depending on the time of day", true));
    private final Setting.Bool tips = this.add(new Setting.Bool("Tips", "Show a tip about ZenClient under the logo", true));
    private final Setting.Bool whatsNew = this.add(new Setting.Bool("What's new", "After an update, show what changed", true));
    private final Setting.Bool menuAnimations = this.add(
        new Setting.Bool("Menu animations", "The menu opens with a zoom and a glitch, cards come in one after another, switches bounce", true)
    );
    private final Setting.Bool uiSounds = this.add(new Setting.Bool("Interface sounds", "Soft clicks and swooshes in the menu", true));
    private final Setting.Choice<ZenSounds.Pack> soundPack = this.add(
        new Setting.Choice<>("Sound pack", "How the interface sounds: neon synth, soft tones, 8-bit or the game's own clicks", ZenSounds.Pack.NEON)
    );
    private final Setting.Bool menuMusic = this.add(
        new Setting.Bool("Menu music", "A synthwave loop on the title screen and the menus, in place of the game's menu music", true)
    );
    private final Setting.Bool toggleSounds = this.add(
        new Setting.Bool("Toggle sounds", "A rising note when a module switches on, a falling one when it switches off", true)
    );
    private final Setting.Bool customCursor = this.add(new Setting.Bool("Custom cursor", "A neon mouse pointer in the menu", true));
    private final Setting.Bool lastServer = this.add(
        new Setting.Bool("Last server button", "Buttons on the title screen to join the last server again and to see the servers you joined", true)
    );
    private final Setting.Choice<Interface.MenuBackground> menuBackground = this.add(
        new Setting.Choice<>("Menu background", "What is behind the title screen and the menus", Interface.MenuBackground.CYBERSPACE)
    );
    private final Setting.Bool interactiveBackground = this.add(
        new Setting.Bool("Interactive background", "The background follows the mouse, its points gather around the cursor and a click sends a shock wave", true)
    );
    private final Setting.Bool neonButtons = this.add(
        new Setting.Bool("Neon buttons", "The buttons and sliders of the game in the neon style of the menus", true)
    );
    private final Setting.Bool menuTransitions = this.add(new Setting.Bool("Menu transitions", "A scan line uncovers each new menu, with a short glitch", true));
    private final Setting.Bool loadingAnimation = this.add(
        new Setting.Bool("Loading animation", "A warp tunnel and a progress ring on the loading screens; hold the click to go faster", true)
    );
    private final Setting.Number loadingHold = this.add(
        new Setting.Number(
            "Loading hold",
            "Least seconds the loading animation keeps playing once the world is ready. It then goes on (3 seconds at most) until the game stops stuttering, flashes, and reveals the world (0 = off)",
            1.0,
            0.0,
            3.0
        )
    );
    private final Setting.Action serverHistory = this.add(
        new Setting.Action("Server history", "The servers you joined, with the time spent on each", () -> MC.setScreen(new ServerHistoryScreen(MC.screen)))
    );
    private final Setting.Bool autoUpdate = this.add(
        new Setting.Bool("Auto update", "When a newer ZenClient jar appears in the update folder, install it when you close the game", true)
    );
    private final Setting.Text updateFolder = this.add(
        new Setting.Text("Update folder", "Folders to watch for a newer ZenClient jar, separated by ; (%USERPROFILE% works)", "%USERPROFILE%\\ZenClientUpdates")
    );
    private final Setting.Action checkUpdate = this.add(new Setting.Action("Check for update", "Look in the update folder now", Updater::checkAsync));
    private final Setting.Bool neonHotbar = this.add(new Setting.Bool("Neon hotbar", "A glass hotbar whose selection frame slides from slot to slot", true));
    private final Setting.Bool animatedInventory = this.add(
        new Setting.Bool(
            "Animated inventory", "In inventories and chests the highlight glides from slot to slot, and a scan line uncovers the screen when it opens", true
        )
    );
    private final Setting.Bool pauseScreen = this.add(new Setting.Bool("Pause screen", "The neon logo and a summary of the session on the pause menu", true));
    private final Setting.Bool pauseBackground = this.add(
        new Setting.Bool(
            "Pause backdrop",
            "A dark tinted backdrop with scan lines, a grid and drifting lights, and a glass panel with running lights behind the pause menu",
            true
        )
    );
    private final Setting.Bool styledWidgets = this.add(
        new Setting.Bool("Styled widgets", "Lists, text boxes, check boxes, tabs and scroll bars in the neon style, in every menu", true)
    );
    private final Setting.Bool menuBackdrop = this.add(
        new Setting.Bool(
            "Menu backdrop",
            "The dark tinted backdrop with scan lines and a grid behind the menus you open in a world (options, advancements, statistics...)",
            true
        )
    );
    private final Setting.Bool styledHud = this.add(
        new Setting.Bool("Styled HUD", "The chat, the player list, the scoreboard, boss bars, the experience bar and the pop-ups in the neon style", true)
    );
    private final Setting.Bool deathScreen = this.add(new Setting.Bool("Death screen", "Show where you died, with red edges", true));
    private final Setting.Bool connectingScreen = this.add(
        new Setting.Bool("Connecting screen", "The logo, a spinner and the time spent while joining a server", true)
    );
    private final Setting.Bool reconnectButton = this.add(new Setting.Bool("Reconnect button", "A button to join the server again after a disconnection", true));
    private final Setting.Bool autoReconnect = this.add(
        new Setting.Bool("Auto reconnect", "Join again by itself after a countdown (gives up after 5 tries in a row)", false)
    );
    private final Setting.Number reconnectDelay = this.add(new Setting.Number("Reconnect delay", "Seconds before joining again by itself", 5.0, 2.0, 60.0));
    private final Setting.Bool inventoryBlur = this.add(new Setting.Bool("Inventory blur", "Blur the world behind inventories and chests", true));
    private final Setting.Bool themedTooltips = this.add(new Setting.Bool("Themed tooltips", "Tooltips in the colours of the menu theme", true));
    private final Setting.Bool sessionRecap = this.add(
        new Setting.Bool("Session recap", "After you leave a world or a server, show what you did in that session", true)
    );
    private final Setting.Action achievements = this.add(
        new Setting.Action("Achievements", "See the ZenClient achievements you have unlocked", () -> MC.setScreen(new AchievementsScreen(MC.screen)))
    );
    private final Setting.Bool hudFont = this.add(new Setting.Bool("HUD font", "A squared pixel font for the text of the HUD elements", false));
    private final Setting.Action editHud = this.add(
        new Setting.Action(
            "Edit HUD layout",
            "Move each HUD element with the mouse, resize it with the wheel, right click to put it back",
            () -> MC.setScreen(new HudEditorScreen(MC.screen))
        )
    );

    public Interface() {
        super("Interface", "The start-up screen, the title screen and the look of the game around the modules.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    public boolean startupAnimation() {
        return this.isActive() && (Boolean)this.startupAnimation.get();
    }

    public boolean startupSound() {
        return this.isActive() && (Boolean)this.startupSound.get();
    }

    /** Not tied to the module being on: the menu style is a plain preference. */
    public boolean libraryMenu() {
        return this.menuStyle.get() == Interface.MenuStyle.LIBRARY;
    }

    public void setLibraryMenu(boolean library) {
        this.menuStyle.set(library ? Interface.MenuStyle.LIBRARY : Interface.MenuStyle.CLASSIC);
    }

    public boolean startupIntro() {
        return this.isActive() && (Boolean)this.startupIntro.get();
    }

    public boolean titleScreen() {
        return this.isActive() && (Boolean)this.titleScreen.get();
    }

    public boolean seasons() {
        return this.isActive() && (Boolean)this.seasons.get();
    }

    public boolean welcome() {
        return this.isActive() && (Boolean)this.welcome.get();
    }

    public boolean tips() {
        return this.isActive() && (Boolean)this.tips.get();
    }

    public boolean whatsNew() {
        return this.isActive() && (Boolean)this.whatsNew.get();
    }

    public boolean menuAnimations() {
        return this.isActive() && (Boolean)this.menuAnimations.get();
    }

    public boolean uiSounds() {
        return this.isActive() && (Boolean)this.uiSounds.get();
    }

    public ZenSounds.Pack soundPack() {
        return this.soundPack.get();
    }

    public boolean menuMusic() {
        return this.isActive() && (Boolean)this.menuMusic.get();
    }

    public boolean toggleSounds() {
        return this.isActive() && (Boolean)this.toggleSounds.get();
    }

    public boolean customCursor() {
        return this.isActive() && (Boolean)this.customCursor.get();
    }

    public boolean lastServer() {
        return this.isActive() && (Boolean)this.lastServer.get();
    }

    public boolean pauseScreen() {
        return this.isActive() && (Boolean)this.pauseScreen.get();
    }

    public boolean deathScreen() {
        return this.isActive() && (Boolean)this.deathScreen.get();
    }

    public boolean connectingScreen() {
        return this.isActive() && (Boolean)this.connectingScreen.get();
    }

    public boolean reconnectButton() {
        return this.isActive() && (Boolean)this.reconnectButton.get();
    }

    public boolean autoReconnect() {
        return this.isActive() && (Boolean)this.autoReconnect.get();
    }

    public int reconnectDelay() {
        return ((Double)this.reconnectDelay.get()).intValue();
    }

    public boolean inventoryBlur() {
        return this.isActive() && (Boolean)this.inventoryBlur.get();
    }

    public boolean themedTooltips() {
        return this.isActive() && (Boolean)this.themedTooltips.get();
    }

    public boolean sessionRecap() {
        return this.isActive() && (Boolean)this.sessionRecap.get();
    }

    public Interface.MenuBackground menuBackground() {
        return this.menuBackground.get();
    }

    public boolean interactiveBackground() {
        return this.isActive() && (Boolean)this.interactiveBackground.get();
    }

    public boolean neonButtons() {
        return this.isActive() && (Boolean)this.neonButtons.get();
    }

    public boolean menuTransitions() {
        return this.isActive() && (Boolean)this.menuTransitions.get();
    }

    public long loadingHold() {
        return this.loadingAnimation() ? Math.round((Double)this.loadingHold.get() * 1000.0) : 0L;
    }

    public boolean autoUpdate() {
        return (Boolean)this.autoUpdate.get();
    }

    public String updateFolder() {
        return (String)this.updateFolder.get();
    }

    public boolean styledWidgets() {
        return this.isActive() && (Boolean)this.styledWidgets.get();
    }

    public boolean styledHud() {
        return this.isActive() && (Boolean)this.styledHud.get();
    }

    public boolean menuBackdrop() {
        return this.isActive() && (Boolean)this.menuBackdrop.get();
    }

    public boolean pauseBackground() {
        return this.isActive() && (Boolean)this.pauseBackground.get();
    }

    public boolean neonHotbar() {
        return this.isActive() && (Boolean)this.neonHotbar.get();
    }

    public boolean animatedInventory() {
        return this.isActive() && (Boolean)this.animatedInventory.get();
    }

    public boolean loadingAnimation() {
        return this.isActive() && (Boolean)this.loadingAnimation.get();
    }

    public boolean hudFont() {
        return this.isActive() && (Boolean)this.hudFont.get();
    }

    public enum MenuStyle {
        CLASSIC("Classic"),
        LIBRARY("Library");

        private final String label;

        MenuStyle(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public enum MenuBackground {
        CYBERSPACE("Cyberspace"),
        SYNTHWAVE("Synthwave"),
        SCREENSHOTS("Your screenshots");

        private final String label;

        MenuBackground(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
