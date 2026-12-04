package fr.allan.zenclient.module.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.koan.KoanLink;
import fr.allan.zenclient.koan.KoanVoice;
import fr.allan.zenclient.koan.wire.HubProtocol;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.bedwars.Bedwars;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Koan, ZenClient's assistant: ask it anything about what you are doing and it answers (and speaks, with the hub's
 * Windows voice). It goes through the same Prismatica hub as Prismatica's ARCHI, so the hub's AI settings (Gemini key or
 * Ollama) serve both. The question and a short report on your situation go to the hub, and from there to Google when the
 * hub uses Gemini.
 */
public class Koan extends Module {
    private static final String BUILT_IN_HUB = "147.185.221.218:37535";
    private static final long ANSWER_WAIT_MS = 45000L;
    private final Setting.Text name = this.add(new Setting.Text("Name", "What the assistant is called (the AI uses it too)", "Koan"));
    private final Setting.Text hub = this.add(new Setting.Text("Hub", "Hub address (host:port). Empty: the same hub as Prismatica", ""));
    private final Setting.Bool voice = this.add(new Setting.Bool("Voice", "Answers are spoken with the hub's voice", true));
    private final Setting.Bool chat = this.add(new Setting.Bool("Copy to chat", "Also write each answer in your chat (only you see it)", false));
    private final Setting.Action askNow = this.add(new Setting.Action("Ask", "Open the question box", () -> MC.setScreen(new fr.allan.zenclient.koan.KoanScreen())));
    private final KoanLink link = new KoanLink();
    private final ArrayDeque<String> history = new ArrayDeque<>();
    private boolean asking;
    private int askId = -1;
    private long askedAt;
    private String question = "";
    private int voiceRequest;
    private Line waiting;
    private Line line;

    private record Line(String text, boolean failure, long at, long revealMs) {
    }

    public Koan() {
        super("Koan", "ZenClient's AI assistant: ask anything about what you are doing. It goes through the Prismatica hub, like ARCHI.", Category.UTILITY);
    }

    public String assistantName() {
        String n = ((String)this.name.get()).replaceAll("\\p{Cntrl}", "").strip();
        return n.isEmpty() ? "Koan" : n.length() > 16 ? n.substring(0, 16) : n;
    }

    /** The hub to use: this module's setting, else Prismatica's own setting, else Prismatica's built-in address. */
    String hubAddress() {
        String own = ((String)this.hub.get()).strip();
        if (!own.isEmpty()) {
            return own;
        }
        try {
            Path cfg = FabricLoader.getInstance().getConfigDir().resolve("prismatica.json");
            if (Files.isRegularFile(cfg)) {
                JsonObject o = JsonParser.parseString(Files.readString(cfg)).getAsJsonObject();
                if (o.has("hub") && !o.get("hub").getAsString().isBlank()) {
                    return o.get("hub").getAsString().strip();
                }
            }
        } catch (Exception ignored) {
        }
        return BUILT_IN_HUB;
    }

    public KoanLink link() {
        return this.link;
    }

    // ------------------------------------------------------------------ the Prismatica path
    // The hub keeps one link per account and drops the older one when a second comes. With Prismatica installed, its
    // link is always there, so Koan rides on it (Codes.ask / Codes.speak) instead of opening a second one that would
    // keep knocking Prismatica's off.

    private Boolean viaPrismatica;
    private java.lang.reflect.Method pAsk;
    private java.lang.reflect.Method pSpeak;
    private java.lang.reflect.Method pAvailable;
    private java.lang.reflect.Method pUnavailable;
    private boolean keepRegistered;

    boolean viaPrismatica() {
        if (this.viaPrismatica == null) {
            this.viaPrismatica = false;
            if (FabricLoader.getInstance().isModLoaded("prismatica")) {
                try {
                    Class<?> codes = Class.forName("fr.allan.prismatica.share.Codes");
                    this.pAsk = codes.getMethod("ask", String.class, String.class, String.class, List.class, String.class, java.util.function.Consumer.class);
                    this.pSpeak = codes.getMethod("speak", String.class, String.class, java.util.function.Consumer.class);
                    this.pAvailable = codes.getMethod("available");
                    this.pUnavailable = codes.getMethod("unavailable");
                    this.viaPrismatica = true;
                    try {
                        // keep Prismatica's hub link up while Koan is on, even when Prismatica itself would not need it
                        codes.getMethod("keepHubWhile", java.util.function.BooleanSupplier.class)
                            .invoke(null, (java.util.function.BooleanSupplier)this::isActive);
                        this.keepRegistered = true;
                    } catch (ReflectiveOperationException ignored) {
                    }
                    org.slf4j.LoggerFactory.getLogger("ZenClient").info("[ZenClient] Koan uses Prismatica's hub link");
                } catch (ReflectiveOperationException | LinkageError e) {
                    org.slf4j.LoggerFactory.getLogger("ZenClient").info("[ZenClient] Koan: Prismatica is here but its hub API is not, Koan links by itself ({})", e.toString());
                }
            }
        }
        return this.viaPrismatica;
    }

    /** Linked to the hub (through Prismatica or by itself). */
    public boolean online() {
        if (this.viaPrismatica()) {
            try {
                return (Boolean)this.pAvailable.invoke(null);
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }
        return this.link.online();
    }

    private String offlineStatus() {
        if (this.viaPrismatica()) {
            try {
                String why = String.valueOf(this.pUnavailable.invoke(null));
                return why.isBlank() ? "no_hub" : why;
            } catch (ReflectiveOperationException e) {
                return "no_hub";
            }
        }
        return this.link.status() == KoanLink.Status.REFUSED ? "refused" : "no_hub";
    }

    public String statusText() {
        if (this.viaPrismatica()) {
            return this.online() ? Lang.t("Linked to the hub through Prismatica") : Lang.t("Waiting for Prismatica's hub link...");
        }
        return switch (this.link.status()) {
            case ONLINE -> Lang.f("Linked to the hub (%s)", this.link.address());
            case CONNECTING -> Lang.t("Linking to the hub...");
            case REFUSED -> Lang.f("The hub refused this account (%s)", this.link.refusal());
            default -> Lang.f("Hub not reachable at %s", this.link.address());
        };
    }

    private static Object field(Object record, String name) throws ReflectiveOperationException {
        return record.getClass().getMethod(name).invoke(record);
    }

    private boolean sendAsk(String q, java.util.function.Consumer<HubProtocol.Answered> onAnswer) {
        String lang = MC.options.languageCode;
        if (this.viaPrismatica()) {
            try {
                java.util.function.Consumer<Object> cb = o -> {
                    try {
                        onAnswer.accept(new HubProtocol.Answered((Integer)field(o, "request"), (String)field(o, "status"), (String)field(o, "text")));
                    } catch (ReflectiveOperationException e) {
                        onAnswer.accept(new HubProtocol.Answered(0, "failed", ""));
                    }
                };
                this.pAsk.invoke(null, this.assistantName(), lang, this.report(), List.copyOf(this.history), q, cb);
                return true;
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }
        int id = this.link.ask(this.assistantName(), lang, this.report(), List.copyOf(this.history), q, onAnswer);
        this.askId = id;
        return id >= 0;
    }

    private void sendSpeak(String text, java.util.function.Consumer<HubProtocol.SpokenPart> onPart) {
        String lang = MC.options.languageCode;
        if (this.viaPrismatica()) {
            try {
                java.util.function.Consumer<Object> cb = o -> {
                    try {
                        onPart.accept(new HubProtocol.SpokenPart((Integer)field(o, "request"), (Integer)field(o, "index"), (Integer)field(o, "count"),
                            (String)field(o, "status"), (Integer)field(o, "characters"), (Integer)field(o, "rate"), (byte[])field(o, "pcm")));
                    } catch (ReflectiveOperationException e) {
                        onPart.accept(HubProtocol.SpokenPart.failed(0, 0, 1, "failed"));
                    }
                };
                this.pSpeak.invoke(null, lang, text, cb);
            } catch (ReflectiveOperationException e) {
                onPart.accept(HubProtocol.SpokenPart.failed(0, 0, 1, "failed"));
            }
            return;
        }
        this.link.speak(lang, text, onPart);
    }

    public boolean asking() {
        return this.asking;
    }

    public List<String> history() {
        return List.copyOf(this.history);
    }

    @Override
    public void onEnable() {
        if (!this.viaPrismatica()) {
            this.link.start(this.hubAddress());
        }
    }

    @Override
    public void onDisable() {
        this.link.stop();
        KoanVoice.stop();
        this.asking = false;
        this.waiting = null;
        this.line = null;
    }

    @Override
    public void onTick() {
        if (!this.viaPrismatica()) {
            this.link.start(this.hubAddress()); // no-op unless the address changed
        }
        long now = System.currentTimeMillis();
        if (this.asking && now - this.askedAt > ANSWER_WAIT_MS) {
            this.asking = false;
            if (!this.viaPrismatica()) {
                this.link.forget(this.askId);
            }
            this.say(failure("timeout"), true);
        }
        Line w = this.waiting;
        if (w != null && now - w.at() > 4000L) {
            // the voice is late: show the words anyway
            this.waiting = null;
            this.show(w.text(), w.failure(), -1L);
        }
    }

    // ------------------------------------------------------------------ asking

    public void ask(String typed) {
        String q = typed.replaceAll("\\p{Cntrl}", " ").strip();
        if (q.isEmpty() || MC.player == null) {
            return;
        }
        if (!this.isActive()) {
            this.setActive(true);
        }
        if (this.asking) {
            this.say(failure("wait"), true);
            return;
        }
        if (!this.online()) {
            this.say(failure(this.offlineStatus()), true);
            return;
        }
        if (q.length() > HubProtocol.MAX_QUESTION) {
            q = q.substring(0, HubProtocol.MAX_QUESTION);
        }
        String asked = q;
        this.asking = true;
        this.askedAt = System.currentTimeMillis();
        if (!this.sendAsk(q, a -> this.answered(asked, a))) {
            this.asking = false;
            this.say(failure("no_hub"), true);
            return;
        }
        this.question = q;
        KoanVoice.stop();
    }

    private void answered(String asked, HubProtocol.Answered a) {
        this.asking = false;
        if (!a.ok()) {
            this.say(failure(a.status()), true);
            return;
        }
        String text = a.text().replaceAll("\\s*\\[(?:L|E\\d|PLAN)]", "").replaceAll("[ \\t]{2,}", " ").strip();
        this.history.addLast(cut(asked));
        this.history.addLast(cut(a.text()));
        while (this.history.size() > HubProtocol.MAX_EARLIER) {
            this.history.removeFirst();
        }
        if ((Boolean)this.chat.get() && MC.player != null) {
            MC.player.displayClientMessage(Component.literal("§b" + this.assistantName() + "§7: §f" + text), false);
        }
        this.say(text, false);
    }

    private static String cut(String s) {
        return s.length() > HubProtocol.MAX_EARLIER_TEXT ? s.substring(0, HubProtocol.MAX_EARLIER_TEXT) : s;
    }

    private String failure(String status) {
        String n = this.assistantName();
        return switch (status) {
            case "no_hub", "hub_down" -> Lang.f("%s can't reach the hub at %s. Is Hub Prismatica running?", n, this.hubAddress());
            case "off" -> Lang.t("Prismatica's hub link is switched off in Prismatica's settings");
            case "refused" ->Lang.f("The hub turned you away (%s)", this.link.refusal().equals("version") ? Lang.t("other protocol version") : this.link.refusal());
            case "timeout" -> Lang.t("No answer from the hub in time");
            case "no_key" -> Lang.t("The hub has no AI key (gemini_api_key in hub.properties)");
            case "no_local" -> Lang.t("The hub's local AI (Ollama) does not answer");
            case "slow" -> Lang.t("Too many questions: wait a few minutes");
            case "wait" -> Lang.f("%s is still thinking about your last question", n);
            case "busy" -> Lang.t("The AI is busy right now: try again in a moment");
            case "declined" -> Lang.f("%s would rather not answer that", n);
            default -> Lang.t("Something went wrong with the answer");
        };
    }

    private void say(String text, boolean failure) {
        KoanVoice.stop();
        if ((Boolean)this.voice.get() && this.online() && !failure) {
            int request = ++this.voiceRequest;
            this.waiting = new Line(text, false, System.currentTimeMillis(), -1L);
            this.sendSpeak(text, part -> this.heard(request, part));
        } else {
            this.show(text, failure, -1L);
        }
    }

    private void heard(int request, HubProtocol.SpokenPart part) {
        if (request != this.voiceRequest) {
            return;
        }
        Line w = this.waiting;
        if (part.ok() && part.rate() > 0 && part.pcm().length >= 2) {
            if (part.index() > 0) {
                KoanVoice.next(part.pcm(), part.last());
                return;
            }
            long ms = part.pcm().length / 2 * 1000L / part.rate();
            if (w != null) {
                this.waiting = null;
                this.show(w.text(), false, ms * w.text().length() / Math.max(1, part.characters()));
            } else if (this.line == null || System.currentTimeMillis() - this.line.at() > 8000L) {
                return; // far too late
            }
            KoanVoice.start(part.pcm(), part.rate(), part.last());
        } else if (w != null) {
            this.waiting = null;
            this.show(w.text(), false, -1L);
        }
    }

    private void show(String text, boolean failure, long voiceMs) {
        this.line = new Line(text, failure, System.currentTimeMillis(), voiceMs > 0L ? Math.round(voiceMs * 0.85) : -1L);
        if (voiceMs <= 0L) {
            MC.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, failure ? 0.8F : 1.6F, 0.5F));
        }
    }

    // ------------------------------------------------------------------ report

    /** A short report on the player's situation for the AI (the hub caps it at 8000 characters). */
    String report() {
        LocalPlayer p = MC.player;
        StringBuilder r = new StringBuilder();
        r.append("Context: this question comes from ZenClient, a Minecraft 1.21.11 client utility mod (ESP, HUD, combat, Bed Wars helpers), ")
            .append("not from a Prismatica building site: there is no schematic. Answer about the player's situation and how Minecraft works.\n");
        BlockPos pos = p.blockPosition();
        r.append("Player: ").append(p.getName().getString()).append(" at ").append(pos.getX()).append(' ').append(pos.getY()).append(' ').append(pos.getZ())
            .append(" in ").append(MC.level.dimension().identifier().getPath())
            .append(", biome ").append(MC.level.getBiome(pos).getRegisteredName().replace("minecraft:", ""))
            .append(", facing ").append(p.getDirection().getName()).append('\n');
        r.append("Health ").append(Math.round(p.getHealth())).append('/').append(Math.round(p.getMaxHealth()))
            .append(", food ").append(p.getFoodData().getFoodLevel()).append("/20, armour ").append(p.getArmorValue())
            .append(", XP level ").append(p.experienceLevel).append(", game mode ")
            .append(MC.gameMode == null ? "?" : MC.gameMode.getPlayerMode().getName()).append('\n');
        r.append("Holding: ").append(item(p.getMainHandItem())).append("; offhand: ").append(item(p.getOffhandItem())).append("; wearing: ");
        List<String> worn = new ArrayList<>();
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!p.getItemBySlot(s).isEmpty()) {
                worn.add(item(p.getItemBySlot(s)));
            }
        }
        r.append(worn.isEmpty() ? "nothing" : String.join(", ", worn)).append('\n');
        long day = MC.level.getDayTime() % 24000L;
        r.append("Time: ").append(day < 12500L ? "day" : "night").append(" (").append(day).append("/24000)")
            .append(MC.level.isThundering() ? ", thunder" : MC.level.isRaining() ? ", rain" : "").append('\n');
        r.append("Where: ").append(MC.isLocalServer() ? "singleplayer" : MC.getCurrentServer() == null ? "a server" : "server " + MC.getCurrentServer().ip).append('\n');
        List<Player> near = new ArrayList<>(MC.level.players());
        near.removeIf(o -> o == p || o.distanceTo(p) > 64.0F);
        near.sort(Comparator.comparingDouble(o -> o.distanceTo(p)));
        if (!near.isEmpty()) {
            r.append("Players nearby: ");
            for (int i = 0; i < Math.min(8, near.size()); i++) {
                Player o = near.get(i);
                r.append(i == 0 ? "" : ", ").append(o.getName().getString()).append(" (").append(Math.round(o.distanceTo(p))).append("m, ")
                    .append(Math.round(o.getHealth())).append(" hp, holding ").append(item(o.getMainHandItem())).append(')');
            }
            r.append('\n');
        }
        List<String> on = Modules.ALL.stream().filter(Module::isActive).map(m -> m.name).sorted().toList();
        r.append("ZenClient modules on: ").append(on.isEmpty() ? "none" : String.join(", ", on.subList(0, Math.min(40, on.size())))).append('\n');
        if (Bedwars.inGame) {
            r.append("Bed Wars game in progress. ");
            r.append(Bedwars.myBedGone ? "The player's bed is destroyed. " : Bedwars.myBed != null ? "The player's bed (" + Bedwars.myBed.name() + ") still stands. " : "");
            List<String> teams = new ArrayList<>();
            for (Bedwars.Team t : Bedwars.teams()) {
                teams.add(t.name() + (t.you() ? " (player's team)" : "") + ": " + (t.status().isEmpty() ? "out" : t.status()));
            }
            if (!teams.isEmpty()) {
                r.append("Teams: ").append(String.join("; ", teams)).append(". ");
            }
            r.append('\n');
        }
        return r.length() > HubProtocol.MAX_REPORT ? r.substring(0, HubProtocol.MAX_REPORT) : r.toString();
    }

    private static String item(ItemStack s) {
        return s.isEmpty() ? "nothing" : s.getHoverName().getString() + (s.getCount() > 1 ? " x" + s.getCount() : "");
    }

    // ------------------------------------------------------------------ HUD

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || MC.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Line l = this.line;
        String text;
        float reveal;
        float alpha;
        if (this.asking) {
            text = Lang.t("thinking") + ".".repeat((int)(now / 400L % 4L));
            reveal = 1.0F;
            alpha = 1.0F;
        } else if (l != null) {
            long age = now - l.at();
            long revealMs = l.revealMs() > 0L ? l.revealMs() : l.text().length() * 18L;
            long hold = Math.max(5000L, l.text().length() * 70L);
            if (age > revealMs + hold + 600L) {
                this.line = null;
                return;
            }
            reveal = Math.min(1.0F, age / (float)Math.max(1L, revealMs));
            alpha = age > revealMs + hold ? 1.0F - (age - revealMs - hold) / 600.0F : Math.min(1.0F, age / 200.0F);
            text = l.text().substring(0, Math.round(l.text().length() * reveal));
        } else if (HudLayout.editing) {
            text = Lang.t("Answers show here");
            alpha = 1.0F;
        } else {
            return;
        }
        Theme t = ThemeManager.current();
        Font font = MC.font;
        int maxW = Math.min(300, g.guiWidth() - 40);
        String full = l != null && !this.asking ? l.text() : text;
        List<FormattedCharSequence> lines = font.split(Component.literal(full), maxW - 12);
        List<FormattedCharSequence> shown = font.split(Component.literal(text), maxW - 12);
        int w = 12;
        for (FormattedCharSequence s : lines) {
            w = Math.max(w, font.width(s) + 12);
        }
        String title = this.assistantName();
        w = Math.max(w, font.width(title) + 12);
        int h = 16 + lines.size() * 10;
        int x = (g.guiWidth() - w) / 2;
        int y = 8;
        HudLayout.push(g, "Koan", x, y, w, h);
        boolean fail = l != null && l.failure() && !this.asking;
        int acc = fail ? 0xFFFF7A64 : t.accent | 0xFF000000;
        g.fill(x, y, x + w, y + h, Draw.fade(0xE0101018, alpha));
        g.fill(x, y, x + w, y + 1, Draw.fade(acc, alpha));
        g.drawString(font, title, x + 6, y + 4, Draw.fade(acc, alpha), false);
        int ly = y + 15;
        for (FormattedCharSequence s : shown) {
            g.drawString(font, s, x + 6, ly, Draw.fade(0xFFF0F2F8, alpha), false);
            ly += 10;
        }
        HudLayout.pop(g);
    }

    @Override
    public String info() {
        return this.online() ? "" : "offline";
    }
}
