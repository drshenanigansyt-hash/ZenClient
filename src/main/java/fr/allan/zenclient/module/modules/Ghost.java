package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.InputConstants;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.CompanionBridge;
import fr.allan.zenclient.util.PanicState;

public class Ghost extends Module {

    public final Setting.Bool killDiscord = this.add(new Setting.Bool(
            "Kill Discord presence",
            "Force Discord Rich Presence off while Ghost is active.",
            true));

    public final Setting.Bool killCompanion = this.add(new Setting.Bool(
            "Kill companion server",
            "Shut the localhost Companion HTTP server off — no open port.",
            true));

    public final Setting.Bool silenceWatermark = this.add(new Setting.Bool(
            "Silence watermark",
            "Hide the ZenClient watermark overlay.",
            true));

    public final Setting.Bool silenceNotifs = this.add(new Setting.Bool(
            "Silence notifications",
            "Swallow toast notifications and chat prints from modules.",
            true));

    public final Setting.Bool silenceLogo = this.add(new Setting.Bool(
            "Silence title art",
            "Skip the neon title-screen effects and the start-up intro.",
            true));

    public final Setting.Bool hideFromList = this.add(new Setting.Bool(
            "Hide from module list",
            "Hide Ghost itself from the on-screen module list.",
            true));

    public final Setting.Bool panic = this.add(new Setting.Bool(
            "Panic on key",
            "Hold the module's keybind to hide every HUD overlay (screenshare / alt-tab safe).",
            true));

    private boolean panicked = false;

    public Ghost() {
        super("Ghost", "Streaming privacy: silence overlays, kill Discord presence and the Companion port, hold-to-panic hides the whole HUD.", Category.UTILITY);
    }

    @Override
    public boolean showInList() {
        return !this.hideFromList.get();
    }

    @Override
    public void onEnable() {
        this.applyKills(true);
    }

    @Override
    public void onReload() {
        if (this.isActive()) this.applyKills(true);
    }

    @Override
    public void onDisable() {
        this.applyKills(false);
        if (this.panicked) {
            this.panicked = false;
            this.applyPanic(false);
        }
    }

    @Override
    public void onTick() {
        if (!this.panic.get() || this.keybind < 0) return;
        boolean down = InputConstants.isKeyDown(MC.getWindow(), this.keybind);
        if (down != this.panicked) {
            this.panicked = down;
            this.applyPanic(this.panicked);
        }
    }

    private void applyKills(boolean on) {
        if (this.killDiscord.get() && Modules.discordPresence != null) {
            if (on && Modules.discordPresence.isActive()) Modules.discordPresence.setActive(false);
        }
        CompanionBridge.setDesired(!on || !this.killCompanion.get());
        if (this.silenceWatermark.get() && Modules.watermark != null) {
            if (on && Modules.watermark.isActive()) Modules.watermark.setActive(false);
        }
    }

    private void applyPanic(boolean on) {
        if (MC != null) MC.execute(() -> this.togglePanicTargets(on));
    }

    private void togglePanicTargets(boolean hide) {
        PanicState.apply(hide,
                Modules.watermark,
                Modules.moduleList,
                Modules.keystrokes,
                Modules.radar,
                Modules.armorHud,
                Modules.infoHud,
                Modules.combatHud,
                Modules.crosshair,
                Modules.compass,
                Modules.healthBar,
                Modules.fpsGraph,
                Modules.notifications);
    }

    public static boolean isGhost() {
        return Modules.ghost != null && Modules.ghost.isActive();
    }

    public static boolean shouldSilenceNotifs() {
        return Modules.ghost != null && Modules.ghost.isActive() && Modules.ghost.silenceNotifs.get();
    }

    public static boolean shouldSilenceWatermark() {
        return Modules.ghost != null && Modules.ghost.isActive() && Modules.ghost.silenceWatermark.get();
    }

    public static boolean shouldSilenceTitleArt() {
        return Modules.ghost != null && Modules.ghost.isActive() && Modules.ghost.silenceLogo.get();
    }
}
