package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipHistory;
import fr.allan.zenclient.util.FlipMath;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Flips items through the server's own menus (/orders, /ah), read from item names and lore.
 * Fill orders buys auction listings that sell for less than a buy order pays and delivers them to that order.
 * Snipe and relist buys the cheapest listing when it is well under the next one and lists it again just under that.
 */
public class AuctionFlipper extends Module {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final int COLOR = 0xFFFFC94D;
    private static final int MENU_TIMEOUT = 100;
    private static final int MAX_BUYS = 8;
    private static final long DUMP_LIMIT = 2_000_000L;
    private static final long CHECK_LISTINGS_MS = 60_000L;
    // DonutSMP's auction menu button that shows your own listings
    private static final String YOUR_ITEMS = "your items";
    private final Setting.Choice<AuctionFlipper.Mode> mode = this.add(
        new Setting.Choice<>(
            "Mode",
            "Scan only lists deals in chat. Fill orders buys listings cheaper than a buy order pays and delivers them. Snipe and relist buys the cheapest listing when it is well under the next one and sells it again just under that. Buy and sell does both",
            AuctionFlipper.Mode.SCAN
        )
    );
    private final Setting.Choice<AuctionFlipper.Source> source = this.add(
        new Setting.Choice<>(
            "Find deals in",
            "Recent listings watches the newest auction listings of every item and only looks closer at ones that seem cheap (fast). Items to flip checks the items in that list one by one",
            AuctionFlipper.Source.RECENT
        )
    );
    private final Setting.ItemList items = this.add(
        new Setting.ItemList(
            "Items to flip",
            "Click to choose the items to check",
            "minecraft:diamond",
            "minecraft:netherite_ingot",
            "minecraft:elytra",
            "minecraft:totem_of_undying",
            "minecraft:shulker_shell"
        )
    );
    private final Setting.Text minProfit = this.add(new Setting.Text("Min profit", "Smallest profit a flip must make (e.g. 2K)", "1K"));
    private final Setting.Number minMargin = this.add(new Setting.Number("Min margin", "Smallest profit a flip must make, in % of what it costs", 5.0, 0.0, 100.0));
    private final Setting.Number maxMargin = this.add(
        new Setting.Number("Max margin", "Skip deals that look too good, in %: usually a misread price or a trap", 200.0, 20.0, 1000.0)
    );
    private final Setting.Text maxPrice = this.add(new Setting.Text("Max price", "Never pay more than this for one listing", "100K"));
    private final Setting.Text budget = this.add(new Setting.Text("Budget", "Stop buying after spending this much (counts again from 0 each time it is switched on)", "500K"));
    private final Setting.Number undercut = this.add(
        new Setting.Number("Undercut", "Snipe and relist: how far under the next cheapest listing it relists, in %", 1.0, 0.0, 10.0)
    );
    private final Setting.Number maxListings = this.add(
        new Setting.Number("Max listings", "Snipe and relist: stop sniping while this many of its items are still on the auction", 5.0, 1.0, 50.0)
    );
    private final Setting.Number auctionFee = this.add(new Setting.Number("Auction fee", "Cut the server takes when an auction listing sells, in %", 0.0, 0.0, 30.0));
    private final Setting.Number orderFee = this.add(new Setting.Number("Order fee", "Cut the server takes from order payments, in %", 0.0, 0.0, 30.0));
    private final Setting.Number pages = this.add(new Setting.Number("Auction pages", "Auction pages to read per item", 1.0, 1.0, 5.0));
    private final Setting.Number actionDelay = this.add(
        new Setting.Number("Action delay", "Ticks between clicks and commands (raise it if the server kicks you)", 8.0, 2.0, 40.0)
    );
    private final Setting.Number cycleDelay = this.add(new Setting.Number("Cycle delay", "Seconds to wait before checking the next item", 5.0, 1.0, 120.0));
    private final Setting.Number priceMemory = this.add(
        new Setting.Number("Price memory", "How long the prices it has seen count, in hours. They are saved, so it starts with them next time", 6.0, 0.5, 48.0)
    );
    private final Setting.Text priceWord = this.add(new Setting.Text("Price word", "Word on the auction lore line that has the price", "price"));
    private final Setting.Text orderWord = this.add(new Setting.Text("Order price word", "Word on the order lore line that has the price per item", "each"));
    private final Setting.Text confirmWord = this.add(new Setting.Text("Confirm button", "Text on the menus' confirm button", "confirm"));
    private final Setting.Text nextWord = this.add(new Setting.Text("Next page button", "Text on the auction menu's next page button", "next"));
    private final Setting.Text server = this.add(new Setting.Text("Server", "Only run on servers whose address contains this (empty = any server)", "donutsmp"));
    private final Setting.Bool saveMenus = this.add(
        new Setting.Bool("Save menus", "Write every menu it reads to config/zenclient/flipper/menus.txt (send it over if prices are misread)", true)
    );
    private final Setting.Action report = this.add(new Setting.Action("Report", "Show what it bought, sold and still holds", this::printReport));
    private AuctionFlipper.Phase phase = AuctionFlipper.Phase.IDLE;
    private int ticks;
    private int next;
    private String item;
    private int lastMenu = -1;
    private int lastMenuSig;
    private int seenSig;
    private int stable;
    private int page;
    private int buys;
    private int before;
    private int attempts;
    // auction reopened for the current item (after a buy or a failed one)
    private int reopens;
    // ticks in the current phase, kept across the waits that reset ticks
    private int phaseTicks;
    private Phase watched;
    private long lastError;
    private int extra;
    private int gone;
    private double payEach;
    private boolean sorted = true;
    private double pageTop;
    private boolean warnedSort;
    private boolean warnedFilter;
    private int sortClicks;
    private long lastUnstick;
    // prices it has seen per item (plain items only), to spot a cheap new listing without searching every item;
    // saved per server in flipper/prices.json
    private final Map<String, ArrayDeque<AuctionFlipper.Seen>> prices = new HashMap<>();
    private String pricesServer;
    private boolean pricesDirty;
    private long pricesSaved;
    private FlipHistory history;
    // new listings it already searched for, so each gets one closer look
    private final Set<String> checked = new LinkedHashSet<>();
    private long lastCheck;
    private int returnSlot = -1;
    private int sellSlot;
    private int sellCount;
    private long sellTotal;
    private double sellCost;
    private boolean sellAbove;
    // the server's last chat message while it is on, cleared before each purchase and listing
    private String serverReply;
    private AuctionFlipper.Deal deal;
    private AuctionFlipper.Held delivering;
    private AuctionFlipper.Held relisting;
    private final Map<String, AuctionFlipper.Order> orders = new HashMap<>();
    private final List<AuctionFlipper.Listing> seen = new ArrayList<>();
    private final Set<String> skip = new HashSet<>();
    private final Map<String, AuctionFlipper.Held> held = new LinkedHashMap<>();
    private List<AuctionFlipper.Listed> listed = new ArrayList<>();
    private final List<AuctionFlipper.Listed> unclaimed = new ArrayList<>();
    private final ArrayDeque<String[]> events = new ArrayDeque<>();
    private final ArrayDeque<Integer> fill = new ArrayDeque<>();
    private double spent;
    private double earned;
    private double profit;
    private int flips;

    public AuctionFlipper() {
        super(
            "Auction Flipper",
            "Flips auction items: fills buy orders with cheaper listings, or snipes listings well under the rest and relists them.",
            Category.UTILITY
        );
        this.restoreOnLoad = false;
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && this.isActive()) {
                this.serverReply = message.getString();
                this.write("    server: " + this.serverReply + "\n");
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (this.pricesDirty) {
                this.savePrices();
            }
        });
    }

    @Override
    public void onEnable() {
        this.go(AuctionFlipper.Phase.IDLE);
        this.spent = 0.0;
        this.earned = 0.0;
        this.profit = 0.0;
        this.flips = 0;
        this.lastCheck = 0L;
        this.warnedSort = false;
        this.skip.clear();
        if (!this.serverAllowed()) {
            this.say(Lang.f("This only runs on servers matching \"%s\" (see the Server setting)", ((String)this.server.get()).trim()), true);
            this.setActive(false);
            return;
        }
        if (this.mode.get() != AuctionFlipper.Mode.SCAN && Double.isNaN(this.money(this.budget))) {
            this.say(Lang.t("Set a Budget first (e.g. 500K)"), true);
            this.setActive(false);
            return;
        }
        this.loadPrices();
        this.write("=== " + LocalTime.now().withNano(0) + "  switched on, mode " + this.mode.get().name() + "\n");
    }

    @Override
    public void onDisable() {
        if (this.phase != AuctionFlipper.Phase.IDLE && this.phase != AuctionFlipper.Phase.COOLDOWN && MC.screen instanceof AbstractContainerScreen) {
            MC.screen.onClose();
        }
        this.restoreSlot();
        this.go(AuctionFlipper.Phase.IDLE);
        if (this.pricesDirty) {
            this.savePrices();
        }
        int count = 0;
        for (AuctionFlipper.Held h : this.held.values()) {
            count += h.count;
        }
        if (count > 0) {
            this.say(Lang.f("You still hold %d items it bought; switch it back on to deliver them, or Report for the list", count), true);
        }
    }

    @Override
    public void onReload() {
        this.restoreSlot();
        this.go(AuctionFlipper.Phase.IDLE);
    }

    @Override
    public String info() {
        String m = this.mode.get() == AuctionFlipper.Mode.SCAN ? Lang.t("scan") : FlipText.format(this.profit);
        return this.item == null ? m : m + " " + this.item;
    }

    private void go(AuctionFlipper.Phase next) {
        this.phase = next;
        this.ticks = 0;
        this.stable = 0;
        this.seenSig = 0;
    }

    @Override
    public void onTick() {
        LocalPlayer player = MC.player;
        if (player == null || MC.level == null || MC.gameMode == null || player.connection == null) {
            this.go(AuctionFlipper.Phase.IDLE);
            return;
        }
        if (this.pricesDirty && System.currentTimeMillis() - this.pricesSaved > 120_000L) {
            this.savePrices();
        }
        this.ticks++;
        if (this.phase != this.watched) {
            this.watched = this.phase;
            this.phaseTicks = 0;
        }
        // Watchdog: no step should take 30 s; if one does, the menu did something it does not understand
        if (this.phase != AuctionFlipper.Phase.IDLE && this.phase != AuctionFlipper.Phase.COOLDOWN && ++this.phaseTicks > 600) {
            this.say(Lang.f("Stuck at %s, so it closed the menu and will try again", this.phase.name().toLowerCase(Locale.ROOT)), false);
            this.write("=== " + LocalTime.now().withNano(0) + "  watchdog: stuck in " + this.phase + " on " + this.item + "\n");
            if (MC.screen instanceof AbstractContainerScreen) {
                MC.screen.onClose();
            }
            this.restoreSlot();
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        try {
            this.step(player);
        } catch (RuntimeException e) {
            // A menu it could not read must not crash the game or leave it clicking: close, log, wait, carry on
            LOGGER.error("[Auction Flipper] error in {}", this.phase, e);
            this.write("=== " + LocalTime.now().withNano(0) + "  error in " + this.phase + ": " + e + "\n");
            if (System.currentTimeMillis() - this.lastError > 30_000L) {
                this.say(Lang.f("Something went wrong (%s), it paused and will try again", e.getClass().getSimpleName()), true);
            }
            this.lastError = System.currentTimeMillis();
            if (MC.screen instanceof AbstractContainerScreen) {
                MC.screen.onClose();
            }
            this.go(AuctionFlipper.Phase.COOLDOWN);
        }
    }

    private void step(LocalPlayer player) {
        switch (this.phase) {
            case IDLE -> this.tickIdle(player);
            case ORDERS -> this.tickOrders(player);
            case OPEN_AUCTION -> this.tickOpenAuction(player);
            case AUCTION -> this.tickAuction(player);
            case YOUR_ITEMS -> this.tickYourItems(player);
            case CONFIRM -> this.tickConfirm(player);
            case BOUGHT -> this.tickBought(player);
            case DELIVER_ORDERS -> this.tickDeliverOrders(player);
            case DELIVER_MENU -> this.tickDeliverMenu(player);
            case FILL -> this.tickFill(player);
            case DELIVERED -> this.tickDelivered(player);
            case RELIST -> this.tickRelist(player);
            case SELL -> this.tickSell(player);
            case LISTING -> this.tickListing(player);
            case FEED -> this.tickFeed(player);
            case COOLDOWN -> {
                if (this.ticks >= ((Double)this.cycleDelay.get()).intValue() * 20) {
                    this.go(AuctionFlipper.Phase.IDLE);
                }
            }
        }
    }

    // ---- choosing what to do ----

    private void tickIdle(LocalPlayer player) {
        if (MC.screen != null || this.ticks < this.delay() || !this.serverAllowed()) {
            return;
        }
        this.reconcile(player);
        for (AuctionFlipper.Held h : this.held.values()) {
            if (h.count > 0 && !h.stuck) {
                if (h.relist) {
                    // read the auction again for the current price, then relist
                    this.item = h.item;
                    this.buys = 0;
                    this.orders.clear();
                    this.go(AuctionFlipper.Phase.OPEN_AUCTION);
                } else {
                    this.startDeliver(player, h);
                }
                return;
            }
        }
        if (System.currentTimeMillis() - this.lastUnstick > 60_000L) {
            // give held items another chance every minute
            this.lastUnstick = System.currentTimeMillis();
            for (AuctionFlipper.Held h : this.held.values()) {
                h.stuck = false;
            }
        }
        if (this.source.get() == AuctionFlipper.Source.RECENT && this.usesSnipes()) {
            this.sortClicks = 0;
            this.page = 1;
            this.unclaimed.clear();
            this.unclaimed.addAll(this.listed);
            this.command(player, "ah");
            this.go(AuctionFlipper.Phase.FEED);
            return;
        }
        List<String> list = this.itemList();
        if (list.isEmpty()) {
            this.say(Lang.t("Add item ids to Items to flip"), true);
            this.setActive(false);
            return;
        }
        if (this.next % list.size() == 0) {
            // new round: give held items another chance
            for (AuctionFlipper.Held h : this.held.values()) {
                h.stuck = false;
            }
        }
        this.item = list.get(this.next++ % list.size());
        this.buys = 0;
        this.attempts = 0;
        this.reopens = 0;
        this.orders.clear();
        if (!this.usesOrders()) {
            this.go(AuctionFlipper.Phase.OPEN_AUCTION);
        } else {
            this.command(player, "orders " + this.query(this.item));
            this.go(AuctionFlipper.Phase.ORDERS);
        }
    }

    private void tickOrders(LocalPlayer player) {
        if (!this.ready(player, "/orders")) {
            return;
        }
        this.dump("orders " + this.item, player);
        this.readOrders(player);
        MC.screen.onClose();
        if (this.orders.isEmpty() && !this.usesSnipes()) {
            this.quiet(Lang.f("%s: no buy orders", this.item));
            this.go(AuctionFlipper.Phase.COOLDOWN);
        } else {
            this.go(AuctionFlipper.Phase.OPEN_AUCTION);
        }
    }

    private void tickOpenAuction(LocalPlayer player) {
        if (this.ticks < this.delay()) {
            return;
        }
        if (MC.screen != null) {
            MC.screen.onClose();
            return;
        }
        this.page = 1;
        this.pageTop = 0.0;
        this.sortClicks = 0;
        this.seen.clear();
        this.unclaimed.clear();
        this.unclaimed.addAll(this.listed);
        this.command(player, "ah " + this.query(this.item));
        this.go(AuctionFlipper.Phase.AUCTION);
    }

    private void tickAuction(LocalPlayer player) {
        if (!this.ready(player, this.page == 1 ? "/ah" : null)) {
            if (this.page > 1 && this.ticks > MENU_TIMEOUT) {
                // the next page button did nothing: that was the last page
                this.finishAuction(player);
            }
            return;
        }
        if (this.page == 1 && !this.ensureSort(player, "lowest price")) {
            return;
        }
        this.dump("auction " + this.item + " page " + this.page, player);
        List<AuctionFlipper.Listing> onPage = this.readPage(player, false);
        this.seen.addAll(onPage);
        long now = System.currentTimeMillis();
        for (AuctionFlipper.Listing l : onPage) {
            this.notePrice(l, now);
        }
        AuctionFlipper.Deal pick = null;
        if (this.mode.get() != AuctionFlipper.Mode.SCAN) {
            // an order pays straight away, so it goes first
            pick = this.usesOrders() ? this.pickOrderDeal(player, onPage) : null;
            if (pick == null && this.usesSnipes()) {
                pick = this.pickSnipe(player, onPage);
            }
        }
        if (pick != null) {
            this.deal = pick;
            this.before = this.count(player, pick.listing.key);
            this.serverReply = null;
            this.click(player, pick.listing.slot);
            this.go(AuctionFlipper.Phase.CONFIRM);
            return;
        }
        int button = this.page < ((Double)this.pages.get()).intValue() ? this.findButton(player, (String)this.nextWord.get(), -1) : -1;
        if (button >= 0) {
            this.page++;
            this.click(player, button);
            this.go(AuctionFlipper.Phase.AUCTION);
            return;
        }
        this.finishAuction(player);
    }

    private void finishAuction(LocalPlayer player) {
        if (this.buys == 0) {
            this.reportDeals();
        }
        if (!this.listed.isEmpty() && System.currentTimeMillis() - this.lastCheck > CHECK_LISTINGS_MS && this.menuOpen(player)) {
            int button = this.findButton(player, YOUR_ITEMS, -1);
            if (button >= 0) {
                this.lastCheck = System.currentTimeMillis();
                this.click(player, button);
                this.go(AuctionFlipper.Phase.YOUR_ITEMS);
                return;
            }
        }
        this.afterAuction(player);
    }

    private void afterAuction(LocalPlayer player) {
        if (MC.screen instanceof AbstractContainerScreen) {
            MC.screen.onClose();
        }
        AuctionFlipper.Held h = this.heldFor(this.item);
        if (h == null) {
            this.go(AuctionFlipper.Phase.COOLDOWN);
        } else if (h.relist) {
            this.planRelist(player, h);
        } else {
            this.startDeliver(player, h);
        }
    }

    // ---- watching recent listings ----

    /** Reads the newest listings of every item and searches the one that looks most underpriced. */
    private void tickFeed(LocalPlayer player) {
        if (!this.ready(player, "/ah")) {
            return;
        }
        if (!this.ensureSort(player, "recently listed")) {
            return;
        }
        this.dump("recent listings", player);
        long now = System.currentTimeMillis();
        AuctionFlipper.Listing best = null;
        double bestGain = 0.0;
        for (AuctionFlipper.Listing l : this.readPage(player, true)) {
            if (l.own || l.key.indexOf('|') >= 0) {
                continue;
            }
            // judged before its own price is noted, so it is not compared with itself
            double gain = this.checked.contains(l.sig) ? Double.NaN : this.estimate(l, now);
            this.notePrice(l, now);
            if (!Double.isNaN(gain) && gain > bestGain) {
                bestGain = gain;
                best = l;
            }
        }
        MC.screen.onClose();
        if (best == null) {
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        this.checked.add(best.sig);
        if (this.checked.size() > 5000) {
            Iterator<String> it = this.checked.iterator();
            it.next();
            it.remove();
        }
        this.item = best.key;
        this.buys = 0;
        this.attempts = 0;
        this.reopens = 0;
        this.orders.clear();
        this.quiet(Lang.f("%s: %d listed for %s, about %s under the others; checking", best.key, best.count, FlipText.format(best.price), FlipText.format(bestGain)));
        this.go(AuctionFlipper.Phase.OPEN_AUCTION);
    }

    /**
     * Rough profit of sniping {@code l}, from the prices it remembers for that item (see {@link FlipMath#estimate}).
     * NaN when it does not know enough or the deal would not pass the limits. The search that follows checks it
     * against the live auction.
     */
    private double estimate(AuctionFlipper.Listing l, long now) {
        ArrayDeque<AuctionFlipper.Seen> known = this.prices.get(l.key);
        if (known == null) {
            return Double.NaN;
        }
        List<Double> units = new ArrayList<>();
        long memory = this.priceMemoryMs();
        for (AuctionFlipper.Seen s : known) {
            if (now - s.time <= memory && !s.sig.equals(l.sig)) {
                units.add(s.unit);
            }
        }
        double gain = FlipMath.estimate(units, l.count, l.price, (Double)this.undercut.get(), (Double)this.auctionFee.get());
        if (Double.isNaN(gain)) {
            return Double.NaN;
        }
        double margin = gain / l.price * 100.0;
        boolean affordable = this.mode.get() == AuctionFlipper.Mode.SCAN || this.withinBudget(l.price);
        return this.passes(l, gain, margin) && affordable ? gain : Double.NaN;
    }

    private void notePrice(AuctionFlipper.Listing l, long now) {
        // only prices it is sure of: a guessed one would skew every estimate after it
        if (l.own || !l.sure || l.key.indexOf('|') >= 0) {
            return;
        }
        ArrayDeque<AuctionFlipper.Seen> known = this.prices.computeIfAbsent(l.key, k -> new ArrayDeque<>());
        long memory = this.priceMemoryMs();
        known.removeIf(s -> s.sig.equals(l.sig) || now - s.time > memory);
        known.addLast(new AuctionFlipper.Seen(l.price / l.count, now, l.sig));
        fr.allan.zenclient.util.PriceBook.record(l.key, l.price / l.count, l.sig);
        while (known.size() > 40) {
            known.removeFirst();
        }
        this.pricesDirty = true;
    }

    private long priceMemoryMs() {
        return (long)((Double)this.priceMemory.get() * 3_600_000.0);
    }

    /** The server's address, the key for the saved prices and the history. */
    private static String serverKey() {
        ServerData data = MC.getCurrentServer();
        return data == null ? "singleplayer" : data.ip.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9.\\-_:]", "_");
    }

    private Path pricesFile() {
        return Config.directory().resolve("flipper").resolve("prices.json");
    }

    private FlipHistory history() {
        if (this.history == null) {
            this.history = new FlipHistory(Config.directory().resolve("flipper").resolve("history.json"));
        }
        return this.history;
    }

    /** Takes the prices saved for this server that are still within Price memory, so a new session doesn't start blind. */
    private void loadPrices() {
        String key = serverKey();
        if (key.equals(this.pricesServer)) {
            return;
        }
        if (this.pricesDirty) {
            this.savePrices();
        }
        this.prices.clear();
        this.pricesServer = key;
        long now = System.currentTimeMillis();
        long memory = this.priceMemoryMs();
        try {
            JsonObject all = JsonParser.parseString(Files.readString(this.pricesFile())).getAsJsonObject();
            JsonObject mine = all.has(key) && all.get(key).isJsonObject() ? all.getAsJsonObject(key) : new JsonObject();
            for (Map.Entry<String, JsonElement> e : mine.entrySet()) {
                ArrayDeque<AuctionFlipper.Seen> known = new ArrayDeque<>();
                for (JsonElement s : e.getValue().getAsJsonArray()) {
                    JsonArray a = s.getAsJsonArray();
                    long time = a.get(1).getAsLong();
                    if (now - time <= memory) {
                        known.addLast(new AuctionFlipper.Seen(a.get(0).getAsDouble(), time, a.get(2).getAsString()));
                    }
                }
                if (!known.isEmpty()) {
                    this.prices.put(e.getKey(), known);
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        if (!this.prices.isEmpty()) {
            this.quiet(Lang.f("Remembers prices of %d items from earlier", this.prices.size()));
        }
    }

    private void savePrices() {
        this.pricesDirty = false;
        this.pricesSaved = System.currentTimeMillis();
        if (this.pricesServer == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long memory = this.priceMemoryMs();
        JsonObject all;
        try {
            all = JsonParser.parseString(Files.readString(this.pricesFile())).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            all = new JsonObject();
        }
        JsonObject mine = new JsonObject();
        for (Map.Entry<String, ArrayDeque<AuctionFlipper.Seen>> e : this.prices.entrySet()) {
            JsonArray list = new JsonArray();
            for (AuctionFlipper.Seen s : e.getValue()) {
                if (now - s.time <= memory) {
                    JsonArray a = new JsonArray();
                    a.add(s.unit);
                    a.add(s.time);
                    a.add(s.sig == null ? "" : s.sig);
                    list.add(a);
                }
            }
            if (!list.isEmpty()) {
                mine.add(e.getKey(), list);
            }
        }
        all.add(this.pricesServer, mine);
        try {
            Path file = this.pricesFile();
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling("prices.json.tmp");
            Files.writeString(temp, all.toString());
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        }
    }

    /**
     * Clicks the auction's Filter button until {@code wanted} ("lowest price", "recently listed") is the option that is on.
     * True when it is, or when it can't tell (the page is then read as it is); false right after a click, while the menu updates.
     */
    private boolean ensureSort(LocalPlayer player, String wanted) {
        Slot button = null;
        for (Slot slot : this.menuSlots(player)) {
            if (slot.index >= 45 && FlipText.plain(slot.getItem().getHoverName().getString()).contains("filter")) {
                button = slot;
                break;
            }
        }
        if (button == null) {
            return true;
        }
        String on = selectedOption(button.getItem());
        if (on != null && on.contains(wanted)) {
            return true;
        }
        if (on == null || this.sortClicks >= 4) {
            if (!this.warnedFilter) {
                this.warnedFilter = true;
                this.say(Lang.f("Can't tell or change which auction Filter is on: set it to %s by hand in /ah", wanted), true);
            }
            return true;
        }
        this.sortClicks++;
        this.click(player, button.index);
        this.ticks = 0;
        return false;
    }

    /** The Filter option that is on: the one line drawn differently from the other options. Null if it can't tell. */
    private static String selectedOption(ItemStack filter) {
        ItemLore lore = filter.get(DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        List<String> names = new ArrayList<>();
        List<String> styles = new ArrayList<>();
        for (Component line : lore.lines()) {
            if (isOption(line.getString())) {
                names.add(FlipText.plain(line.getString()).replaceAll("[^a-z ]", "").trim());
                styles.add(styleOf(line));
            }
        }
        if (names.size() < 3 || new HashSet<>(styles).size() != 2) {
            return null;
        }
        for (int i = 0; i < styles.size(); i++) {
            if (Collections.frequency(styles, styles.get(i)) == 1) {
                return names.get(i);
            }
        }
        return null;
    }

    /** A lore line like "▪ Lowest Price": a bullet, then words. */
    private static boolean isOption(String text) {
        String t = text.strip();
        return t.length() > 2 && !Character.isLetterOrDigit(t.charAt(0)) && t.charAt(0) != '$' && t.chars().anyMatch(Character::isLetter);
    }

    /** The bullet and the colour and decorations of each part of a line, e.g. "▪ #55FF55+bold". */
    private static String styleOf(Component line) {
        StringBuilder b = new StringBuilder();
        line.visit((style, text) -> {
            if (!text.isBlank()) {
                b.append(style.getColor() == null ? "plain" : style.getColor().serialize());
                if (style.isBold()) {
                    b.append("+bold");
                }
                if (style.isItalic()) {
                    b.append("+italic");
                }
                if (style.isUnderlined()) {
                    b.append("+underline");
                }
                if (style.isStrikethrough()) {
                    b.append("+strike");
                }
                b.append(' ');
            }
            return Optional.empty();
        }, Style.EMPTY);
        return line.getString().strip().charAt(0) + " " + b.toString().trim();
    }

    // ---- buying ----

    private boolean canBuy(LocalPlayer player) {
        return this.buys < MAX_BUYS && player.getInventory().getFreeSlot() >= 0;
    }

    private boolean withinBudget(double price) {
        double cap = this.money(this.budget);
        return !Double.isNaN(cap) && this.spent + price <= cap;
    }

    private boolean passes(AuctionFlipper.Listing l, double gain, double margin) {
        double least = this.money(this.minProfit);
        double most = this.money(this.maxPrice);
        return gain >= (Double.isNaN(least) ? 0.0 : least)
            && margin >= (Double)this.minMargin.get()
            && margin <= (Double)this.maxMargin.get()
            && (Double.isNaN(most) || l.price <= most);
    }

    /** What a listing brings delivered to the best order for it, or null if no order takes it. */
    private AuctionFlipper.Deal orderDeal(AuctionFlipper.Listing l) {
        AuctionFlipper.Order o = this.orders.get(l.key);
        if (o == null || l.own) {
            return null;
        }
        double gain = l.count * o.unit * (1.0 - (Double)this.orderFee.get() / 100.0) - l.price;
        double margin = gain / l.price * 100.0;
        return new AuctionFlipper.Deal(l, gain, margin, this.passes(l, gain, margin), l.sure && o.sure, o.unit, 0.0, false);
    }

    private AuctionFlipper.Deal pickOrderDeal(LocalPlayer player, List<AuctionFlipper.Listing> onPage) {
        if (!this.canBuy(player)) {
            return null;
        }
        AuctionFlipper.Deal best = null;
        for (AuctionFlipper.Listing l : onPage) {
            AuctionFlipper.Deal d = this.orderDeal(l);
            if (d == null || !d.good || !d.sure || this.skip.contains(l.sig) || !this.withinBudget(l.price)) {
                continue;
            }
            AuctionFlipper.Order o = this.orders.get(l.key);
            AuctionFlipper.Held h = this.held.get(l.key);
            long room = (o.remaining < 0 ? 64 : o.remaining) - (h == null ? 0 : h.count);
            if (l.count <= room && (best == null || d.profit > best.profit)) {
                best = d;
            }
        }
        return best;
    }

    /** The cheapest listing of the item, priced against the next cheapest one it would be relisted under. Null if under 3 to compare. */
    private AuctionFlipper.Deal snipe(List<AuctionFlipper.Listing> all) {
        List<AuctionFlipper.Listing> list = new ArrayList<>();
        for (AuctionFlipper.Listing l : all) {
            if (l.key.equals(this.item) && !l.own) {
                list.add(l);
            }
        }
        double[] price = new double[list.size()];
        int[] count = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            price[i] = list.get(i).price;
            count[i] = list.get(i).count;
        }
        FlipMath.Snipe s = FlipMath.snipe(price, count, (Double)this.undercut.get(), (Double)this.auctionFee.get());
        if (s == null) {
            return null;
        }
        AuctionFlipper.Listing l = list.get(s.index());
        // pages are sorted by total price: past the dearest listing read, a cheaper stack could sit on a page it did not read
        boolean known = s.total() <= this.pageTop;
        return new AuctionFlipper.Deal(l, s.gain(), s.margin(), known && this.passes(l, s.gain(), s.margin()), l.sure, s.total(), s.nextUnit(), true);
    }

    private AuctionFlipper.Deal pickSnipe(LocalPlayer player, List<AuctionFlipper.Listing> onPage) {
        if (!this.canBuy(player) || !this.sorted) {
            return null;
        }
        int active = this.listed.size();
        for (AuctionFlipper.Held h : this.held.values()) {
            if (h.relist && h.count > 0) {
                active++;
            }
        }
        if (active >= ((Double)this.maxListings.get()).intValue()) {
            return null;
        }
        AuctionFlipper.Deal d = this.snipe(this.seen);
        if (d == null || !d.good || !d.sure || this.skip.contains(d.listing.sig) || !this.withinBudget(d.listing.price) || !onPage.contains(d.listing)) {
            return null;
        }
        // stacks that merge with the player's own could not be told apart when relisting
        AuctionFlipper.Held h = this.held.get(d.listing.key);
        if (d.listing.maxStack > 1 && this.count(player, d.listing.key) != (h == null ? 0 : h.count)) {
            return null;
        }
        return d;
    }

    private void tickConfirm(LocalPlayer player) {
        AuctionFlipper.Listing l = this.deal.listing;
        if (this.count(player, l.key) > this.before) {
            // bought straight away, no confirm menu
            this.go(AuctionFlipper.Phase.BOUGHT);
            return;
        }
        if (this.purchaseRefused()) {
            this.say(this.serverReply, false);
            this.skip.add(l.sig);
            this.retryAuction();
            return;
        }
        if (!this.ready(player, null)) {
            if (this.ticks > MENU_TIMEOUT) {
                this.skip.add(l.sig);
                this.retryAuction();
            }
            return;
        }
        this.dump("confirm " + l.key, player);
        Slot shown = null;
        for (Slot slot : this.menuSlots(player)) {
            if (key(slot.getItem()).equals(l.key) && slot.getItem().getCount() == l.count) {
                shown = slot;
                break;
            }
        }
        double shownPrice = shown == null ? Double.NaN : this.listingPrice(lore(shown.getItem()));
        if (shown == null || !Double.isNaN(shownPrice) && Math.abs(shownPrice - l.price) > l.price * 0.01) {
            this.say(Lang.t("The confirm menu shows a different item or price, so the purchase was cancelled"), false);
            this.skip.add(l.sig);
            this.retryAuction();
            return;
        }
        int button = this.findButton(player, (String)this.confirmWord.get(), shown.index);
        if (button < 0) {
            this.say(Lang.f("No button matching \"%s\" in the confirm menu, so the purchase was cancelled", ((String)this.confirmWord.get()).trim()), true);
            this.skip.add(l.sig);
            this.retryAuction();
            return;
        }
        this.click(player, button);
        this.go(AuctionFlipper.Phase.BOUGHT);
    }

    private void tickBought(LocalPlayer player) {
        AuctionFlipper.Listing l = this.deal.listing;
        int now = this.count(player, l.key);
        if (now > this.before && this.ticks >= 6) {
            boolean snipe = this.deal.snipe;
            AuctionFlipper.Held h = this.held.computeIfAbsent(l.key, k -> new AuctionFlipper.Held(k, this.item));
            h.count += now - this.before;
            h.cost += l.price;
            h.relist = snipe;
            if (snipe) {
                h.refUnit = this.deal.nextUnit;
            }
            this.spent += l.price;
            this.history().bought(serverKey(), l.price);
            this.buys++;
            this.say(
                Lang.f(
                    snipe ? "Bought %d %s for %s (about %s profit once resold)" : "Bought %d %s for %s (about %s profit once delivered)",
                    now - this.before,
                    this.item,
                    FlipText.format(l.price),
                    FlipText.format(this.deal.profit)
                ),
                false
            );
            this.retryAuction();
        } else if (now <= this.before && (this.purchaseRefused() || this.ticks > MENU_TIMEOUT)) {
            this.say(this.purchaseRefused() ? this.serverReply : Lang.t("The purchase did not go through (sold already, or not enough money)"), false);
            this.skip.add(l.sig);
            this.retryAuction();
        }
    }

    /** The server said the purchase failed ("This item was already bought", not enough money...). */
    private boolean purchaseRefused() {
        if (this.serverReply == null) {
            return false;
        }
        String p = FlipText.plain(this.serverReply);
        return p.contains("already bought") || p.contains("not enough") || p.contains("afford") || p.contains("insufficient") || p.contains("no longer");
    }

    /** Close whatever is open and read the auction again, since buying changes the page. */
    private void retryAuction() {
        if (MC.screen instanceof AbstractContainerScreen) {
            MC.screen.onClose();
        }
        double cap = this.money(this.budget);
        if (++this.reopens > MAX_BUYS + 4) {
            // buys that keep failing on the same item: stop going round in circles, try again next round
            this.quiet(Lang.f("%s: too many tries, moving on", this.item));
            this.go(AuctionFlipper.Phase.COOLDOWN);
        } else if (this.buys < MAX_BUYS && !Double.isNaN(cap) && this.spent < cap) {
            this.go(AuctionFlipper.Phase.OPEN_AUCTION);
        } else {
            this.go(AuctionFlipper.Phase.IDLE);
        }
    }

    // ---- relisting (Snipe and relist) ----

    /** Items it bought that left the inventory some other way (sold to the shop, moved, used) are no longer its to sell. */
    private void reconcile(LocalPlayer player) {
        Iterator<AuctionFlipper.Held> it = this.held.values().iterator();
        while (it.hasNext()) {
            AuctionFlipper.Held h = it.next();
            int have = this.count(player, h.key);
            if (have < h.count) {
                int lost = h.count - have;
                h.cost -= h.cost / h.count * lost;
                h.count = have;
                this.say(Lang.f("%d %s it bought are no longer in your inventory, so it stops counting them", lost, h.item), true);
                if (h.count <= 0) {
                    it.remove();
                }
            }
        }
    }

    private void planRelist(LocalPlayer player, AuctionFlipper.Held h) {
        this.reconcile(player);
        if (h.count <= 0) {
            this.restoreSlot();
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        double ref = Double.MAX_VALUE;
        for (AuctionFlipper.Listing l : this.seen) {
            if (l.key.equals(h.key) && !l.own) {
                ref = Math.min(ref, l.price / l.count);
            }
        }
        if (ref == Double.MAX_VALUE) {
            // it bought the last one: go by the price it saw then
            ref = h.refUnit;
        }
        // its own stack: main inventory first, so the player's hotbar stays as it is
        int slot = -1;
        Inventory inventory = player.getInventory();
        for (int i = 9; i < 45 && slot < 0; i++) {
            int s = i % 36;
            ItemStack stack = inventory.getItem(s);
            if (!stack.isEmpty() && key(stack).equals(h.key) && stack.getCount() <= h.count) {
                slot = s;
            }
        }
        if (slot < 0) {
            h.stuck = true;
            this.restoreSlot();
            if (!h.warned) {
                h.warned = true;
                this.say(Lang.f("The %s it bought stacked together with yours, so it can't tell how many to relist; split them off by hand", h.item), true);
            }
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        int n = inventory.getItem(slot).getCount();
        double cost = h.cost / h.count * n;
        long under = FlipMath.listPrice(ref * (1.0 - (Double)this.undercut.get() / 100.0) * n);
        // never under what it paid (plus Min margin): when cheaper ones are up, it lists above them and waits its turn
        long floor = FlipMath.listPriceUp(cost * (1.0 + (Double)this.minMargin.get() / 100.0) / (1.0 - (Double)this.auctionFee.get() / 100.0));
        this.relisting = h;
        this.sellSlot = slot;
        this.sellCount = n;
        this.sellTotal = Math.max(under, floor);
        this.sellAbove = under < floor;
        this.sellCost = cost;
        this.go(AuctionFlipper.Phase.RELIST);
    }

    /** Puts the stack to sell in the main hand. */
    private void tickRelist(LocalPlayer player) {
        if (this.ticks < this.delay()) {
            return;
        }
        if (MC.screen != null) {
            MC.screen.onClose();
            return;
        }
        Inventory inventory = player.getInventory();
        if (this.returnSlot < 0) {
            this.returnSlot = inventory.getSelectedSlot();
        }
        if (this.sellSlot < 9) {
            inventory.setSelectedSlot(this.sellSlot);
        } else {
            int target = -1;
            for (int i = 0; i < 9 && target < 0; i++) {
                if (inventory.getItem(i).isEmpty()) {
                    target = i;
                }
            }
            if (target < 0) {
                target = inventory.getSelectedSlot();
            }
            MC.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, this.sellSlot, target, ClickType.SWAP, player);
            inventory.setSelectedSlot(target);
        }
        this.go(AuctionFlipper.Phase.SELL);
    }

    private void tickSell(LocalPlayer player) {
        // wait so the server knows which slot is held
        if (this.ticks < Math.max(this.delay(), 5)) {
            return;
        }
        AuctionFlipper.Held h = this.relisting;
        ItemStack hand = player.getMainHandItem();
        if (hand.isEmpty() || !key(hand).equals(h.key) || hand.getCount() != this.sellCount) {
            h.stuck = true;
            this.restoreSlot();
            this.say(Lang.f("Could not get the %s into your hand to sell it", h.item), true);
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        this.before = this.count(player, h.key);
        this.extra = 0;
        this.gone = 0;
        this.serverReply = null;
        this.command(player, "ah sell " + this.sellTotal);
        this.go(AuctionFlipper.Phase.LISTING);
    }

    private void tickListing(LocalPlayer player) {
        AuctionFlipper.Held h = this.relisting;
        boolean open = this.menuOpen(player);
        if (open && this.extra < 1 && this.ready(player, null)) {
            // the server asks to confirm the listing
            this.dump("sell confirm " + h.key, player);
            int button = this.findButton(player, (String)this.confirmWord.get(), -1);
            if (button >= 0) {
                this.click(player, button);
            } else {
                MC.screen.onClose();
                this.remember(player);
            }
            this.extra++;
            this.ticks = 0;
            return;
        }
        if (open && this.extra >= 1 && this.ticks > 20) {
            // the confirm menu stayed open after the click
            MC.screen.onClose();
            this.remember(player);
            return;
        }
        if (!open && this.count(player, h.key) < this.before) {
            if (++this.gone < 5) {
                return;
            }
            this.listed.add(new AuctionFlipper.Listed(h.key, h.item, this.sellCount, this.sellTotal, this.sellCost));
            h.count -= this.sellCount;
            h.cost -= this.sellCost;
            String text = Lang.f("Listed %d %s for %s (bought for %s)", this.sellCount, h.item, FlipText.format(this.sellTotal), FlipText.format(this.sellCost));
            this.say(this.sellAbove ? text + " " + Lang.t("(above the cheapest ones, which are under what it paid)") : text, false);
            if (h.count > 0) {
                this.planRelist(player, h);
            } else {
                this.held.remove(h.key);
                this.restoreSlot();
                this.go(AuctionFlipper.Phase.COOLDOWN);
            }
            return;
        }
        this.gone = 0;
        if (this.ticks > MENU_TIMEOUT) {
            if (MC.screen instanceof AbstractContainerScreen) {
                MC.screen.onClose();
            }
            h.stuck = true;
            this.restoreSlot();
            this.write("=== " + LocalTime.now().withNano(0) + "  listing failed: " + this.sellCount + "x " + h.key + " for " + this.sellTotal + "\n");
            this.say(
                this.serverReply == null
                    ? Lang.t("The listing did not go through and the server said nothing (it retries next round)")
                    : Lang.f("The listing did not go through, the server said: %s (it retries next round)", this.serverReply),
                true
            );
            this.go(AuctionFlipper.Phase.COOLDOWN);
        }
    }

    private void restoreSlot() {
        if (this.returnSlot >= 0 && MC.player != null) {
            MC.player.getInventory().setSelectedSlot(this.returnSlot);
        }
        this.returnSlot = -1;
    }

    /** Reads the auction's Your Items menu: its listings that are gone have sold. */
    private void tickYourItems(LocalPlayer player) {
        if (!this.ready(player, null)) {
            if (this.ticks > MENU_TIMEOUT) {
                this.afterAuction(player);
            }
            return;
        }
        this.dump("your items", player);
        List<Slot> slots = new ArrayList<>(this.menuSlots(player));
        int expired = 0;
        for (Slot slot : slots) {
            if (FlipText.mentions(lore(slot.getItem()), "expired")) {
                expired++;
            }
        }
        List<AuctionFlipper.Listed> still = new ArrayList<>();
        double fee = 1.0 - (Double)this.auctionFee.get() / 100.0;
        for (AuctionFlipper.Listed l : this.listed) {
            Slot match = null;
            for (Slot slot : slots) {
                ItemStack stack = slot.getItem();
                if (stack.getCount() == l.count && key(stack).equals(l.key)) {
                    double p = this.listingPrice(lore(stack));
                    if (Double.isNaN(p) || Math.abs(p - l.price) <= l.price * 0.005) {
                        match = slot;
                        break;
                    }
                }
            }
            if (match != null) {
                slots.remove(match);
                still.add(l);
            } else {
                double got = l.price * fee;
                this.earned += got;
                this.profit += got - l.cost;
                this.flips++;
                this.history().sold(serverKey(), l.item, l.count, got, l.cost);
                this.say(Lang.f("Sold %d %s for %s (%s profit)", l.count, l.item, FlipText.format(got), FlipText.format(got - l.cost)), false);
            }
        }
        this.listed = still;
        if (expired > 0) {
            this.say(Lang.f("%d of your auction listings expired: take them back in /ah, Your Items", expired), true);
        }
        this.afterAuction(player);
    }

    // ---- delivering (Fill orders) ----

    private void startDeliver(LocalPlayer player, AuctionFlipper.Held h) {
        if (++this.attempts > 3) {
            h.stuck = true;
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        this.delivering = h;
        this.item = h.item;
        if (MC.screen != null) {
            MC.screen.onClose();
        }
        this.command(player, "orders " + this.query(h.item));
        this.go(AuctionFlipper.Phase.DELIVER_ORDERS);
    }

    private void tickDeliverOrders(LocalPlayer player) {
        if (!this.ready(player, "/orders")) {
            return;
        }
        this.dump("deliver " + this.delivering.key, player);
        this.readOrders(player);
        AuctionFlipper.Held h = this.delivering;
        AuctionFlipper.Order o = this.orders.get(h.key);
        double pays = o == null ? 0.0 : o.unit * (1.0 - (Double)this.orderFee.get() / 100.0);
        if (o == null || !o.sure || pays < h.cost / h.count) {
            MC.screen.onClose();
            h.stuck = true;
            this.say(
                Lang.f("Holding %d %s: no order pays at least what they cost (%s each)", h.count, h.item, FlipText.format(h.cost / h.count)), true
            );
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        this.before = this.count(player, h.key);
        this.payEach = pays;
        this.click(player, o.slot);
        this.go(AuctionFlipper.Phase.DELIVER_MENU);
    }

    private void tickDeliverMenu(LocalPlayer player) {
        AuctionFlipper.Held h = this.delivering;
        if (this.count(player, h.key) < this.before && this.ticks > 4) {
            // the order took the items straight from the inventory
            this.extra = 1;
            this.go(AuctionFlipper.Phase.DELIVERED);
            return;
        }
        if (!this.ready(player, null)) {
            if (this.ticks > MENU_TIMEOUT) {
                this.say(Lang.t("The order did not open a delivery menu"), true);
                h.stuck = true;
                if (MC.screen instanceof AbstractContainerScreen) {
                    MC.screen.onClose();
                }
                this.go(AuctionFlipper.Phase.COOLDOWN);
            }
            return;
        }
        this.dump("delivery menu " + h.key, player);
        this.fill.clear();
        int left = h.count;
        for (Slot slot : player.containerMenu.slots) {
            if (slot.container == player.getInventory() && slot.getContainerSlot() < 36 && key(slot.getItem()).equals(h.key)) {
                int n = slot.getItem().getCount();
                if (n <= left) {
                    this.fill.add(slot.index);
                    left -= n;
                }
            }
        }
        this.go(AuctionFlipper.Phase.FILL);
    }

    private void tickFill(LocalPlayer player) {
        if (!this.menuOpen(player)) {
            this.extra = 1;
            this.go(AuctionFlipper.Phase.DELIVERED);
            return;
        }
        if (!this.fill.isEmpty()) {
            if (this.ticks >= 2) {
                MC.gameMode.handleInventoryMouseClick(player.containerMenu.containerId, this.fill.poll(), 0, ClickType.QUICK_MOVE, player);
                this.ticks = 0;
            }
            return;
        }
        if (this.ticks < this.delay()) {
            return;
        }
        int button = this.findButton(player, (String)this.confirmWord.get(), -1);
        if (button >= 0) {
            this.click(player, button);
        } else {
            MC.screen.onClose();
            this.remember(player);
        }
        this.extra = 0;
        this.go(AuctionFlipper.Phase.DELIVERED);
    }

    private void tickDelivered(LocalPlayer player) {
        if (this.extra < 1 && this.ready(player, null)) {
            // some servers ask once more after the delivery menu
            this.dump("after delivery", player);
            int button = this.findButton(player, (String)this.confirmWord.get(), -1);
            if (button >= 0) {
                this.click(player, button);
            } else {
                MC.screen.onClose();
                this.remember(player);
            }
            this.extra++;
            this.ticks = 0;
            return;
        }
        if (this.ticks < 40) {
            return;
        }
        if (MC.screen instanceof AbstractContainerScreen) {
            // closing hands back anything still in the menu: count after that has arrived
            MC.screen.onClose();
            this.remember(player);
            this.extra = 1;
            this.ticks = 20;
            return;
        }
        AuctionFlipper.Held h = this.delivering;
        int sold = Math.max(0, this.before - this.count(player, h.key));
        if (sold == 0) {
            this.say(Lang.f("The order took none of the %s", h.item), true);
            h.stuck = true;
            this.go(AuctionFlipper.Phase.COOLDOWN);
            return;
        }
        sold = Math.min(sold, h.count);
        double cost = h.cost / h.count * sold;
        double got = this.payEach * sold;
        h.count -= sold;
        h.cost -= cost;
        this.earned += got;
        this.profit += got - cost;
        this.flips++;
        this.history().sold(serverKey(), h.item, sold, got, cost);
        this.say(Lang.f("Delivered %d %s for %s (%s profit)", sold, h.item, FlipText.format(got), FlipText.format(got - cost)), false);
        if (h.count > 0) {
            this.startDeliver(player, h);
        } else {
            this.held.remove(h.key);
            this.go(AuctionFlipper.Phase.COOLDOWN);
        }
    }

    // ---- reading menus ----

    private void readOrders(LocalPlayer player) {
        this.orders.clear();
        String me = player.getName().getString();
        for (Slot slot : this.menuSlots(player)) {
            ItemStack stack = slot.getItem();
            String k = key(stack);
            if (!this.isItem(k)) {
                continue;
            }
            List<String> lines = lore(stack);
            if (FlipText.mentions(lines, me)) {
                continue;
            }
            double unit = FlipText.priceOn(lines, (String)this.orderWord.get());
            boolean sure = !Double.isNaN(unit);
            if (!sure) {
                unit = FlipText.firstMoney(lines);
            }
            if (Double.isNaN(unit) || unit <= 0.0) {
                continue;
            }
            long[] progress = FlipText.progress(lines);
            long remaining = progress == null ? -1L : progress[1] - progress[0];
            if (remaining == 0L) {
                continue;
            }
            AuctionFlipper.Order best = this.orders.get(k);
            if (best == null || unit > best.unit || unit == best.unit && sure && !best.sure) {
                this.orders.put(k, new AuctionFlipper.Order(slot.index, unit, remaining, sure));
            }
        }
    }

    /**
     * The listings of the item ({@code anyItem}: of every item) on the open auction page. Also notes whether the page is
     * sorted lowest price first.
     */
    private List<AuctionFlipper.Listing> readPage(LocalPlayer player, boolean anyItem) {
        List<AuctionFlipper.Listing> out = new ArrayList<>();
        String me = player.getName().getString();
        double last = 0.0;
        boolean ascending = true;
        // A 6-row auction menu keeps its buttons (filter, pages, your items, balance) on the bottom row: not listings
        int size = player.containerMenu.slots.size() - 36;
        int buttons = size >= 54 ? size - 9 : Integer.MAX_VALUE;
        for (Slot slot : this.menuSlots(player)) {
            if (slot.index >= buttons) {
                continue;
            }
            ItemStack stack = slot.getItem();
            List<String> lines = lore(stack);
            double price = this.listingPrice(lines);
            boolean sure = !Double.isNaN(price);
            if (!sure) {
                price = FlipText.firstMoney(lines);
            }
            if (Double.isNaN(price) || price <= 0.0) {
                continue;
            }
            if (price < last) {
                ascending = false;
            }
            last = price;
            this.pageTop = Math.max(this.pageTop, price);
            String k = key(stack);
            if (!anyItem && !this.isItem(k)) {
                continue;
            }
            int count = stack.getCount();
            boolean own = FlipText.mentions(lines, me) || this.claim(k, count, price);
            String sig = k + "#" + count + "#" + price + "#" + String.join("|", lines).hashCode();
            out.add(new AuctionFlipper.Listing(slot.index, k, count, price, sure, own, stack.getMaxStackSize(), sig));
        }
        this.sorted = ascending && (this.page == 1 || this.sorted);
        return out;
    }

    /** True (once per listing it made) if this is one of its own auction listings. */
    private boolean claim(String key, int count, double price) {
        Iterator<AuctionFlipper.Listed> it = this.unclaimed.iterator();
        while (it.hasNext()) {
            AuctionFlipper.Listed l = it.next();
            if (l.key.equals(key) && l.count == count && Math.abs(l.price - price) <= l.price * 0.005) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    /**
     * A listing's price when it is certain: on the Price word's line, or the only $ amount in the lore
     * (DonutSMP's auction lore is just "$ 11.8K"). NaN otherwise.
     */
    private double listingPrice(List<String> lines) {
        double price = FlipText.priceOn(lines, (String)this.priceWord.get());
        return Double.isNaN(price) && FlipText.moneyCount(lines) == 1 ? FlipText.firstMoney(lines) : price;
    }

    private static List<String> lore(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component line : lore.lines()) {
                lines.add(line.getString());
            }
        }
        return lines;
    }

    /** Item id plus whatever makes two stacks of it different goods (enchantments, potion, damage, contents). */
    public static String key(ItemStack stack) {
        StringBuilder b = new StringBuilder(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
        enchantments(b, stack.get(DataComponents.ENCHANTMENTS));
        enchantments(b, stack.get(DataComponents.STORED_ENCHANTMENTS));
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            potion.potion().flatMap(Holder::unwrapKey).ifPresent(k -> b.append("|potion=").append(k.identifier().getPath()));
        }
        if (stack.isDamaged()) {
            b.append("|damaged");
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (contents != null && contents.nonEmptyStream().findAny().isPresent() || bundle != null && !bundle.isEmpty()) {
            b.append("|full");
        }
        if (stack.is(Items.SPAWNER) || stack.is(Items.TRIAL_SPAWNER)) {
            b.append('|').append(FlipText.plain(stack.getHoverName().getString()).trim());
        }
        return b.toString();
    }

    private static void enchantments(StringBuilder b, ItemEnchantments enchantments) {
        if (enchantments == null || enchantments.isEmpty()) {
            return;
        }
        List<String> parts = new ArrayList<>();
        for (Object2IntMap.Entry<Holder<Enchantment>> e : enchantments.entrySet()) {
            parts.add(e.getKey().unwrapKey().map(k -> k.identifier().getPath()).orElse("?") + e.getIntValue());
        }
        Collections.sort(parts);
        b.append("|ench=").append(String.join(",", parts));
    }

    private boolean isItem(String key) {
        return key.equals(this.item) || key.startsWith(this.item + "|");
    }

    private AuctionFlipper.Held heldFor(String item) {
        for (AuctionFlipper.Held h : this.held.values()) {
            if (h.item.equals(item) && h.count > 0 && !h.stuck) {
                return h;
            }
        }
        return null;
    }

    private int count(LocalPlayer player, String key) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && key(stack).equals(key)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    // ---- menu plumbing ----

    private boolean menuOpen(LocalPlayer player) {
        return MC.screen instanceof AbstractContainerScreen<?> screen
            && screen.getMenu() != player.inventoryMenu
            && screen.getMenu().containerId == player.containerMenu.containerId;
    }

    private List<Slot> menuSlots(LocalPlayer player) {
        List<Slot> out = new ArrayList<>();
        if (this.menuOpen(player)) {
            for (Slot slot : player.containerMenu.slots) {
                if (slot.container != player.getInventory() && slot.hasItem()) {
                    out.add(slot);
                }
            }
        }
        return out;
    }

    private int signature(LocalPlayer player) {
        int h = player.containerMenu.containerId;
        for (Slot slot : this.menuSlots(player)) {
            ItemStack stack = slot.getItem();
            h = h * 31 + slot.index;
            h = h * 31 + stack.getCount();
            h = h * 31 + stack.getHoverName().getString().hashCode();
            h = h * 31 + lore(stack).hashCode();
        }
        return h;
    }

    /**
     * True once a different menu than before the last command or click is open (a new window, or the same window
     * with new contents) and its contents have stopped changing. A {@code what} is reported if nothing opens in time.
     */
    private boolean ready(LocalPlayer player, String what) {
        if (this.menuOpen(player) && !this.menuSlots(player).isEmpty()) {
            int sig = this.signature(player);
            boolean changed = player.containerMenu.containerId != this.lastMenu || sig != this.lastMenuSig;
            if (changed) {
                if (sig != this.seenSig) {
                    this.seenSig = sig;
                    this.stable = 0;
                } else if (++this.stable >= 3 && this.ticks >= this.delay()) {
                    return true;
                }
            }
        }
        if (what != null && this.ticks > MENU_TIMEOUT) {
            this.say(Lang.f("%s did not open a menu", what), false);
            if (MC.screen instanceof AbstractContainerScreen) {
                MC.screen.onClose();
            }
            this.go(AuctionFlipper.Phase.COOLDOWN);
        }
        return false;
    }

    private void remember(LocalPlayer player) {
        if (this.menuOpen(player)) {
            this.lastMenu = player.containerMenu.containerId;
            this.lastMenuSig = this.signature(player);
        } else {
            this.lastMenu = -1;
            this.lastMenuSig = 0;
        }
    }

    private void command(LocalPlayer player, String command) {
        this.remember(player);
        player.connection.sendCommand(command);
    }

    private void click(LocalPlayer player, int slot) {
        this.remember(player);
        MC.gameMode.handleInventoryMouseClick(player.containerMenu.containerId, slot, 0, ClickType.PICKUP, player);
    }

    private int findButton(LocalPlayer player, String word, int except) {
        String w = FlipText.plain(word).trim();
        if (w.isEmpty()) {
            return -1;
        }
        for (Slot slot : this.menuSlots(player)) {
            if (slot.index != except && FlipText.plain(slot.getItem().getHoverName().getString()).contains(w)) {
                return slot.index;
            }
        }
        for (Slot slot : this.menuSlots(player)) {
            if (slot.index != except && FlipText.mentions(lore(slot.getItem()), w)) {
                return slot.index;
            }
        }
        return -1;
    }

    // ---- settings and output ----

    private int delay() {
        return ((Double)this.actionDelay.get()).intValue();
    }

    private boolean usesOrders() {
        return this.mode.get() != AuctionFlipper.Mode.SNIPE;
    }

    private boolean usesSnipes() {
        return this.mode.get() != AuctionFlipper.Mode.ORDERS;
    }

    private double money(Setting.Text setting) {
        String text = ((String)setting.get()).trim();
        return FlipText.money(text.startsWith("$") ? text : "$" + text);
    }

    private List<String> itemList() {
        List<String> out = new ArrayList<>();
        for (String token : this.items.paths()) {
            String t = token.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!t.isEmpty()) {
                out.add(t);
            }
        }
        return out;
    }

    private String query(String item) {
        return item.replace('_', ' ');
    }

    private boolean serverAllowed() {
        if (!Safety.isOn()) {
            return true;
        }
        String filter = ((String)this.server.get()).trim().toLowerCase(Locale.ROOT);
        if (filter.isEmpty()) {
            return true;
        }
        ServerData data = MC.getCurrentServer();
        return data != null && data.ip.toLowerCase(Locale.ROOT).contains(filter);
    }

    private void reportDeals() {
        List<String> lines = new ArrayList<>();
        boolean worth = false;
        if (this.usesOrders() && !this.orders.isEmpty()) {
            List<AuctionFlipper.Deal> good = new ArrayList<>();
            double cheapest = Double.MAX_VALUE;
            AuctionFlipper.Order top = null;
            for (AuctionFlipper.Listing l : this.seen) {
                AuctionFlipper.Deal d = this.orderDeal(l);
                if (d == null) {
                    continue;
                }
                cheapest = Math.min(cheapest, l.price / l.count);
                AuctionFlipper.Order o = this.orders.get(l.key);
                if (top == null || o.unit > top.unit) {
                    top = o;
                }
                if (d.good) {
                    good.add(d);
                }
            }
            if (top == null) {
                lines.add(Lang.f("%s: no auction listings an order would take", this.item));
            } else {
                String head = Lang.f(
                    "%s: best order %s each (%s left), cheapest listing %s each",
                    this.item,
                    FlipText.format(top.unit),
                    top.remaining < 0 ? "?" : Long.toString(top.remaining),
                    FlipText.format(cheapest)
                );
                if (good.isEmpty()) {
                    lines.add(head + " · " + Lang.t("no deals"));
                } else {
                    worth = true;
                    good.sort((a, b) -> Double.compare(b.profit, a.profit));
                    lines.add(head);
                    for (int i = 0; i < Math.min(3, good.size()); i++) {
                        AuctionFlipper.Deal d = good.get(i);
                        String line = "  " + Lang.f("%d for %s → %s profit (%d%%)", d.listing.count, FlipText.format(d.listing.price), FlipText.format(d.profit), Math.round(d.margin));
                        lines.add(d.sure ? line : line + " " + Lang.t("(price word not found, would not buy)"));
                    }
                    if (good.size() > 3) {
                        lines.add("  " + Lang.f("and %d more", good.size() - 3));
                    }
                }
            }
        }
        if (this.usesSnipes()) {
            AuctionFlipper.Deal s = this.snipe(this.seen);
            if (s == null) {
                lines.add(Lang.f("%s: under 3 listings to compare, no snipe", this.item));
            } else {
                String line = Lang.f(
                    "%s snipe: %d for %s, next cheapest %s each, relist for %s → %s profit (%d%%)",
                    this.item,
                    s.listing.count,
                    FlipText.format(s.listing.price),
                    FlipText.format(s.nextUnit),
                    FlipText.format(s.sell),
                    FlipText.format(s.profit),
                    Math.round(s.margin)
                );
                if (s.good && this.sorted) {
                    worth = true;
                    lines.add(line);
                } else {
                    lines.add(line + " · " + Lang.t("no deals"));
                }
            }
            if (!this.sorted && !this.warnedSort) {
                this.warnedSort = true;
                this.say(Lang.t("The auction isn't sorted by Lowest Price, so sniping is paused: set the Filter in /ah to Lowest Price"), true);
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        String text = String.join("\n", lines);
        if (worth) {
            this.say(text, true);
        } else {
            this.quiet(text);
        }
    }

    private void printReport() {
        StringBuilder text = new StringBuilder(
            Lang.f("%d flips, %s earned, %s profit, %s spent since switched on", this.flips, FlipText.format(this.earned), FlipText.format(this.profit), FlipText.format(this.spent))
        );
        for (AuctionFlipper.Held h : this.held.values()) {
            if (h.count > 0) {
                text.append("\n  ").append(Lang.f("Holding %d %s, cost %s", h.count, h.item, FlipText.format(h.cost)));
            }
        }
        for (AuctionFlipper.Listed l : this.listed) {
            text.append("\n  ").append(Lang.f("On the auction: %d %s for %s (cost %s)", l.count, l.item, FlipText.format(l.price), FlipText.format(l.cost)));
        }
        this.say(text.toString(), true);
    }

    private Path dumpFile() {
        return Config.directory().resolve("flipper").resolve("menus.txt");
    }

    private void dump(String what, LocalPlayer player) {
        if (!(Boolean)this.saveMenus.get() || MC.screen == null) {
            return;
        }
        StringBuilder b = new StringBuilder();
        b.append("=== ").append(LocalTime.now().withNano(0)).append("  ").append(what).append("  \"").append(MC.screen.getTitle().getString()).append("\"\n");
        for (Slot slot : this.menuSlots(player)) {
            ItemStack stack = slot.getItem();
            b.append(slot.index).append("  ").append(stack.getCount()).append("x ").append(key(stack));
            b.append("  \"").append(stack.getHoverName().getString()).append("\"\n");
            ItemLore lore = stack.get(DataComponents.LORE);
            for (Component line : lore == null ? List.<Component>of() : lore.lines()) {
                b.append("      ").append(line.getString());
                if (isOption(line.getString())) {
                    // the Filter's options: the style shows which one is on
                    b.append("      {").append(styleOf(line)).append('}');
                }
                b.append('\n');
            }
        }
        this.write(b.toString());
    }

    /** Appends to menus.txt; past the size limit the file moves to menus-old.txt and a new one starts. */
    private void write(String text) {
        if (!(Boolean)this.saveMenus.get()) {
            return;
        }
        try {
            Path f = this.dumpFile();
            Files.createDirectories(f.getParent());
            if (Files.exists(f) && Files.size(f) > DUMP_LIMIT) {
                Files.move(f, f.resolveSibling("menus-old.txt"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(f, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    private void quiet(String text) {
        this.note(text);
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Auction Flipper", text, COLOR);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Auction Flipper] " + text), true);
        }
    }

    private void say(String text, boolean chat) {
        if (MC.player != null) {
            if (chat) {
                this.note(text);
                MC.player.displayClientMessage(Component.literal("[Auction Flipper] " + text), false);
            } else {
                this.quiet(text);
            }
        }
    }

    /** Keeps the last messages for the companion window. */
    private void note(String text) {
        this.events.addLast(new String[]{LocalTime.now().withNano(0).toString(), text});
        while (this.events.size() > 60) {
            this.events.removeFirst();
        }
    }

    /** What the companion window shows. */
    public JsonObject status() {
        JsonObject o = new JsonObject();
        o.addProperty("active", this.isActive());
        o.addProperty("mode", Lang.t(this.mode.get().toString()));
        o.addProperty("source", Lang.t(this.source.get().toString()));
        o.addProperty("phase", this.phase.name().toLowerCase(Locale.ROOT));
        o.addProperty("item", this.item);
        o.addProperty("spent", this.spent);
        o.addProperty("earned", this.earned);
        o.addProperty("profit", this.profit);
        o.addProperty("flips", this.flips);
        double cap = this.money(this.budget);
        if (!Double.isNaN(cap)) {
            o.addProperty("budget", cap);
        }
        o.addProperty("pricesKnown", this.prices.size());
        o.add("history", this.history().summary(serverKey(), 30));
        JsonArray holding = new JsonArray();
        for (AuctionFlipper.Held h : this.held.values()) {
            if (h.count > 0) {
                JsonObject j = new JsonObject();
                j.addProperty("item", h.item);
                j.addProperty("count", h.count);
                j.addProperty("cost", h.cost);
                j.addProperty("plan", h.relist ? "relist" : "order");
                j.addProperty("waiting", h.stuck);
                holding.add(j);
            }
        }
        o.add("holding", holding);
        JsonArray onSale = new JsonArray();
        for (AuctionFlipper.Listed l : this.listed) {
            JsonObject j = new JsonObject();
            j.addProperty("item", l.item);
            j.addProperty("count", l.count);
            j.addProperty("price", l.price);
            j.addProperty("cost", l.cost);
            onSale.add(j);
        }
        o.add("listed", onSale);
        JsonArray log = new JsonArray();
        for (String[] e : this.events) {
            JsonObject j = new JsonObject();
            j.addProperty("time", e[0]);
            j.addProperty("text", e[1]);
            log.add(j);
        }
        o.add("events", log);
        return o;
    }

    private record Order(int slot, double unit, long remaining, boolean sure) {
    }

    private record Listing(int slot, String key, int count, double price, boolean sure, boolean own, int maxStack, String sig) {
    }

    /**
     * A listing worth buying. A {@code snipe} is relisted for {@code sell} (priced against {@code nextUnit}); otherwise it is
     * delivered to an order paying {@code sell} per item.
     */
    private record Deal(AuctionFlipper.Listing listing, double profit, double margin, boolean good, boolean sure, double sell, double nextUnit, boolean snipe) {
    }

    /** One of its own auction listings. */
    private record Listed(String key, String item, int count, double price, double cost) {
    }

    /** A price per item it saw on the auction, and when. */
    private record Seen(double unit, long time, String sig) {
    }

    private static final class Held {
        final String key;
        final String item;
        int count;
        double cost;
        boolean stuck;
        boolean warned;
        boolean relist;
        double refUnit;

        Held(String key, String item) {
            this.key = key;
            this.item = item;
        }
    }

    private enum Phase {
        IDLE,
        ORDERS,
        OPEN_AUCTION,
        AUCTION,
        YOUR_ITEMS,
        CONFIRM,
        BOUGHT,
        DELIVER_ORDERS,
        DELIVER_MENU,
        FILL,
        DELIVERED,
        RELIST,
        SELL,
        LISTING,
        FEED,
        COOLDOWN;
    }

    public enum Source {
        RECENT("Recent listings"),
        ITEMS("Items to flip");

        private final String label;

        Source(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public enum Mode {
        SCAN("Scan only"),
        FLIP("Buy and sell"),
        ORDERS("Fill orders only"),
        SNIPE("Snipe and relist only");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}
