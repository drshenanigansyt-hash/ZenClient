package fr.allan.zenclient.module.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.Vec3;

/**
 * Labels villagers with their job and level, and once you have opened one (the server only sends its trades then), its
 * best trades: enchanted books first (gold label for Mending), then the cheapest emerald deals. Trades are remembered per
 * server and villager in config/zenclient/villagers.json.
 */
public class VillagerScanner extends Module {
    private static final String[] LEVELS = {"", "Novice", "Apprentice", "Journeyman", "Expert", "Master"};
    private final Setting.Number range = this.add(new Setting.Number("Range", "Label villagers this many blocks around you", 32.0, 8.0, 96.0));
    private final Setting.Bool onlyKnown = this.add(new Setting.Bool("Only opened ones", "Only label villagers whose trades you have seen", false));
    private JsonObject memory;
    private String server = "";
    private Entity lastTarget;
    private boolean recorded;

    public VillagerScanner() {
        super(
            "Villager Trade Scanner",
            "Labels villagers with their job and level and, once you have opened one, its best trades (enchanted books first, gold for Mending), remembered per server.",
            Category.UTILITY
        );
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) return;
        this.load();
        if (MC.screen == null) {
            this.lastTarget = MC.crosshairPickEntity;
            this.recorded = false;
            return;
        }
        if (!this.recorded && MC.screen instanceof MerchantScreen screen && this.lastTarget instanceof Villager v && !screen.getMenu().getOffers().isEmpty()) {
            this.recorded = true;
            JsonArray lines = new JsonArray();
            boolean mending = false;
            List<String> deals = new ArrayList<>();
            for (MerchantOffer offer : screen.getMenu().getOffers()) {
                ItemStack result = offer.getResult();
                String cost = offer.getCostA().getCount() + " " + (offer.getCostA().is(Items.EMERALD) ? "em" : offer.getCostA().getHoverName().getString());
                ItemEnchantments stored = result.get(DataComponents.STORED_ENCHANTMENTS);
                if (result.is(Items.ENCHANTED_BOOK) && stored != null) {
                    for (Object2IntMap.Entry<Holder<Enchantment>> e : stored.entrySet()) {
                        lines.add(Enchantment.getFullname(e.getKey(), e.getIntValue()).getString() + " (" + cost + ")");
                        mending |= e.getKey().unwrapKey().map(k -> k.identifier().getPath().equals("mending")).orElse(false);
                    }
                } else if (result.is(Items.EMERALD)) {
                    deals.add(offer.getCostA().getCount() + " " + offer.getCostA().getHoverName().getString() + " → " + result.getCount() + " em");
                } else {
                    deals.add(result.getCount() + " " + result.getHoverName().getString() + " (" + cost + ")");
                }
            }
            for (String d : deals.subList(0, Math.min(3, deals.size()))) lines.add(d);
            JsonObject o = new JsonObject();
            o.add("lines", lines);
            o.addProperty("mending", mending);
            this.memory.add(v.getUUID().toString(), o);
            this.save();
        }
    }

    private Path file() {
        return Config.directory().resolve("villagers.json");
    }

    private void load() {
        String now = WorldKey.current();
        if (this.memory != null && now.equals(this.server)) return;
        this.server = now;
        try {
            JsonObject all = JsonParser.parseString(Files.readString(this.file())).getAsJsonObject();
            this.memory = all.has(now) ? all.getAsJsonObject(now) : new JsonObject();
        } catch (IOException | RuntimeException e) {
            this.memory = new JsonObject();
        }
    }

    private void save() {
        try {
            JsonObject all;
            try {
                all = JsonParser.parseString(Files.readString(this.file())).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                all = new JsonObject();
            }
            all.add(this.server, this.memory);
            Files.createDirectories(this.file().getParent());
            Files.writeString(this.file(), all.toString());
        } catch (IOException ignored) {
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || this.memory == null || MC.options.hideGui || MC.screen != null || MC.player == null) return;
        double r = (Double)this.range.get();
        for (Villager v : MC.level.getEntitiesOfClass(Villager.class, MC.player.getBoundingBox().inflate(r))) {
            JsonObject known = this.memory.has(v.getUUID().toString()) ? this.memory.getAsJsonObject(v.getUUID().toString()) : null;
            if (known == null && this.onlyKnown.get()) continue;
            VillagerData data = v.getVillagerData();
            String job = data.profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("?").replace('_', ' ');
            job = job.isEmpty() ? job : Character.toUpperCase(job.charAt(0)) + job.substring(1);
            String level = data.level() >= 1 && data.level() <= 5 ? Lang.t(LEVELS[data.level()]) : "";
            boolean mending = known != null && known.get("mending").getAsBoolean();
            int color = mending ? 0xFFFFC23D : known != null ? 0xFF5CE07A : 0xFFBFC7D5;
            Vec3 top = v.position().add(0, v.getBbHeight() + 0.5, 0);
            LeakFinder.drawTag(g, top, Lang.t(job) + " · " + level, color);
            if (known != null) {
                int i = 0;
                for (JsonElement line : known.getAsJsonArray("lines")) {
                    if (i >= 3) break;
                    LeakFinder.drawTag(g, top.add(0, 0.32 * ++i, 0), line.getAsString(), color);
                }
            }
        }
    }
}
