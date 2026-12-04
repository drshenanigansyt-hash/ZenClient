package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.Perf;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;

/**
 * Turns the video settings that cost the most down (and puts yours back when switched off, even after a crash),
 * can lower the render distance by itself while the FPS is low, and times every ZenClient module to find a slow one.
 */
public class Optimizer extends Module {
    private static final Path SAVED = FabricLoader.getInstance().getConfigDir().resolve("zenclient/optimizer_restore.json");

    private final Setting.Choice<Level> level = this.add(new Setting.Choice<>("Level", "How much to turn down (Potato for very weak PCs)", Level.STRONG));
    private final Setting.Number distance = this.add(new Setting.Number("Render distance", "Chunks to render while the Optimizer is on", 6.0, 2.0, 16.0));
    private final Setting.Bool adaptive = this.add(new Setting.Bool("Adaptive distance", "Lower the render distance by itself when the FPS stays under Target FPS, raise it back when it's fine", true));
    private final Setting.Number target = this.add(new Setting.Number("Target FPS", "FPS the adaptive distance aims for", 40.0, 15.0, 144.0));
    private final Setting.Bool heavyOff = this.add(new Setting.Bool("Pause heavy modules", "While on, turn off ZenClient's world-scanning modules (Block Search, X-Ray, Base Finder, Sus Chunks...) and turn them back on after", false));
    private final Setting.Action check = this.add(new Setting.Action("Lag check", "Times the game and every ZenClient module for 5 seconds and tells you what is slow", this::startCheck));

    private static final String[] HEAVY = {"Block Search", "X-Ray", "Base Finder", "Sus Chunks", "Cave Finder", "Hole ESP", "Tunnel ESP",
        "New Chunks", "Light Overlay", "Explored Map", "Leak Finder", "Seed Diff", "Seed World", "Storage ESP", "Stash Finder", "Spawner Finder",
        "Structure Detector", "Breadcrumbs", "Damage Numbers", "Radar"};

    private final java.util.List<String> paused = new java.util.ArrayList<>();
    private int checkTicks = -1;
    private long fpsSum;
    private int fpsSamples;
    private int currentDistance;
    private String infoText = "";

    public Optimizer() {
        super("Optimizer", "More FPS: turns down the video settings that cost the most (yours come back when you switch it off), lowers the render distance by itself when the FPS is low, and Lag check finds a slow module.", Category.RENDER);
    }

    /** Switched on while the game was still starting (config load): the video options don't exist yet. */
    private boolean pending;

    @Override
    public void onEnable() {
        Options o = MC.options;
        if (o == null) {
            this.pending = true; // applied on the first tick, once Minecraft has its options
            return;
        }
        this.pending = false;
        if (!Files.exists(SAVED)) {
            this.saveOriginal(o);
        }
        this.apply(o);
        this.currentDistance = this.distance.get().intValue();
        if (this.heavyOff.get()) {
            for (Module m : Modules.ALL) {
                if (m.isActive() && List.of(HEAVY).contains(m.name)) {
                    m.setActive(false);
                    this.paused.add(m.name);
                }
            }
        }
        this.say(Lang.f("Optimizer on (%s). Switch it off to get your settings back.", Lang.t(this.level.get().toString())));
        if (!FabricLoader.getInstance().isModLoaded("sodium")) {
            this.say(Lang.t("Tip: Sodium (on Modrinth) gives far more FPS than any setting; ZenClient works with it."));
        }
    }

    @Override
    public void onDisable() {
        if (this.pending || MC.options == null) {
            this.pending = false;
            return;
        }
        this.restore();
        for (Module m : Modules.ALL) {
            if (this.paused.contains(m.name) && !m.isActive()) {
                m.setActive(true);
            }
        }
        this.paused.clear();
        this.infoText = "";
    }

    @Override
    public void onReload() {
        // a crash or quit with the Optimizer on left your settings turned down: put them back unless it starts on again
        if (!this.isActive() && MC.options != null && Files.exists(SAVED)) {
            this.restore();
        }
    }

    private void apply(Options o) {
        Level l = this.level.get();
        o.graphicsPreset().set(GraphicsPreset.FAST);
        set(o.renderDistance(), this.distance.get().intValue());
        set(o.simulationDistance(), Math.min(this.distance.get().intValue(), l == Level.LIGHT ? 8 : 5));
        o.cloudStatus().set(CloudStatus.OFF);
        o.particles().set(l == Level.LIGHT ? ParticleStatus.DECREASED : ParticleStatus.MINIMAL);
        o.entityShadows().set(false);
        o.ambientOcclusion().set(l == Level.LIGHT);
        set(o.biomeBlendRadius(), 0);
        set(o.weatherRadius(), 3);
        set(o.chunkSectionFadeInTime(), 0.0);
        set(o.menuBackgroundBlurriness(), 0);
        o.improvedTransparency().set(false);
        o.cutoutLeaves().set(false);
        o.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NONE);
        o.enableVsync().set(false);
        o.inactivityFpsLimit().set(InactivityFpsLimit.AFK);
        if (l != Level.LIGHT) {
            set(o.entityDistanceScaling(), l == Level.POTATO ? 0.5 : 0.75);
            o.vignette().set(false);
        }
        if (l == Level.POTATO) {
            set(o.mipmapLevels(), 0);
            o.bobView().set(false);
        }
        o.save();
    }

    private static <T> void set(OptionInstance<T> option, T value) {
        try {
            option.set(value);
        } catch (RuntimeException ignored) {
            // out of this option's range on this game: keep it
        }
    }

    private void saveOriginal(Options o) {
        JsonObject j = new JsonObject();
        j.addProperty("preset", o.graphicsPreset().get().name());
        j.addProperty("render", o.renderDistance().get());
        j.addProperty("simulation", o.simulationDistance().get());
        j.addProperty("clouds", o.cloudStatus().get().name());
        j.addProperty("particles", o.particles().get().name());
        j.addProperty("shadows", o.entityShadows().get());
        j.addProperty("ao", o.ambientOcclusion().get());
        j.addProperty("biomeBlend", o.biomeBlendRadius().get());
        j.addProperty("weather", o.weatherRadius().get());
        j.addProperty("fade", o.chunkSectionFadeInTime().get());
        j.addProperty("blur", o.menuBackgroundBlurriness().get());
        j.addProperty("transparency", o.improvedTransparency().get());
        j.addProperty("leaves", o.cutoutLeaves().get());
        j.addProperty("chunkUpdates", o.prioritizeChunkUpdates().get().name());
        j.addProperty("vsync", o.enableVsync().get());
        j.addProperty("inactive", o.inactivityFpsLimit().get().name());
        j.addProperty("entityDistance", o.entityDistanceScaling().get());
        j.addProperty("vignette", o.vignette().get());
        j.addProperty("mipmaps", o.mipmapLevels().get());
        j.addProperty("bob", o.bobView().get());
        try {
            Files.createDirectories(SAVED.getParent());
            Files.writeString(SAVED, new Gson().toJson(j), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private void restore() {
        if (!Files.exists(SAVED)) {
            return;
        }
        Options o = MC.options;
        try {
            JsonObject j = new Gson().fromJson(Files.readString(SAVED, StandardCharsets.UTF_8), JsonObject.class);
            GraphicsPreset preset = GraphicsPreset.valueOf(j.get("preset").getAsString());
            if (preset != GraphicsPreset.CUSTOM) {
                o.graphicsPreset().set(preset);
            }
            set(o.renderDistance(), j.get("render").getAsInt());
            set(o.simulationDistance(), j.get("simulation").getAsInt());
            o.cloudStatus().set(CloudStatus.valueOf(j.get("clouds").getAsString()));
            o.particles().set(ParticleStatus.valueOf(j.get("particles").getAsString()));
            o.entityShadows().set(j.get("shadows").getAsBoolean());
            o.ambientOcclusion().set(j.get("ao").getAsBoolean());
            set(o.biomeBlendRadius(), j.get("biomeBlend").getAsInt());
            set(o.weatherRadius(), j.get("weather").getAsInt());
            set(o.chunkSectionFadeInTime(), j.get("fade").getAsDouble());
            set(o.menuBackgroundBlurriness(), j.get("blur").getAsInt());
            o.improvedTransparency().set(j.get("transparency").getAsBoolean());
            o.cutoutLeaves().set(j.get("leaves").getAsBoolean());
            o.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.valueOf(j.get("chunkUpdates").getAsString()));
            o.enableVsync().set(j.get("vsync").getAsBoolean());
            o.inactivityFpsLimit().set(InactivityFpsLimit.valueOf(j.get("inactive").getAsString()));
            set(o.entityDistanceScaling(), j.get("entityDistance").getAsDouble());
            o.vignette().set(j.get("vignette").getAsBoolean());
            set(o.mipmapLevels(), j.get("mipmaps").getAsInt());
            o.bobView().set(j.get("bob").getAsBoolean());
            o.save();
            Files.deleteIfExists(SAVED);
        } catch (Exception e) {
            this.say(Lang.t("Could not put all your video settings back; check them in Options."));
            try {
                Files.deleteIfExists(SAVED);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onTick() {
        if (this.pending && MC.options != null) {
            this.onEnable();
        }
        if (this.checkTicks >= 0) {
            if (--this.checkTicks < 0) {
                this.report();
            }
        }
        if (MC.level == null || !this.adaptive.get()) {
            return;
        }
        this.fpsSum += MC.getFps();
        this.fpsSamples++;
        if (this.fpsSamples < 100) { // decide every 5 seconds
            return;
        }
        int fps = (int)(this.fpsSum / this.fpsSamples);
        this.fpsSum = 0L;
        this.fpsSamples = 0;
        int max = this.distance.get().intValue();
        int t = this.target.get().intValue();
        int d = this.currentDistance;
        if (fps < t && d > 2) {
            d--;
        } else if (fps > t * 1.4 && d < max) {
            d++;
        }
        if (d != this.currentDistance) {
            this.currentDistance = d;
            set(MC.options.renderDistance(), d);
        }
        this.infoText = d + " ch";
    }

    @Override
    public String info() {
        return this.infoText;
    }

    private void startCheck() {
        if (MC.player == null) {
            return;
        }
        Perf.begin();
        this.checkTicks = 100;
        this.say(Lang.t("Lag check: play normally for 5 seconds..."));
    }

    private void report() {
        double fps = MC.getFps();
        List<Perf.Entry> list = Perf.end();
        double zen = 0.0;
        for (Perf.Entry e : list) {
            zen += e.msPerSecond();
        }
        // a frame budget: ms per second of play spent in ZenClient, as a share of the whole second
        this.say(Lang.f("Lag check: %d FPS. ZenClient used %.0f ms per second (%.1f%%).", Math.round(fps), zen, zen / 10.0));
        int shown = 0;
        for (Perf.Entry e : list) {
            if (shown >= 5 || e.msPerSecond() < 2.0) {
                break;
            }
            this.say(String.format("  %s: %.0f ms/s", e.name(), e.msPerSecond()));
            shown++;
        }
        if (zen < 50.0) {
            this.say(Lang.t("ZenClient is not what makes it slow."));
        } else if (!list.isEmpty()) {
            this.say(Lang.f("Turn off %s (or lower its range) for more FPS.", list.get(0).name()));
        }
        long maxMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        String gpu = "?";
        try {
            gpu = RenderSystem.getDevice().getRenderer();
        } catch (Throwable ignored) {
        }
        this.say(Lang.f("Memory given to the game: %d MB. Graphics: %s", maxMb, gpu));
        if (maxMb < 2500L) {
            this.say(Lang.t("Give the game 4 GB of memory in the launcher (Java settings / RAM), under 2.5 GB it stutters a lot."));
        }
        String g = gpu.toLowerCase();
        if (g.contains("intel") || g.contains("microsoft basic") || g.contains("gdi generic") || g.contains("llvmpipe")) {
            this.say(Lang.t("The game is on a weak or fallback graphics chip. If the PC has an NVIDIA/AMD card, set javaw.exe to it in Windows Graphics settings, and update the graphics driver."));
        }
        if (!FabricLoader.getInstance().isModLoaded("sodium")) {
            this.say(Lang.t("No Sodium: add Sodium (and Lithium, FerriteCore) from Modrinth for 2-5x FPS."));
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Optimizer] " + text), false);
        }
    }

    public enum Level {
        LIGHT("Light"),
        STRONG("Strong"),
        POTATO("Potato");

        private final String label;

        Level(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
