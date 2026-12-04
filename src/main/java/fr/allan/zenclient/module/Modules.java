package fr.allan.zenclient.module;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.modules.AimAssist;
import fr.allan.zenclient.module.modules.Ambience;
import fr.allan.zenclient.module.modules.AnchorAura;
import fr.allan.zenclient.module.modules.ArmorHud;
import fr.allan.zenclient.module.modules.AutoArmor;
import fr.allan.zenclient.module.modules.AutoEat;
import fr.allan.zenclient.module.modules.AutoMace;
import fr.allan.zenclient.module.modules.AuctionFlipper;
import fr.allan.zenclient.module.modules.AutoSell;
import fr.allan.zenclient.module.modules.Companion;
import fr.allan.zenclient.module.modules.AutoTool;
import fr.allan.zenclient.module.modules.AutoTotem;
import fr.allan.zenclient.module.modules.BaseFinder;
import fr.allan.zenclient.module.modules.BlockSearch;
import fr.allan.zenclient.module.modules.CaveFinder;
import fr.allan.zenclient.module.modules.ChestMemory;
import fr.allan.zenclient.module.modules.CombatHud;
import fr.allan.zenclient.module.modules.Compass;
import fr.allan.zenclient.module.modules.Cosmetics;
import fr.allan.zenclient.module.modules.Crosshair;
import fr.allan.zenclient.module.modules.CrystalAura;
import fr.allan.zenclient.module.modules.DiscordPresence;
import fr.allan.zenclient.module.modules.EntityEsp;
import fr.allan.zenclient.module.modules.EspLook;
import fr.allan.zenclient.module.modules.ExploredMap;
import fr.allan.zenclient.module.modules.FpsGraph;
import fr.allan.zenclient.module.modules.Fly;
import fr.allan.zenclient.module.modules.RaidCheck;
import fr.allan.zenclient.module.modules.Friends;
import fr.allan.zenclient.module.modules.SpawnerFinder;
import fr.allan.zenclient.module.modules.ShulkerEsp;
import fr.allan.zenclient.module.modules.ItemValueEsp;
import fr.allan.zenclient.module.modules.PriceTracker;
import fr.allan.zenclient.module.modules.SpawnerProfit;
import fr.allan.zenclient.module.modules.VillagerScanner;
import fr.allan.zenclient.module.modules.TradeChecker;
import fr.allan.zenclient.module.modules.BaseAlarm;
import fr.allan.zenclient.module.modules.AutoSort;
import fr.allan.zenclient.module.modules.Pet;
import fr.allan.zenclient.module.modules.ServerProfiles;
import fr.allan.zenclient.module.modules.ConfigSync;
import fr.allan.zenclient.module.modules.Minigames;
import fr.allan.zenclient.module.modules.SoundDetector;
import fr.allan.zenclient.module.modules.StructureDetector;
import fr.allan.zenclient.module.modules.Freecam;
import fr.allan.zenclient.module.modules.Ghost;
import fr.allan.zenclient.module.modules.Freelook;
import fr.allan.zenclient.module.modules.Fullbright;
import fr.allan.zenclient.module.modules.HealthBar;
import fr.allan.zenclient.module.modules.HoleEsp;
import fr.allan.zenclient.module.modules.InfoHud;
import fr.allan.zenclient.module.modules.Interface;
import fr.allan.zenclient.module.modules.InvSee;
import fr.allan.zenclient.module.modules.ItemEsp;
import fr.allan.zenclient.module.modules.ItemPhysics;
import fr.allan.zenclient.module.modules.Keystrokes;
import fr.allan.zenclient.module.modules.LagMeter;
import fr.allan.zenclient.module.modules.LeakFinder;
import fr.allan.zenclient.module.modules.LightOverlay;
import fr.allan.zenclient.module.modules.LogoutSpots;
import fr.allan.zenclient.module.modules.ModuleList;
import fr.allan.zenclient.module.modules.NewChunks;
import fr.allan.zenclient.module.modules.NoRender;
import fr.allan.zenclient.module.modules.Notifications;
import fr.allan.zenclient.module.modules.PearlTracker;
import fr.allan.zenclient.module.modules.PhotoMode;
import fr.allan.zenclient.module.modules.PlayerEsp;
import fr.allan.zenclient.module.modules.PlayerTracker;
import fr.allan.zenclient.module.modules.Practice;
import fr.allan.zenclient.module.modules.Radar;
import fr.allan.zenclient.module.modules.Replay;
import fr.allan.zenclient.module.modules.RevealProbe;
import fr.allan.zenclient.module.modules.SchematicBuilder;
import fr.allan.zenclient.module.modules.SeedDiff;
import fr.allan.zenclient.module.modules.SeedPredictor;
import fr.allan.zenclient.module.modules.SeedWorld;
import fr.allan.zenclient.module.modules.StashFinder;
import fr.allan.zenclient.module.modules.StorageEsp;
import fr.allan.zenclient.module.modules.SusChunks;
import fr.allan.zenclient.module.modules.Tracers;
import fr.allan.zenclient.module.modules.Trajectories;
import fr.allan.zenclient.module.modules.TriggerBot;
import fr.allan.zenclient.module.modules.TunnelEsp;
import fr.allan.zenclient.module.modules.ViewModel;
import fr.allan.zenclient.module.modules.Watermark;
import fr.allan.zenclient.module.modules.Waypoints;
import fr.allan.zenclient.module.modules.XRay;
import fr.allan.zenclient.module.modules.Zoom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Modules {
    public static final List<Module> ALL = new ArrayList<>();
    public static final List<EspModule> ESPS = new ArrayList<>();
    public static final List<WorldDrawable> DRAWABLES = new ArrayList<>();
    public static StorageEsp storageEsp;
    public static PlayerEsp playerEsp;
    public static BlockSearch blockSearch;
    public static EntityEsp entityEsp;
    public static ItemEsp itemEsp;
    public static Fullbright fullbright;
    public static Interface interfaceModule;
    public static LagMeter lagMeter;
    public static XRay xray;
    public static CaveFinder caveFinder;
    public static NewChunks newChunks;
    public static LogoutSpots logoutSpots;
    public static Radar radar;
    public static ChestMemory chestMemory;
    public static NoRender noRender;
    public static Freelook freelook;
    public static Zoom zoom;
    public static LightOverlay lightOverlay;
    public static ArmorHud armorHud;
    public static Keystrokes keystrokes;
    public static Compass compass;
    public static CombatHud combatHud;
    public static Crosshair crosshair;
    public static HealthBar healthBar;
    public static FpsGraph fpsGraph;
    public static Watermark watermark;
    public static EspLook espLook;
    public static Cosmetics cosmetics;
    public static Ambience ambience;
    public static ViewModel viewModel;
    public static ItemPhysics itemPhysics;
    public static PhotoMode photoMode;
    public static Replay replay;
    public static ExploredMap exploredMap;
    public static DiscordPresence discordPresence;
    public static PearlTracker pearlTracker;
    public static Tracers tracers;
    public static Freecam freecam;
    public static Fly fly;
    public static fr.allan.zenclient.module.modules.Koan koan;
    public static fr.allan.zenclient.module.modules.KitGiver kitGiver;
    public static fr.allan.zenclient.module.modules.HitCrystal hitCrystal;
    public static fr.allan.zenclient.module.modules.SprintReset sprintReset;
    public static fr.allan.zenclient.module.modules.CritJump critJump;
    public static fr.allan.zenclient.module.modules.BreachSwap breachSwap;
    public static fr.allan.zenclient.module.modules.PearlCatch pearlCatch;
    public static fr.allan.zenclient.module.modules.PearlCatch diagonalPearlCatch;
    public static fr.allan.zenclient.module.modules.STap sTap;
    public static fr.allan.zenclient.module.modules.DoublePop doublePop;
    public static fr.allan.zenclient.module.modules.SafeAnchor safeAnchor;
    public static fr.allan.zenclient.module.modules.InstantLunge instantLunge;
    public static fr.allan.zenclient.module.modules.InsaneCrystals insaneCrystals;
    public static fr.allan.zenclient.module.modules.AutoSprint autoSprint;
    public static fr.allan.zenclient.module.modules.Step step;
    public static fr.allan.zenclient.module.modules.SafeWalk safeWalk;
    public static fr.allan.zenclient.module.modules.ElytraBoost elytraBoost;
    public static SoundDetector soundDetector;
    public static StructureDetector structureDetector;
    public static RaidCheck raidCheck;
    public static Friends friends;
    public static SpawnerFinder spawnerFinder;
    public static ShulkerEsp shulkerEsp;
    public static ItemValueEsp itemValueEsp;
    public static PriceTracker priceTracker;
    public static SpawnerProfit spawnerProfit;
    public static VillagerScanner villagerScanner;
    public static TradeChecker tradeChecker;
    public static BaseAlarm baseAlarm;
    public static AutoSort autoSort;
    public static Pet pet;
    public static ServerProfiles serverProfiles;
    public static ConfigSync configSync;
    public static fr.allan.zenclient.module.modules.AhHelper ahHelper;
    public static fr.allan.zenclient.module.modules.Optimizer optimizer;
    public static fr.allan.zenclient.module.modules.Wallet wallet;
    public static fr.allan.zenclient.module.modules.ChatTools chatTools;
    public static fr.allan.zenclient.module.modules.AutoRespawn autoRespawn;
    public static fr.allan.zenclient.module.modules.FriendAlerts friendAlerts;
    public static fr.allan.zenclient.module.modules.HotbarPresets hotbarPresets;
    public static fr.allan.zenclient.module.modules.ElytraHud elytraHud;
    public static fr.allan.zenclient.module.modules.AfkWarning afkWarning;
    public static fr.allan.zenclient.module.modules.SelectionTool selectionTool;
    public static fr.allan.zenclient.module.modules.BuildStats buildStats;
    public static fr.allan.zenclient.module.modules.BuildGrid buildGrid;
    public static fr.allan.zenclient.module.modules.PvpStats pvpStats;
    public static fr.allan.zenclient.module.modules.DamageNumbers damageNumbers;
    public static fr.allan.zenclient.module.modules.CombatCooldowns combatCooldowns;
    public static fr.allan.zenclient.module.modules.LowHealth lowHealth;
    public static fr.allan.zenclient.module.modules.PotionTimers potionTimers;
    public static fr.allan.zenclient.module.modules.CpsCounter cpsCounter;
    public static fr.allan.zenclient.module.modules.InventoryPreview inventoryPreview;
    public static fr.allan.zenclient.module.modules.SessionHud sessionHud;
    public static fr.allan.zenclient.module.modules.ChunkBorders chunkBorders;
    public static fr.allan.zenclient.module.modules.Breadcrumbs breadcrumbs;
    public static fr.allan.zenclient.module.modules.PortalEsp portalEsp;
    public static fr.allan.zenclient.module.modules.PlayerInfoTags playerInfo;
    public static fr.allan.zenclient.module.modules.TimeChanger timeChanger;
    public static Minigames minigames;
    public static Waypoints waypoints;
    public static InfoHud infoHud;
    public static Notifications notifications;
    public static StashFinder stashFinder;
    public static Trajectories trajectories;
    public static ModuleList moduleList;
    public static Practice practice;
    public static SchematicBuilder schematicBuilder;
    public static AimAssist aimAssist;
    public static TriggerBot triggerBot;
    public static AnchorAura anchorAura;
    public static AutoSell autoSell;
    public static AuctionFlipper auctionFlipper;
    public static Companion companion;
    public static AutoTotem autoTotem;
    public static AutoArmor autoArmor;
    public static AutoEat autoEat;
    public static AutoTool autoTool;
    public static InvSee invSee;
    public static PlayerTracker playerTracker;
    public static BaseFinder baseFinder;
    public static SusChunks susChunks;
    public static CrystalAura crystalAura;
    public static AutoMace autoMace;
    public static HoleEsp holeEsp;
    public static TunnelEsp tunnelEsp;
    public static LeakFinder leakFinder;
    public static fr.allan.zenclient.module.modules.ActivityFinder activityFinder;
    public static fr.allan.zenclient.module.modules.NameProtect nameProtect;
    public static fr.allan.zenclient.module.modules.TotemHit totemHit;
    public static fr.allan.zenclient.module.modules.StunWeb stunWeb;
    public static fr.allan.zenclient.module.modules.JumpCircles jumpCircles;
    public static fr.allan.zenclient.module.modules.TargetGlow targetGlow;
    public static fr.allan.zenclient.module.modules.SwordBlock swordBlock;
    public static fr.allan.zenclient.module.modules.TargetHud targetHud;
    public static fr.allan.zenclient.module.modules.ItemCounter itemCounter;
    public static fr.allan.zenclient.module.modules.OldChunks oldChunks;
    public static fr.allan.zenclient.module.modules.MapWallFinder mapWallFinder;
    public static fr.allan.zenclient.module.modules.TrailFinder trailFinder;
    public static fr.allan.zenclient.module.modules.PortalMath portalMath;
    public static fr.allan.zenclient.module.modules.DangerHud dangerHud;
    public static fr.allan.zenclient.module.modules.CombatTag combatTag;
    public static fr.allan.zenclient.module.modules.KillEffects killEffects;
    public static fr.allan.zenclient.module.modules.ChestSteal chestSteal;
    public static fr.allan.zenclient.module.modules.MendingReminder mendingReminder;
    public static RevealProbe revealProbe;
    public static fr.allan.zenclient.module.modules.ChunkCache chunkCache;
    public static fr.allan.zenclient.module.modules.RevealPing revealPing;
    public static fr.allan.zenclient.module.modules.StasisChamber stasisChamber;
    public static fr.allan.zenclient.module.modules.BedrockBreaker bedrockBreaker;
    public static fr.allan.zenclient.module.modules.Dupe dupe;
    public static SeedWorld seedWorld;
    public static SeedDiff seedDiff;
    public static SeedPredictor seedPredictor;
    public static Ghost ghost;

    private Modules() {
    }

    public static void init() {
        ghost = register(new Ghost());
        storageEsp = register(new StorageEsp());
        playerEsp = register(new PlayerEsp());
        blockSearch = register(new BlockSearch());
        ESPS.add(storageEsp);
        ESPS.add(playerEsp);
        stashFinder = register(new StashFinder());
        waypoints = register(new Waypoints());
        ESPS.add(waypoints);
        DRAWABLES.add(waypoints);
        ESPS.add(blockSearch);
        ESPS.add(stashFinder);
        entityEsp = register(new EntityEsp());
        itemEsp = register(new ItemEsp());
        ESPS.add(entityEsp);
        ESPS.add(itemEsp);
        fullbright = register(new Fullbright());
        xray = register(new XRay());
        caveFinder = register(new CaveFinder());
        newChunks = register(new NewChunks());
        DRAWABLES.add(newChunks);
        logoutSpots = register(new LogoutSpots());
        ESPS.add(logoutSpots);
        playerTracker = register(new PlayerTracker());
        ESPS.add(playerTracker);
        baseFinder = register(new BaseFinder());
        ESPS.add(baseFinder);
        susChunks = register(new SusChunks());
        ESPS.add(susChunks);
        leakFinder = register(new LeakFinder());
        activityFinder = register(new fr.allan.zenclient.module.modules.ActivityFinder());
        ESPS.add(activityFinder);
        ESPS.add(leakFinder);
        soundDetector = register(new SoundDetector());
        ESPS.add(soundDetector);
        structureDetector = register(new StructureDetector());
        ESPS.add(structureDetector);
        raidCheck = register(new RaidCheck());
        friends = register(new Friends());
        friends.setActive(true);
        spawnerFinder = register(new SpawnerFinder());
        ESPS.add(spawnerFinder);
        shulkerEsp = register(new ShulkerEsp());
        ESPS.add(shulkerEsp);
        itemValueEsp = register(new ItemValueEsp());
        ESPS.add(itemValueEsp);
        priceTracker = register(new PriceTracker());
        priceTracker.setActive(true);
        spawnerProfit = register(new SpawnerProfit());
        villagerScanner = register(new VillagerScanner());
        tradeChecker = register(new TradeChecker());
        tradeChecker.setActive(true);
        baseAlarm = register(new BaseAlarm());
        autoSort = register(new AutoSort());
        pet = register(new Pet());
        serverProfiles = register(new ServerProfiles());
        serverProfiles.setActive(true);
        configSync = register(new ConfigSync());
        ahHelper = register(new fr.allan.zenclient.module.modules.AhHelper());
        optimizer = register(new fr.allan.zenclient.module.modules.Optimizer());
        ahHelper.setActive(true);
        wallet = register(new fr.allan.zenclient.module.modules.Wallet());
        chatTools = register(new fr.allan.zenclient.module.modules.ChatTools());
        autoRespawn = register(new fr.allan.zenclient.module.modules.AutoRespawn());
        friendAlerts = register(new fr.allan.zenclient.module.modules.FriendAlerts());
        hotbarPresets = register(new fr.allan.zenclient.module.modules.HotbarPresets());
        elytraHud = register(new fr.allan.zenclient.module.modules.ElytraHud());
        afkWarning = register(new fr.allan.zenclient.module.modules.AfkWarning());
        friendAlerts.setActive(true);
        selectionTool = register(new fr.allan.zenclient.module.modules.SelectionTool());
        DRAWABLES.add(selectionTool);
        buildStats = register(new fr.allan.zenclient.module.modules.BuildStats());
        buildGrid = register(new fr.allan.zenclient.module.modules.BuildGrid());
        DRAWABLES.add(buildGrid);
        pvpStats = register(new fr.allan.zenclient.module.modules.PvpStats());
        damageNumbers = register(new fr.allan.zenclient.module.modules.DamageNumbers());
        combatCooldowns = register(new fr.allan.zenclient.module.modules.CombatCooldowns());
        lowHealth = register(new fr.allan.zenclient.module.modules.LowHealth());
        potionTimers = register(new fr.allan.zenclient.module.modules.PotionTimers());
        cpsCounter = register(new fr.allan.zenclient.module.modules.CpsCounter());
        inventoryPreview = register(new fr.allan.zenclient.module.modules.InventoryPreview());
        sessionHud = register(new fr.allan.zenclient.module.modules.SessionHud());
        chunkBorders = register(new fr.allan.zenclient.module.modules.ChunkBorders());
        DRAWABLES.add(chunkBorders);
        breadcrumbs = register(new fr.allan.zenclient.module.modules.Breadcrumbs());
        DRAWABLES.add(breadcrumbs);
        portalEsp = register(new fr.allan.zenclient.module.modules.PortalEsp());
        ESPS.add(portalEsp);
        playerInfo = register(new fr.allan.zenclient.module.modules.PlayerInfoTags());
        timeChanger = register(new fr.allan.zenclient.module.modules.TimeChanger());
        minigames = register(new Minigames());
        minigames.setActive(true);
        revealProbe = register(new RevealProbe());
        ESPS.add(revealProbe);
        seedWorld = register(new SeedWorld());
        ESPS.add(seedWorld);
        seedDiff = register(new SeedDiff());
        ESPS.add(seedDiff);
        seedPredictor = register(new SeedPredictor());
        ESPS.add(seedPredictor);
        chestMemory = register(new ChestMemory());
        ESPS.add(chestMemory);
        pearlTracker = register(new PearlTracker());
        ESPS.add(pearlTracker);
        DRAWABLES.add(pearlTracker);
        lightOverlay = register(new LightOverlay());
        noRender = register(new NoRender());
        holeEsp = register(new HoleEsp());
        tunnelEsp = register(new TunnelEsp());
        ESPS.add(holeEsp);
        ESPS.add(tunnelEsp);
        tracers = register(new Tracers(storageEsp, playerEsp, blockSearch, stashFinder, waypoints, entityEsp, itemEsp, logoutSpots, chestMemory));
        notifications = register(new Notifications(storageEsp, playerEsp, blockSearch, stashFinder));
        infoHud = register(new InfoHud());
        radar = register(new Radar());
        armorHud = register(new ArmorHud());
        lagMeter = register(new LagMeter());
        keystrokes = register(new Keystrokes());
        compass = register(new Compass());
        combatHud = register(new CombatHud());
        crosshair = register(new Crosshair());
        healthBar = register(new HealthBar());
        fpsGraph = register(new FpsGraph());
        watermark = register(new Watermark());
        espLook = register(new EspLook());
        cosmetics = register(new Cosmetics());
        ambience = register(new Ambience());
        viewModel = register(new ViewModel());
        itemPhysics = register(new ItemPhysics());
        photoMode = register(new PhotoMode());
        replay = register(new Replay());
        DRAWABLES.add(replay);
        exploredMap = register(new ExploredMap());
        discordPresence = register(new DiscordPresence());
        interfaceModule = register(new Interface());
        infoHud.setActive(true);
        freecam = register(new Freecam());
        fly = register(new Fly());
        autoSprint = register(new fr.allan.zenclient.module.modules.AutoSprint());
        step = register(new fr.allan.zenclient.module.modules.Step());
        safeWalk = register(new fr.allan.zenclient.module.modules.SafeWalk());
        elytraBoost = register(new fr.allan.zenclient.module.modules.ElytraBoost());
        freelook = register(new Freelook());
        zoom = register(new Zoom());
        trajectories = register(new Trajectories());
        DRAWABLES.add(trajectories);
        moduleList = register(new ModuleList());
        moduleList.setActive(true);
        practice = register(new Practice());
        schematicBuilder = register(new SchematicBuilder());
        ESPS.add(schematicBuilder);
        DRAWABLES.add(schematicBuilder);
        aimAssist = register(new AimAssist());
        triggerBot = register(new TriggerBot());
        anchorAura = register(new AnchorAura());
        crystalAura = register(new CrystalAura());
        autoMace = register(new AutoMace());
        autoSell = register(new AutoSell());
        auctionFlipper = register(new AuctionFlipper());
        companion = register(new Companion());
        autoTotem = register(new AutoTotem());
        autoArmor = register(new AutoArmor());
        autoEat = register(new AutoEat());
        autoTool = register(new AutoTool());
        invSee = register(new InvSee());
        koan = register(new fr.allan.zenclient.module.modules.Koan());
        // kit modules (SMP / UHC)
        register(new fr.allan.zenclient.module.modules.AutoPot());
        register(new fr.allan.zenclient.module.modules.ShieldBreaker());
        register(new fr.allan.zenclient.module.modules.AutoXp());
        register(new fr.allan.zenclient.module.modules.MlgWater());
        register(new fr.allan.zenclient.module.modules.AutoWeb());
        register(new fr.allan.zenclient.module.modules.AutoKit());
        kitGiver = register(new fr.allan.zenclient.module.modules.KitGiver());
        // PvP techniques
        hitCrystal = register(new fr.allan.zenclient.module.modules.HitCrystal());
        register(new fr.allan.zenclient.module.modules.Surround());
        sprintReset = register(new fr.allan.zenclient.module.modules.SprintReset());
        critJump = register(new fr.allan.zenclient.module.modules.CritJump());
        register(new fr.allan.zenclient.module.modules.AutoRod());
        // mace / spear / crystal techniques
        breachSwap = register(new fr.allan.zenclient.module.modules.BreachSwap());
        register(new fr.allan.zenclient.module.modules.WindLanding());
        register(new fr.allan.zenclient.module.modules.WindEscape());
        register(new fr.allan.zenclient.module.modules.SpearPoke());
        register(new fr.allan.zenclient.module.modules.HoleFiller());
        register(new fr.allan.zenclient.module.modules.AutoCity());
        pearlCatch = register(new fr.allan.zenclient.module.modules.PearlCatch());
        diagonalPearlCatch = register(new fr.allan.zenclient.module.modules.DiagonalPearlCatch());
        // sword / SMP techniques
        register(new fr.allan.zenclient.module.modules.JumpReset());
        sTap = register(new fr.allan.zenclient.module.modules.STap());
        register(new fr.allan.zenclient.module.modules.AutoStrafe());
        register(new fr.allan.zenclient.module.modules.PearlEscape());
        // UHC techniques
        register(new fr.allan.zenclient.module.modules.BowAim());
        register(new fr.allan.zenclient.module.modules.AutoCrossbow());
        register(new fr.allan.zenclient.module.modules.AutoShield());
        register(new fr.allan.zenclient.module.modules.AutoLava());
        register(new fr.allan.zenclient.module.modules.WebBreaker());
        // named techs (V148)
        doublePop = register(new fr.allan.zenclient.module.modules.DoublePop());
        safeAnchor = register(new fr.allan.zenclient.module.modules.SafeAnchor());
        register(new fr.allan.zenclient.module.modules.DoubleHand());
        instantLunge = register(new fr.allan.zenclient.module.modules.InstantLunge());
        register(new fr.allan.zenclient.module.modules.LavaDrain());
        register(new fr.allan.zenclient.module.modules.WebClutch());
        insaneCrystals = register(new fr.allan.zenclient.module.modules.InsaneCrystals());
        // V151: techs, inventory helpers and looks
        register(new fr.allan.zenclient.module.modules.AutoCart());
        totemHit = register(new fr.allan.zenclient.module.modules.TotemHit());
        stunWeb = register(new fr.allan.zenclient.module.modules.StunWeb());
        register(new fr.allan.zenclient.module.modules.PotRefill());
        register(new fr.allan.zenclient.module.modules.HoverTotem());
        nameProtect = register(new fr.allan.zenclient.module.modules.NameProtect());
        jumpCircles = register(new fr.allan.zenclient.module.modules.JumpCircles());
        targetGlow = register(new fr.allan.zenclient.module.modules.TargetGlow());
        swordBlock = register(new fr.allan.zenclient.module.modules.SwordBlock());
        // V152: KuroPlus ideas, round two (built by the RuFlo builder team)
        register(new fr.allan.zenclient.module.modules.AntiBot());
        register(new fr.allan.zenclient.module.modules.AnchorMacro());
        register(new fr.allan.zenclient.module.modules.PearlKey());
        register(new fr.allan.zenclient.module.modules.PearlAim());
        register(new fr.allan.zenclient.module.modules.DiveBomb());
        register(new fr.allan.zenclient.module.modules.AutoClicker());
        targetHud = register(new fr.allan.zenclient.module.modules.TargetHud());
        itemCounter = register(new fr.allan.zenclient.module.modules.ItemCounter());
        register(new fr.allan.zenclient.module.modules.FastPlace());
        register(new fr.allan.zenclient.module.modules.Eagle());
        register(new fr.allan.zenclient.module.modules.AutoGgAnywhere());
        // V153: base hunting, PvP and quality-of-life ideas (RuFlo builder team)
        oldChunks = register(new fr.allan.zenclient.module.modules.OldChunks());
        ESPS.add(oldChunks);
        mapWallFinder = register(new fr.allan.zenclient.module.modules.MapWallFinder());
        ESPS.add(mapWallFinder);
        trailFinder = register(new fr.allan.zenclient.module.modules.TrailFinder());
        ESPS.add(trailFinder);
        DRAWABLES.add(trailFinder);
        portalMath = register(new fr.allan.zenclient.module.modules.PortalMath());
        dangerHud = register(new fr.allan.zenclient.module.modules.DangerHud());
        combatTag = register(new fr.allan.zenclient.module.modules.CombatTag());
        killEffects = register(new fr.allan.zenclient.module.modules.KillEffects());
        chestSteal = register(new fr.allan.zenclient.module.modules.ChestSteal());
        register(new fr.allan.zenclient.module.modules.ChatWaypoints());
        mendingReminder = register(new fr.allan.zenclient.module.modules.MendingReminder());
        // V154: keep every notable block the server streams, and actively prod anti-xray reveals (2b2t / 6b6t)
        chunkCache = register(new fr.allan.zenclient.module.modules.ChunkCache());
        ESPS.add(chunkCache);
        revealPing = register(new fr.allan.zenclient.module.modules.RevealPing());
        // V156: anarchy raiding kit
        stasisChamber = register(new fr.allan.zenclient.module.modules.StasisChamber());
        ESPS.add(stasisChamber);
        bedrockBreaker = register(new fr.allan.zenclient.module.modules.BedrockBreaker());
        dupe = register(new fr.allan.zenclient.module.modules.Dupe());
        registerBedwars();

        for (Module m : List.of(stashFinder, notifications, infoHud, waypoints, freelook, zoom, interfaceModule, espLook, ambience, exploredMap)) {
            m.startsEnabled = true;
            m.setActive(true);
        }
    }

    /** The Bed Wars tab (module/bedwars): ESPs go into ESPS, every module into Bedwars.MODULES (chat, HUD, game hooks). */
    private static void registerBedwars() {
        for (Module m : List.<Module>of(
            new fr.allan.zenclient.module.bedwars.BedEsp(), new fr.allan.zenclient.module.bedwars.TeamEsp(),
            new fr.allan.zenclient.module.bedwars.GeneratorEsp(), new fr.allan.zenclient.module.bedwars.ResourceEsp(),
            new fr.allan.zenclient.module.bedwars.FireballWarning(), new fr.allan.zenclient.module.bedwars.TntWarning(),
            new fr.allan.zenclient.module.bedwars.InvisDetector(), new fr.allan.zenclient.module.bedwars.BedDefense(),
            new fr.allan.zenclient.module.bedwars.BedAlarm(), new fr.allan.zenclient.module.bedwars.EnemyGear(),
            new fr.allan.zenclient.module.bedwars.ResourceCounter(), new fr.allan.zenclient.module.bedwars.GeneratorTimers(),
            new fr.allan.zenclient.module.bedwars.TeamStatus(), new fr.allan.zenclient.module.bedwars.KillTracker(),
            new fr.allan.zenclient.module.bedwars.ShopCalculator(), new fr.allan.zenclient.module.bedwars.UpgradeTracker(),
            new fr.allan.zenclient.module.bedwars.GameTimer(), new fr.allan.zenclient.module.bedwars.AutoGg(),
            new fr.allan.zenclient.module.bedwars.HotbarRefill(), new fr.allan.zenclient.module.bedwars.LowBlocks(),
            new fr.allan.zenclient.module.bedwars.BridgeAssist(), new fr.allan.zenclient.module.bedwars.AutoBridge(),new fr.allan.zenclient.module.bedwars.VoidWarning(),
            new fr.allan.zenclient.module.bedwars.RespawnTimer()
        )) {
            register(m);
            fr.allan.zenclient.module.bedwars.Bedwars.add(m);
            if (m instanceof EspModule esp) {
                ESPS.add(esp);
            }
        }
    }

    private static <M extends Module> M register(M module) {
        ALL.add(module);
        return module;
    }

    public static List<Module> in(Category category) {
        List<String> order = Config.moduleOrder.getOrDefault(category.name(), List.of());
        return ALL.stream()
            .filter(m -> m.category == category)
            .sorted(Comparator.comparingInt(m -> order.contains(m.name) ? order.indexOf(m.name) : Integer.MAX_VALUE))
            .toList();
    }

    public static void reload() {
        for (Module m : ALL) {
            fr.allan.zenclient.util.Safe.run(m, "reload", m::onReload);
        }
    }

    public static void tick() {
        CombatUtil.tick();
        fr.allan.zenclient.module.modules.PearlCatch.tickInactive();
        for (Module m : ALL) {
            if (m.isActive()) {
                long zcPerf = fr.allan.zenclient.util.Perf.start();
                fr.allan.zenclient.util.Safe.run(m, "tick", m::onTick);
                fr.allan.zenclient.util.Perf.stop(m.name, zcPerf);
            }
        }
    }

    /** Modules switched most recently first (the menu's Recent chip), this session. */
    public static final java.util.ArrayDeque<Module> RECENT = new java.util.ArrayDeque<>();

    static void noteSwitched(Module m) {
        RECENT.remove(m);
        RECENT.addFirst(m);
        while (RECENT.size() > 16) {
            RECENT.removeLast();
        }
    }
}
