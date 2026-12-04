package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.duel.DuelBot;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

public class Practice extends Module {
    private static final String DUMMY_NAME = "ZC Dummy";
    private static final int ARENA_Y = 300;
    private static final int ARENA_RADIUS = 10;
    private static final Gson GSON = new Gson();
    private static final String KIT_TAG = "zc_practice";
    private static final EquipmentSlot[] GEAR_SLOTS = new EquipmentSlot[]{
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND
    };
    private final Map<EquipmentSlot, ItemStack> originalGear = new EnumMap<>(EquipmentSlot.class);
    private final Setting.Choice<Practice.Mode> mode;
    private final Setting.Number respawn;
    private final Setting.Number distance;
    private final Setting.Number health;
    private final Setting.Bool giveItems;
    private final Setting.Bool giveArmor;
    private final Setting.Choice<Practice.Protection> protection;
    private final Setting.Number totems;
    private final Setting.Bool extras;
    private final Set<EquipmentSlot> swappedSlots = EnumSet.noneOf(EquipmentSlot.class);
    private boolean kitLost;
    private final Setting.Choice<PracticeLevel> level;
    private final Setting.Bool adaptive;
    private final Setting.Number botTotems;
    private final Setting.Bool crystals;
    private int adaptiveShift;
    private int adaptWins;
    private int adaptLosses;
    private final Setting.Number duelistHealth;
    private final Setting.Number duelistDamage;
    private final Setting.Bool blasts;
    private final Setting.Number blastInterval;
    private final Setting.Number mercy;
    private boolean skipRestoreCommands;
    private Entity tracked;
    private float lastHealth;
    private long trackedSince;
    private long nextSpawnAt;
    private int kills;
    private int hits;
    private double damage;
    private long bestTicks;
    private long lastTicks;
    private long totalTicks;
    private static final String DUELIST_NAME = "ZC Duelist";
    private Practice.Mode lastMode;
    private Entity duelist;
    private long nextDuelistAt;
    private long nextBlastAt;
    private int wins;
    private int losses;
    private int streak;
    private int bestStreak;
    private long roundStart;
    private boolean wasDead;
    private int pendingTimer;

    public Practice() {
        super("Practice", "Solo anchor PvP training arena with a dummy and a timer.", Category.TRAINING);
        this.mode = this.add(new Setting.Choice<>("Mode", "Dummy: a target that stands still. Duel: an opponent that fights back", Practice.Mode.DUMMY));
        this.level = this.add(
            new Setting.Choice<>(
                "Bot level",
                "Duel: how strong the opponent is. Rookie, Fighter, Veteran, Elite and Nightmare set its gear, totems and how well it plays crystal PvP (Nightmare plays above top-ranked level); Custom uses the settings below",
                PracticeLevel.FIGHTER
            )
        );
        this.adaptive = this.add(
            new Setting.Bool("Adaptive level", "Duel: the bot gets one level stronger after 3 wins in a row and one weaker after 2 losses in a row", false)
        );
        this.respawn = this.add(new Setting.Number("Respawn delay", "Seconds before a new dummy appears", 1.5, 0.0, 120.0).curved(2.0));
        this.distance = this.add(new Setting.Number("Dummy distance", "How far from you the dummy appears (blocks)", 4.0, 2.0, 9.0));
        this.health = this.add(new Setting.Number("Dummy health", "Dummy hit points (20 = one player)", 40.0, 1.0, 1024.0).curved(2.0));
        this.giveItems = this.add(new Setting.Bool("Give items", "Give respawn anchors and glowstone", true));
        this.giveArmor = this.add(
            new Setting.Bool("Give armour", "Wear a full set of enchanted netherite armour (your own armour is put back afterwards)", true)
        );
        this.protection = this.add(new Setting.Choice<>("Armour type", "Which protection enchantment the armour has", Practice.Protection.BLAST));
        this.totems = this.add(new Setting.Number("Totems", "Totems of undying to give (the first goes in your offhand)", 3.0, 0.0, 9.0));
        this.extras = this.add(new Setting.Bool("Give extras", "Obsidian for walls, golden apples and a netherite sword", true));
        this.crystals = this.add(new Setting.Bool("Give crystals", "64 end crystals, for crystal PvP against the duel bot (taken back afterwards)", true));
        this.duelistHealth = this.add(new Setting.Number("Duelist health", "Duel, Custom level: the opponent's hit points", 30.0, 1.0, 1024.0).curved(2.0));
        this.duelistDamage = this.add(
            new Setting.Number("Duelist damage", "Duel, Custom level: damage of each melee hit, on top of the sword it holds", 3.0, 0.0, 100.0).curved(2.0)
        );
        this.botTotems = this.add(new Setting.Number("Bot totems", "Duel, Custom level: totems the opponent pops before it dies", 0.0, 0.0, 5.0));
        this.blasts = this.add(new Setting.Bool("Duel blasts", "Duel: primed TNT lands near you now and then, dodge it", true));
        this.blastInterval = this.add(new Setting.Number("Blast interval", "Duel: seconds between two blasts", 7.0, 1.0, 300.0).curved(2.0));
        this.mercy = this.add(
            new Setting.Number(
                "Mercy health",
                "Duel: below this health the round is lost and you are healed (not while you still hold a totem, so you can fight on after a pop)",
                6.0,
                1.0,
                19.0
            )
        );
        this.bestTicks = -1L;
        this.lastTicks = -1L;
        this.lastMode = Practice.Mode.DUMMY;
        this.restoreOnLoad = false;
        this.defaultKey(79);
        DuelBot.register();
        DuelBot.onPop = Practice::botPopped;
    }

    private PracticeLevel currentLevel() {
        PracticeLevel chosen = this.level.get();
        return chosen != PracticeLevel.CUSTOM && this.adaptive.get() ? PracticeLevel.ladder(chosen.ladderIndex() + this.adaptiveShift) : chosen;
    }

    public static void botPopped(int left) {
        Practice p = Modules.practice;
        if (p != null && p.isActive()) {
            MC.execute(() -> p.say(Lang.f("The opponent popped a totem (%d left)", left)));
        }
    }

    private boolean playerHasTotem() {
        Inventory inventory = MC.player.getInventory();

        for (int i = 0; i < 36; i++) {
            if (inventory.getItem(i).is(Items.TOTEM_OF_UNDYING)) {
                return true;
            }
        }

        return MC.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING);
    }

    private void clearCrystals() {
        this.run("execute in minecraft:overworld positioned 0 301 0 run kill @e[type=minecraft:end_crystal,distance=..40]");
    }

    private static Path returnFile() {
        return Config.directory().resolve("practice_return.json");
    }

    private void run(String command) {
        IntegratedServer server = MC.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                try {
                    server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack().withSuppressedOutput());
                } catch (Exception e) {
                    String msg = String.valueOf(e.getMessage());
                    if (msg.startsWith("No blocks were filled") || msg.startsWith("No entity was found") || msg.startsWith("The difficulty did not change")) {
                        return;
                    }

                    System.err.println("[ZenClient] Practice command failed: " + command + " -> " + e.getMessage());
                }
            });
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal(text), true);
        }
    }

    @Override
    public void onEnable() {
        IntegratedServer server = MC.getSingleplayerServer();
        if (server != null && MC.player != null && MC.level != null) {
            String uuid = MC.player.getStringUUID();
            JsonObject origin = new JsonObject();
            origin.addProperty("world", server.getWorldData().getLevelName());
            origin.addProperty("uuid", uuid);
            origin.addProperty("dimension", MC.level.dimension().identifier().toString());
            origin.addProperty("x", MC.player.getX());
            origin.addProperty("y", MC.player.getY());
            origin.addProperty("z", MC.player.getZ());
            origin.addProperty("yaw", MC.player.getYRot());
            origin.addProperty("pitch", MC.player.getXRot());
            origin.addProperty("difficulty", server.getWorldData().getDifficulty().getKey());

            try {
                Files.createDirectories(returnFile().getParent());

                try (Writer w = Files.newBufferedWriter(returnFile())) {
                    GSON.toJson(origin, w);
                }
            } catch (IOException var9) {
                this.say(Lang.t("Could not save your position, Practice cancelled"));
                this.setActive(false);
                return;
            }

            int r = 10;
            this.run("forceload add " + -r + " " + -r + " " + r + " " + r);
            this.run("execute in minecraft:overworld run fill " + -r + " 300 " + -r + " " + r + " 300 " + r + " obsidian");
            this.run("execute in minecraft:overworld run fill " + -r + " 301 " + -r + " " + r + " 308 " + r + " air");
            this.run("execute in minecraft:overworld run tp " + uuid + " 0.5 301 0.5 0 0");
            this.giveKit(server, MC.player.getUUID());
            this.kitLost = false;
            this.lastMode = this.mode.get();
            this.adaptiveShift = 0;
            this.adaptWins = 0;
            this.adaptLosses = 0;
            DuelBot.disarm();
            this.duelist = null;
            this.nextDuelistAt = 0L;
            this.nextBlastAt = 0L;
            this.wins = 0;
            this.losses = 0;
            this.streak = 0;
            this.bestStreak = 0;
            this.roundStart = 0L;
            this.ensureDuelDifficulty();
            this.tracked = null;
            this.nextSpawnAt = 0L;
            this.kills = 0;
            this.hits = 0;
            this.damage = 0.0;
            this.bestTicks = -1L;
            this.lastTicks = -1L;
            this.totalTicks = 0L;
        } else {
            this.say(Lang.t("Practice only works in a solo world"));
            this.setActive(false);
        }
    }

    @Override
    public void onDisable() {
        DuelBot.disarm();
        this.clearCrystals();
        if (this.skipRestoreCommands) {
            this.skipRestoreCommands = false;
        } else {
            this.restore();
        }
    }

    public void abandon() {
        if (this.isActive()) {
            this.skipRestoreCommands = true;
            this.setActive(false);
        }
    }

    private void restore() {
        if (Files.exists(returnFile())) {
            JsonObject o;
            try (Reader r = Files.newBufferedReader(returnFile())) {
                o = JsonParser.parseReader(r).getAsJsonObject();
            } catch (RuntimeException | IOException var9) {
                return;
            }

            IntegratedServer server = MC.getSingleplayerServer();
            if (server != null && server.getWorldData().getLevelName().equals(o.get("world").getAsString())) {
                String uuid = o.get("uuid").getAsString();
                this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,name=\"ZC Dummy\"]");
                this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,tag=zc_duel]");
                this.run("execute in minecraft:overworld run kill @e[type=minecraft:tnt,tag=zc_blast]");
                this.clearCrystals();
                if (o.has("difficulty")) {
                    this.run("difficulty " + o.get("difficulty").getAsString());
                }

                this.restoreKit(server, UUID.fromString(uuid));
                this.run(
                    String.format(
                        Locale.ROOT,
                        "execute in %s run tp %s %f %f %f %f %f",
                        o.get("dimension").getAsString(),
                        uuid,
                        o.get("x").getAsDouble(),
                        o.get("y").getAsDouble(),
                        o.get("z").getAsDouble(),
                        o.get("yaw").getAsFloat(),
                        o.get("pitch").getAsFloat()
                    )
                );
                int r = 10;
                this.run("execute in minecraft:overworld run fill " + -r + " 300 " + -r + " " + r + " 308 " + r + " air");
                this.run("forceload remove " + -r + " " + -r + " " + r + " " + r);

                try {
                    Files.deleteIfExists(returnFile());
                } catch (IOException var7) {
                }

                this.tracked = null;
            }
        }
    }

    private static ItemStack tagged(ItemStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("zc_practice", true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static boolean isTagged(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains("zc_practice");
    }

    private static ItemStack enchant(MinecraftServer server, ItemStack stack, ResourceKey<Enchantment> key, int level) {
        Registry<Enchantment> registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        EnchantmentHelper.updateEnchantments(stack, enchantments -> enchantments.set(registry.getOrThrow(key), level));
        return stack;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static Path gearFile() {
        return Config.directory().resolve("practice_gear.json");
    }

    private boolean saveOwnGear(MinecraftServer server, ServerPlayer player) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
        if (Files.exists(gearFile())) {
            return this.loadGearFile(ops);
        }

        JsonObject json = new JsonObject();
        Map<EquipmentSlot, ItemStack> copies = new EnumMap<>(EquipmentSlot.class);

        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack current = player.getItemBySlot(slot);
            ItemStack keep = isTagged(current) ? ItemStack.EMPTY : current.copy();
            Optional<JsonElement> encoded = ItemStack.OPTIONAL_CODEC.encodeStart(ops, keep).result();
            if (encoded.isEmpty()) {
                return false;
            }

            ItemStack decoded = (ItemStack)ItemStack.OPTIONAL_CODEC.parse(ops, encoded.get()).result().orElse(null);
            if (decoded == null || !ItemStack.matches(keep, decoded)) {
                return false;
            }

            json.add(slot.getName(), encoded.get());
            copies.put(slot, keep);
        }

        try {
            Files.createDirectories(gearFile().getParent());
            Files.writeString(gearFile(), GSON.toJson(json));
        } catch (IOException var9) {
            return false;
        }

        this.originalGear.clear();
        this.originalGear.putAll(copies);
        return true;
    }

    private boolean loadGearFile(RegistryOps<JsonElement> ops) {
        try {
            JsonObject json = JsonParser.parseString(Files.readString(gearFile())).getAsJsonObject();
            Map<EquipmentSlot, ItemStack> loaded = new EnumMap<>(EquipmentSlot.class);

            for (EquipmentSlot slot : GEAR_SLOTS) {
                ItemStack stack = ItemStack.EMPTY;
                if (json.has(slot.getName())) {
                    stack = (ItemStack)ItemStack.OPTIONAL_CODEC.parse(ops, json.get(slot.getName())).result().orElse(null);
                    if (stack == null) {
                        return false;
                    }
                }

                loaded.put(slot, stack);
            }

            this.originalGear.clear();
            this.originalGear.putAll(loaded);
            return true;
        } catch (RuntimeException | IOException var7) {
            return false;
        }
    }

    private void giveKit(IntegratedServer server, UUID id) {
        boolean anchors = (Boolean)this.giveItems.get();
        boolean armor = (Boolean)this.giveArmor.get();
        boolean extra = (Boolean)this.extras.get();
        boolean crystalKit = (Boolean)this.crystals.get();
        int totemCount = ((Double)this.totems.get()).intValue();
        ResourceKey<Enchantment> protectionKey = this.protection.get() == Practice.Protection.BLAST ? Enchantments.BLAST_PROTECTION : Enchantments.PROTECTION;
        server.execute(
            () -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    boolean touchesGear = armor || totemCount > 0;
                    boolean gearSafe = touchesGear && this.saveOwnGear(server, player);
                    if (touchesGear && !gearSafe) {
                        player.displayClientMessage(Component.literal("[Practice] " + Lang.t("Could not safely save your armour, so it was left alone")), false);
                    }

                    if (anchors) {
                        give(player, tagged(new ItemStack(Items.RESPAWN_ANCHOR, 64)));
                        give(player, tagged(new ItemStack(Items.GLOWSTONE, 64)));
                    }

                    if (extra) {
                        ItemStack sword = enchant(
                            server,
                            enchant(
                                server, enchant(server, tagged(new ItemStack(Items.NETHERITE_SWORD)), Enchantments.SHARPNESS, 5), Enchantments.UNBREAKING, 3
                            ),
                            Enchantments.MENDING,
                            1
                        );
                        give(player, sword);
                        give(player, tagged(new ItemStack(Items.OBSIDIAN, 64)));
                        give(player, tagged(new ItemStack(Items.GOLDEN_APPLE, 16)));
                    }

                    if (crystalKit) {
                        give(player, tagged(new ItemStack(Items.END_CRYSTAL, 64)));
                    }

                    if (armor && gearSafe) {
                        Item[] pieces = new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
                        EquipmentSlot[] slots = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

                        for (int i = 0; i < pieces.length; i++) {
                            ItemStack piece = enchant(
                                server,
                                enchant(server, enchant(server, tagged(new ItemStack(pieces[i])), protectionKey, 4), Enchantments.UNBREAKING, 3),
                                Enchantments.MENDING,
                                1
                            );
                            player.setItemSlot(slots[i], piece);
                            this.swappedSlots.add(slots[i]);
                        }
                    }

                    for (int i = 0; i < totemCount; i++) {
                        ItemStack totem = tagged(new ItemStack(Items.TOTEM_OF_UNDYING));
                        if (i == 0 && gearSafe) {
                            player.setItemSlot(EquipmentSlot.OFFHAND, totem);
                            this.swappedSlots.add(EquipmentSlot.OFFHAND);
                        } else {
                            give(player, totem);
                        }
                    }
                }
            }
        );
    }

    private void restoreKit(IntegratedServer server, UUID id) {
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                this.restoreKitNow(server, player);
            }
        });
    }

    private void restoreKitNow(MinecraftServer server, ServerPlayer player) {
        Inventory inventory = player.getInventory();

        for (int i = 0; i < 36; i++) {
            if (isTagged(inventory.getItem(i))) {
                inventory.setItem(i, ItemStack.EMPTY);
            }
        }

        boolean readable = true;
        if (this.originalGear.isEmpty() && Files.exists(gearFile())) {
            readable = this.loadGearFile(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()));
        }

        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack now = player.getItemBySlot(slot);
            if (isTagged(now) || now.isEmpty() && this.swappedSlots.contains(slot)) {
                ItemStack original = this.originalGear.get(slot);
                if (original != null) {
                    player.setItemSlot(slot, original.copy());
                } else if (readable && isTagged(now)) {
                    player.setItemSlot(slot, ItemStack.EMPTY);
                }
            }
        }

        if (readable) {
            this.originalGear.clear();
            this.swappedSlots.clear();

            try {
                Files.deleteIfExists(gearFile());
            } catch (IOException var11) {
            }
        } else {
            player.displayClientMessage(
                Component.literal("[Practice] " + Lang.t("Could not read your saved armour. It is kept in practice_gear.json in the ZenClient config folder")),
                false
            );
        }
    }

    private boolean holdsKit() {
        Inventory inventory = MC.player.getInventory();

        for (int i = 0; i < 36; i++) {
            if (isTagged(inventory.getItem(i))) {
                return true;
            }
        }

        for (EquipmentSlot slot : GEAR_SLOTS) {
            if (isTagged(MC.player.getItemBySlot(slot))) {
                return true;
            }
        }

        return false;
    }

    public void restorePending() {
        if (++this.pendingTimer % 100 == 0
            && !this.isActive()
            && MC.player != null
            && MC.level != null
            && Files.exists(returnFile())
            && MC.getSingleplayerServer() != null
            && MC.player.getY() > 295.0) {
            this.restore();
        }
    }

    private Entity findDummy() {
        for (Entity e : MC.level.entitiesForRendering()) {
            if (e instanceof Mob mob && mob.isAlive() && mob.hasCustomName() && "ZC Dummy".equals(mob.getCustomName().getString())) {
                return e;
            }
        }

        return null;
    }

    private void spawnDummy() {
        double angle = Math.toRadians(MC.player.getYRot() + 90.0F) + (Math.random() - 0.5) * Math.toRadians(120.0);
        double d = (Double)this.distance.get();
        double x = Math.max(-9.0, Math.min(9.0, MC.player.getX() + Math.cos(angle) * d));
        double z = Math.max(-9.0, Math.min(9.0, MC.player.getZ() + Math.sin(angle) * d));
        float hp = ((Double)this.health.get()).floatValue();
        this.run(
            String.format(
                Locale.ROOT,
                "execute in minecraft:overworld run summon minecraft:husk %.2f %d %.2f {NoAI:1b,Silent:1b,PersistenceRequired:1b,CustomName:\"%s\",DeathLootTable:\"minecraft:empty\",Health:%.1ff,attributes:[{id:\"minecraft:max_health\",base:%.1f}]}",
                x,
                301,
                z,
                "ZC Dummy",
                hp,
                (double)hp
            )
        );
    }

    private void ensureDuelDifficulty() {
        IntegratedServer server = MC.getSingleplayerServer();
        if (this.mode.get() == Practice.Mode.DUEL && server != null && server.getWorldData().getDifficulty() != Difficulty.NORMAL) {
            this.run("difficulty normal");
            this.say(Lang.t("Difficulty set to Normal for the duel, so the bot levels stay fair (restored when you leave)"));
        }
    }

    private Entity findDuelist() {
        for (Entity e : MC.level.entitiesForRendering()) {
            if (e instanceof Mob mob && mob.isAlive() && mob.hasCustomName() && "ZC Duelist".equals(mob.getCustomName().getString())) {
                return e;
            }
        }

        return null;
    }

    private void spawnDuelist() {
        double angle = Math.toRadians(MC.player.getYRot() + 90.0F) + (Math.random() - 0.5) * Math.toRadians(80.0);
        double x = Math.max(-9.0, Math.min(9.0, MC.player.getX() + Math.cos(angle) * 7.0));
        double z = Math.max(-9.0, Math.min(9.0, MC.player.getZ() + Math.sin(angle) * 7.0));
        PracticeLevel lv = this.currentLevel();
        int totemCount = lv.totems(((Double)this.botTotems.get()).intValue());
        DuelBot.arm(lv.skill(), totemCount, MC.player.getUUID());
        this.run(lv.summonCommand(x, 301, z, (Double)this.duelistHealth.get(), (Double)this.duelistDamage.get(), totemCount));
    }

    private void spawnBlast() {
        double x = MC.player.getX() + (Math.random() - 0.5) * 5.0;
        double z = MC.player.getZ() + (Math.random() - 0.5) * 5.0;
        this.run("execute as " + MC.player.getStringUUID() + " run effect give @s minecraft:resistance 3 2 true");
        this.run(
            String.format(
                Locale.ROOT,
                "execute in minecraft:overworld run summon minecraft:tnt %.2f %.2f %.2f {fuse:36,explosion_power:1.8f,Tags:[\"zc_blast\"]}",
                Math.max(-9.0, Math.min(9.0, x)),
                MC.player.getY() + 0.5,
                Math.max(-9.0, Math.min(9.0, z))
            )
        );
    }

    private void endRound(boolean won, long now) {
        DuelBot.disarm();
        this.clearCrystals();
        if ((Boolean)this.adaptive.get() && this.level.get() != PracticeLevel.CUSTOM) {
            int before = this.currentLevel().ladderIndex();
            if (won) {
                this.adaptLosses = 0;
                if (++this.adaptWins >= 3) {
                    this.adaptWins = 0;
                    this.adaptiveShift++;
                }
            } else {
                this.adaptWins = 0;
                if (++this.adaptLosses >= 2) {
                    this.adaptLosses = 0;
                    this.adaptiveShift--;
                }
            }

            PracticeLevel after = this.currentLevel();
            this.adaptiveShift = after.ladderIndex() - this.level.get().ladderIndex();
            if (after.ladderIndex() != before) {
                this.say(Lang.f("Bot level: %s", Lang.t(after.label)));
            }
        }

        if (won) {
            this.wins++;
            this.streak++;
            this.bestStreak = Math.max(this.bestStreak, this.streak);
        } else {
            this.losses++;
            this.streak = 0;
            String uuid = MC.player.getStringUUID();
            this.run("execute as " + uuid + " run effect give @s minecraft:instant_health 1 10 true");
            this.run("execute as " + uuid + " run effect give @s minecraft:resistance 2 4 true");
            this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,tag=zc_duel]");
            this.run("execute in minecraft:overworld run tp " + uuid + " 0.5 301 0.5");
        }

        this.run("execute in minecraft:overworld run kill @e[type=minecraft:tnt,tag=zc_blast]");
        this.duelist = null;
        this.nextDuelistAt = now + 50L;
        this.nextBlastAt = now + 80L;
    }

    private void duelTick(long now) {
        if (this.duelist != null) {
            LivingEntity living = (LivingEntity)this.duelist;
            if (!this.duelist.isAlive() || this.duelist.isRemoved() || living.getHealth() <= 0.0F) {
                this.endRound(true, now);
                return;
            }
        }

        if (MC.player.getHealth() <= (Double)this.mercy.get() && !this.playerHasTotem()) {
            this.endRound(false, now);
        } else if (this.duelist == null) {
            Entity found = this.findDuelist();
            if (found != null) {
                this.duelist = found;
                this.roundStart = now;
                this.nextBlastAt = Math.max(this.nextBlastAt, now + 60L);
            } else if (now >= this.nextDuelistAt) {
                this.spawnDuelist();
                this.nextDuelistAt = now + 40L;
            }
        } else if ((Boolean)this.blasts.get() && now >= this.nextBlastAt) {
            this.spawnBlast();
            this.nextBlastAt = now + (long)(this.currentLevel().blastSeconds((Double)this.blastInterval.get()) * 20.0);
        }
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            long now = MC.level.getGameTime();
            boolean dead = MC.player.isDeadOrDying();
            if (dead) {
                if (!this.wasDead && this.mode.get() == Practice.Mode.DUEL) {
                    this.losses++;
                    this.streak = 0;
                    this.duelist = null;
                    this.nextDuelistAt = now + 80L;
                    this.nextBlastAt = now + 120L;
                    this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,tag=zc_duel]");
                    this.run("execute in minecraft:overworld run kill @e[type=minecraft:tnt,tag=zc_blast]");
                    DuelBot.disarm();
                    this.clearCrystals();
                }

                this.wasDead = true;
                this.kitLost = true;
                MC.player.respawn();
            } else {
                this.wasDead = false;
                if (!(MC.player.getY() < 299.5) && !(Math.abs(MC.player.getX()) > 12.0) && !(Math.abs(MC.player.getZ()) > 12.0)) {
                    if (this.kitLost) {
                        this.kitLost = false;
                        IntegratedServer server = MC.getSingleplayerServer();
                        if (server != null && !this.holdsKit()) {
                            this.run("execute in minecraft:overworld positioned 0 301 0 run kill @e[type=minecraft:item,distance=..30]");
                            this.giveKit(server, MC.player.getUUID());
                        }
                    }

                    if (this.mode.get() != this.lastMode) {
                        this.lastMode = this.mode.get();
                        this.tracked = null;
                        this.duelist = null;
                        this.nextDuelistAt = now + 20L;
                        this.nextBlastAt = now + 100L;
                        this.nextSpawnAt = now + 20L;
                        this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,name=\"ZC Dummy\"]");
                        this.run("execute in minecraft:overworld run kill @e[type=minecraft:husk,tag=zc_duel]");
                        this.run("execute in minecraft:overworld run kill @e[type=minecraft:tnt,tag=zc_blast]");
                        DuelBot.disarm();
                        this.clearCrystals();
                        this.ensureDuelDifficulty();
                    }

                    if (this.mode.get() == Practice.Mode.DUEL) {
                        this.duelTick(now);
                    } else if (this.tracked == null) {
                        Entity found = this.findDummy();
                        if (found != null) {
                            this.tracked = found;
                            this.trackedSince = now;
                            this.lastHealth = ((LivingEntity)found).getHealth();
                        } else if (now >= this.nextSpawnAt) {
                            this.spawnDummy();
                            this.nextSpawnAt = now + 40L;
                        }
                    } else {
                        LivingEntity living = (LivingEntity)this.tracked;
                        if (this.tracked.isAlive() && !this.tracked.isRemoved() && !(living.getHealth() <= 0.0F)) {
                            float h = living.getHealth();
                            if (h < this.lastHealth) {
                                this.damage = this.damage + (this.lastHealth - h);
                                this.hits++;
                            }

                            this.lastHealth = h;
                        } else {
                            long ticks = now - this.trackedSince;
                            this.kills++;
                            this.lastTicks = ticks;
                            this.totalTicks += ticks;
                            this.bestTicks = this.bestTicks < 0L ? ticks : Math.min(this.bestTicks, ticks);
                            this.tracked = null;
                            this.nextSpawnAt = now + (long)((Double)this.respawn.get() * 20.0);
                        }
                    }
                } else {
                    this.run("execute in minecraft:overworld run tp " + MC.player.getStringUUID() + " 0.5 301 0.5");
                }
            }
        }
    }

    private static String seconds(long ticks) {
        return ticks < 0L ? "-" : String.format(Locale.ROOT, "%.2fs", ticks / 20.0);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();
            String[] lines = this.mode.get() == Practice.Mode.DUEL
                ? new String[]{
                    Lang.t("Practice - Duel"),
                    Lang.f("Wins: %d   Losses: %d", this.wins, this.losses),
                    Lang.f("Streak: %d   Best: %d", this.streak, this.bestStreak),
                    Lang.f("Bot: %s   Totems: %d left, %d popped", Lang.t(this.currentLevel().label), DuelBot.totemsLeft, DuelBot.pops),
                    this.duelist == null ? Lang.t("Opponent incoming...") : Lang.f("Opponent HP: %d", Math.round(((LivingEntity)this.duelist).getHealth())),
                    Lang.f("Mercy at %d HP: the round is lost, not you", Math.round((Double)this.mercy.get()))
                }
                : new String[]{
                    Lang.t("Practice"),
                    Lang.f("Kills: %d", this.kills),
                    Lang.f("Last: %s", seconds(this.lastTicks)),
                    Lang.f("Best: %s", seconds(this.bestTicks)),
                    Lang.f("Average: %s", this.kills == 0 ? "-" : seconds(this.totalTicks / this.kills)),
                    Lang.f("Hits: %d   Damage: %d", this.hits, Math.round(this.damage)),
                    this.tracked == null ? Lang.t("Dummy incoming...") : Lang.f("Dummy HP: %d", Math.round(((LivingEntity)this.tracked).getHealth()))
                };
            int w = 0;

            for (String s : lines) {
                w = Math.max(w, font.width(s));
            }

            int x = 6;
            int y = 24;
            Draw.bordered(g, x, y, x + w + 12, y + lines.length * 11 + 6, -1442840576, t.border);

            for (int i = 0; i < lines.length; i++) {
                g.drawString(font, lines[i], x + 6, y + 4 + i * 11, i == 0 ? t.accent | 0xFF000000 : -1);
            }
        }
    }

    public int kills() {
        return this.kills;
    }

    public int wins() {
        return this.wins;
    }

    public int losses() {
        return this.losses;
    }

    public Setting<?> setting(String name) {
        return this.settings.stream().filter(s -> s.name.equals(name)).findFirst().orElse(null);
    }

    public enum Mode {
        DUMMY("Dummy"),
        DUEL("Duel");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public enum Protection {
        BLAST("Blast"),
        PROTECTION("Protection");

        private final String label;

        Protection(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
