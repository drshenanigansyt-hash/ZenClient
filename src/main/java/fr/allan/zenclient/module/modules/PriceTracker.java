package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;

/**
 * AH Price Tracker: learns prices from every /ah page you open (a listing's lore with one $ amount is its price for
 * the stack), on top of what the Auction Flipper learns, into PriceBook (history per day, shown as a chart in the
 * Companion). Puts the going price in item tooltips, and for a shulker box what everything inside is worth, so you can
 * value one in a menu, an AH listing or a trade without taking it.
 */
public class PriceTracker extends Module {
    private final Setting.Text word = this.add(new Setting.Text("Menu word", "Word in the auction menu's title", "auction"));
    private final Setting.Bool tooltips = this.add(new Setting.Bool("Tooltips", "Show the AH price in item tooltips", true));
    private final Setting.Action export = this.add(
        new Setting.Action("Export CSV", "Write every price it knows for this server, day by day, to config/zenclient/prices/<server>.csv", this::exportCsv)
    );
    private final Setting.Bool shulkers = this.add(new Setting.Bool("Shulker worth", "Show what a shulker box's contents are worth in its tooltip", true));
    private long ticks;
    private int learnt;

    public PriceTracker() {
        super(
            "AH Price Tracker",
            "Learns AH prices from every auction page you open, keeps their history (chart in the Companion) and shows prices in tooltips, shulker boxes with what is inside.",
            Category.UTILITY
        );
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (this.isActive() && this.tooltips.get() && MC.level != null) {
                this.addTooltip(stack, lines);
            }
        });
    }

    private void addTooltip(ItemStack stack, List<Component> lines) {
        double each = PriceBook.price(stack);
        if (!Double.isNaN(each)) {
            String text = Lang.f("AH ≈ %s each", FlipText.format(each)) + trend(PriceBook.key(stack));
            if (stack.getCount() > 1) text += " · " + FlipText.format(each * stack.getCount());
            lines.add(Component.literal(text).withStyle(ChatFormatting.GOLD));
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (this.shulkers.get() && contents != null && contents.nonEmptyStream().findAny().isPresent()) {
            int[] unknown = {0};
            double inside = 0;
            for (ItemStack s : contents.nonEmptyItems()) inside += PriceBook.value(s, unknown);
            String text = Lang.f("Inside ≈ %s", FlipText.format(inside));
            if (unknown[0] > 0) text += Lang.f(" (%d items without a price)", unknown[0]);
            lines.add(Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }
    }

    /** " ▲ 12%" / " ▼ 8%": today's average against the last day before it with prices. Empty if under 2 days known. */
    private static String trend(String key) {
        com.google.gson.JsonArray days = PriceBook.history(key);
        if (days.size() < 2) {
            return "";
        }
        double today = days.get(days.size() - 1).getAsJsonObject().get("avg").getAsDouble();
        double before = days.get(days.size() - 2).getAsJsonObject().get("avg").getAsDouble();
        if (!(before > 0)) {
            return "";
        }
        long pct = Math.round((today / before - 1.0) * 100.0);
        return pct == 0 ? " =" : (pct > 0 ? " ▲ " : " ▼ ") + Math.abs(pct) + "%";
    }

    private void exportCsv() {
        StringBuilder b = new StringBuilder("item,date,low,average,listings\n");
        for (String key : PriceBook.keys()) {
            for (com.google.gson.JsonElement e : PriceBook.history(key)) {
                com.google.gson.JsonObject d = e.getAsJsonObject();
                b.append('"').append(key.replace("\"", "'")).append("\",").append(d.get("date").getAsString()).append(',')
                    .append(Math.round(d.get("low").getAsDouble())).append(',').append(Math.round(d.get("avg").getAsDouble())).append(',')
                    .append(d.get("count").getAsInt()).append('\n');
            }
        }
        java.nio.file.Path file = fr.allan.zenclient.config.Config.directory().resolve("prices")
            .resolve(fr.allan.zenclient.util.WorldKey.current().replaceAll("[^\\w.\\-]", "_") + ".csv");
        try {
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.writeString(file, b.toString());
            if (MC.player != null) {
                MC.player.displayClientMessage(Component.literal("[AH Price Tracker] " + Lang.f("Prices written to %s", file)), false);
            }
        } catch (java.io.IOException e) {
            if (MC.player != null) {
                MC.player.displayClientMessage(Component.literal("[AH Price Tracker] " + e.getMessage()), false);
            }
        }
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 10L != 0L || !(MC.screen instanceof AbstractContainerScreen<?> screen)) return;
        if (!FlipText.plain(screen.getTitle().getString()).contains(this.word.get().toLowerCase())) return;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            ItemLore lore = stack.get(DataComponents.LORE);
            if (stack.isEmpty() || lore == null) continue;
            List<String> lines = new ArrayList<>();
            for (Component c : lore.lines()) lines.add(c.getString());
            if (FlipText.moneyCount(lines) != 1) continue;
            double price = FlipText.firstMoney(lines);
            if (price > 0) {
                PriceBook.record(PriceBook.key(stack), price / stack.getCount(), String.valueOf(String.join("|", lines).hashCode()));
                this.learnt++;
            }
        }
    }

    @Override
    public String info() {
        return String.valueOf(this.learnt);
    }
}
