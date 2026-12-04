package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Help while browsing /ah, from the prices the AH Price Tracker and the Auction Flipper learnt (PriceBook):
 * colours each listing by how it compares with the going price (green = cheap, red = dear) and alerts in chat when a
 * watched item is listed well under its going price. Reads only what is on screen; it never clicks.
 */
public class AhHelper extends Module {
    private final Setting.Text word = this.add(new Setting.Text("Menu word", "Word in the auction menu's title", "auction"));
    private final Setting.Bool highlight = this.add(new Setting.Bool("Highlight deals", "Green listings are under the going price, red ones over it", true));
    private final Setting.Number cheap = this.add(new Setting.Number("Cheap under", "A listing is a deal when it costs this % under the going price", 15.0, 1.0, 80.0));
    private final Setting.Number dear = this.add(new Setting.Number("Dear over", "A listing is overpriced when it costs this % over the going price", 30.0, 5.0, 300.0));
    private final Setting.ItemList watch = this.add(new Setting.ItemList("Price alerts", "Items to alert you about when one is listed under the going price"));
    private final Setting.Number alertUnder = this.add(new Setting.Number("Alert under", "Alert when a watched item is this % under its going price", 20.0, 1.0, 90.0));
    private final Setting.Bool sound = this.add(new Setting.Bool("Alert sound", "Play a sound with each alert", true));
    private final Set<String> alerted = new HashSet<>();
    private long ticks;

    public AhHelper() {
        super(
            "AH Helper",
            "In /ah, colours listings green when cheap and red when overpriced compared with the going price, and alerts you when an item you watch is listed cheap.",
            Category.UTILITY
        );
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof ContainerScreen chest) {
                ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> this.draw(chest, g));
            }
        });
    }

    private boolean isAuction(ContainerScreen screen) {
        String w = this.word.get().trim().toLowerCase();
        return !w.isEmpty() && FlipText.plain(screen.getTitle().getString()).contains(w);
    }

    /** The listing's price for the whole stack: the only $ amount in its lore. NaN if it has none or several. */
    private static double listing(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return Double.NaN;
        }
        List<String> lines = new ArrayList<>();
        for (Component c : lore.lines()) {
            lines.add(c.getString());
        }
        return FlipText.moneyCount(lines) == 1 ? FlipText.firstMoney(lines) : Double.NaN;
    }

    /** Listing slots: the chest part only, without a 6-row menu's bottom row of buttons. */
    private static List<Slot> listings(ContainerScreen screen) {
        List<Slot> out = new ArrayList<>();
        int size = screen.getMenu().getRowCount() * 9;
        int buttons = size >= 54 ? size - 9 : size;
        for (Slot slot : screen.getMenu().slots) {
            if (!(slot.container instanceof Inventory) && slot.index < buttons && slot.hasItem()) {
                out.add(slot);
            }
        }
        return out;
    }

    /** Price of one item in a listing compared with the going price: below 1 is cheaper. NaN if either is unknown. */
    private static double ratio(ItemStack stack) {
        double price = listing(stack);
        double usual = PriceBook.price(stack);
        return Double.isNaN(price) || Double.isNaN(usual) || usual <= 0.0 ? Double.NaN : price / stack.getCount() / usual;
    }

    private void draw(ContainerScreen screen, GuiGraphics g) {
        if (!this.isActive() || !this.highlight.get() || !this.isAuction(screen)) {
            return;
        }
        // a chest screen is 176 wide and 114 + 18 per row high, centred
        int left = (screen.width - 176) / 2;
        int top = (screen.height - (114 + screen.getMenu().getRowCount() * 18)) / 2;
        for (Slot slot : listings(screen)) {
            double r = ratio(slot.getItem());
            if (Double.isNaN(r)) {
                continue;
            }
            int color = r <= 1.0 - this.cheap.get() / 100.0 ? 0x6633DD66 : r >= 1.0 + this.dear.get() / 100.0 ? 0x66E04848 : 0;
            if (color != 0) {
                int x = left + slot.x;
                int y = top + slot.y;
                g.fill(x, y, x + 16, y + 16, color);
            }
        }
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 10L != 0L || !(MC.screen instanceof ContainerScreen screen) || !this.isAuction(screen)) {
            return;
        }
        Set<String> watched = new HashSet<>(this.watch.paths());
        if (watched.isEmpty()) {
            return;
        }
        for (Slot slot : listings(screen)) {
            ItemStack stack = slot.getItem();
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            double r = ratio(stack);
            if (!watched.contains(id) || Double.isNaN(r) || r > 1.0 - this.alertUnder.get() / 100.0) {
                continue;
            }
            double price = listing(stack);
            String sig = id + "#" + stack.getCount() + "#" + price;
            if (this.alerted.add(sig)) {
                MC.player.displayClientMessage(
                    Component.literal(
                        "[AH Helper] "
                            + Lang.f(
                                "%s x%d for %s: %d%% under the going price",
                                stack.getHoverName().getString(),
                                stack.getCount(),
                                FlipText.format(price),
                                Math.round((1.0 - r) * 100.0)
                            )
                    ),
                    false
                );
                if (this.sound.get()) {
                    MC.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.4F);
                }
                if (this.alerted.size() > 2000) {
                    this.alerted.clear();
                }
            }
        }
    }
}
