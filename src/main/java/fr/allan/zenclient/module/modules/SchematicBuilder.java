package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.build.AreaSaver;
import fr.allan.zenclient.build.EasyPlace;
import fr.allan.zenclient.build.LitematicLoader;
import fr.allan.zenclient.build.Schematic;
import fr.allan.zenclient.build.WalkBuilder;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.MaterialsScreen;
import fr.allan.zenclient.gui.SchematicPickerScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.render.GhostBlocks;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class SchematicBuilder extends EspModule implements WorldDrawable {
    private static final long SCAN_BUDGET_NANOS = 1500000L;
    private static final long WALK_BYTES_PER_BLOCK = 100L;
    private static final long SAVE_BUDGET_NANOS = 4000000L;
    private static final int SELECTION_COLOR = -6564;
    private static final double GHOST_RANGE = 96.0;
    private static final int MAX_GHOST_MODELS = 20000;
    private static final int CORNER_1_COLOR = -41892;
    private static final int CORNER_2_COLOR = -10711809;
    private final Setting.Text file = this.add(
        new Setting.Text("Schematic file", "Name of a .litematic file in the schematics folder, or a full path", "my_build.litematic")
    );
    private final Setting.Text folderOverride = this.add(
        new Setting.Text("Schematics folder", "Folder to read schematics from. Leave empty to use the game's schematics folder (the one Litematica uses)", "")
    );
    private final Setting.Action browse = this.add(
        new Setting.Action("Browse files", "Pick a .litematic file from your schematics folders", () -> MC.setScreen(new SchematicPickerScreen(MC.screen)))
    );
    private final Setting.Action load = this.add(new Setting.Action("Load file", "Read the file named above", this::loadFile));
    private final Setting.Action placeHere = this.add(
        new Setting.Action("Place at my position", "Put the schematic's corner where you stand", this::placeAtPlayer)
    );
    private final Setting.Number offsetX = this.add(new Setting.Number("Offset X", "Move the schematic along X (blocks)", 0.0, -100000.0, 100000.0).curved(4.0));
    private final Setting.Number offsetY = this.add(new Setting.Number("Offset Y", "Move the schematic up or down (blocks)", 0.0, -4064.0, 4064.0).curved(3.0));
    private final Setting.Number offsetZ = this.add(new Setting.Number("Offset Z", "Move the schematic along Z (blocks)", 0.0, -100000.0, 100000.0).curved(4.0));
    private final Setting.Number layer = this.add(
        new Setting.Number("Only layer", "Show only this height layer (0 = every layer)", 0.0, 0.0, 4064.0).curved(3.0)
    );
    private final Setting.Number range = this.add(
        new Setting.Number("Projection range", "Distance in blocks where the projection is drawn", 32.0, 8.0, 1024.0).curved(3.0)
    );
    private final Setting.Number maxGhosts = this.add(
        new Setting.Number("Max projected blocks", "Most blocks the projection draws at once, nearest first. High values cost FPS", 3000.0, 100.0, 200000.0)
            .curved(3.0)
    );
    private final Setting.Bool ghostBlocks = this.add(
        new Setting.Bool("Ghost blocks", "Show the blocks to place as see-through copies of the real blocks", true)
    );
    private final Setting.Number ghostOpacity = this.add(new Setting.Number("Ghost opacity", "How solid the ghost blocks look", 0.6, 0.1, 1.0));
    private final Setting.Bool showWrong = this.add(new Setting.Bool("Show wrong blocks", "Also mark blocks that differ from the schematic", true));
    private final Setting.Color missingColor = this.add(new Setting.Color("Missing colour", "Colour of blocks still to place", -10696449));
    private final Setting.Color wrongColor = this.add(new Setting.Color("Wrong colour", "Colour of wrong blocks", -41892));
    private final Setting.Action materialsAction = this.add(
        new Setting.Action("Materials", "List the blocks you still need", () -> MC.setScreen(new MaterialsScreen(MC.screen)))
    );
    private final Setting.Number blocksPerTick = this.add(
        new Setting.Number("Blocks per tick", "Auto-build speed in your solo world", 200.0, 1.0, 1000000.0).curved(4.0)
    );
    private final Setting.Bool useCommands = this.add(
        new Setting.Bool("Build with server commands", "Use the server's own /fill commands (needs operator). Always used on a remote server", false)
    );
    private final Setting.Number commandsPerTick = this.add(
        new Setting.Number(
                "Commands per tick",
                "How many /fill commands to send per tick when building with commands. A server may kick you for sending too many",
                6.0,
                1.0,
                200.0
            )
            .curved(2.0)
    );
    private final Setting.Bool walkMode = this.add(
        new Setting.Bool("Walk and place yourself", "Your character walks and places every block itself, like a player. Solo or LAN world only", false)
    );
    private final Setting.Text allowedServers = this.add(
        new Setting.Text(
            "Allowed servers",
            "Servers whose rules or owner allow automatic building, separated by commas. Walking builds and easy place only run on these",
            ""
        )
    );
    private final Setting.Number placeDelay = this.add(
        new Setting.Number("Place delay", "Ticks the character waits after each block when walking", 4.0, 0.0, 200.0).curved(2.0)
    );
    private final Setting.Bool easyPlace = this.add(
        new Setting.Bool(
            "Easy place",
            "Point at a projected block and press use: the right block goes there, turned the right way, whatever you hold. Solo, LAN or allowed servers",
            false
        )
    );
    private final Setting.Action buildNow = this.add(
        new Setting.Action(
            "Build now", "Place every block for you: directly in your solo world, or with the server's commands if you are operator", this::startBuild
        )
    );
    private final Setting.Action stopBuild = this.add(new Setting.Action("Stop building", "Stop the auto-build", this::stopBuilding));
    private final Setting.Action openFolder = this.add(new Setting.Action("Open folder", "Open the schematics folder", this::openFolderAction));
    private final Setting.Bool stickSelect = this.add(
        new Setting.Bool("Select with a stick", "Holding a stick: left click sets corner 1 of the area to save, right click sets corner 2", true)
    );
    private final Setting.Action corner1 = this.add(
        new Setting.Action("Corner 1 here", "First corner of the area to save: the block you look at, or where you stand", () -> this.setCorner(true))
    );
    private final Setting.Action corner2 = this.add(
        new Setting.Action("Corner 2 here", "Second corner of the area to save: the block you look at, or where you stand", () -> this.setCorner(false))
    );
    private final Setting.Text saveName = this.add(new Setting.Text("Save name", "Name of the file the area is saved to", "my_area"));
    private final Setting.Action saveArea = this.add(
        new Setting.Action("Save area", "Write the selected area to a .litematic file in the schematics folder", this::startSaving)
    );
    private final Setting.Action clearArea = this.add(new Setting.Action("Clear selection", "Forget the two corners", this::clearSelection));
    private Schematic schematic;
    private BlockPos origin;
    private List<EspModule.Target> ghost = List.of();
    private List<GhostBlocks.Entry> models = List.of();
    private boolean scanning;
    private int scanRegion;
    private int scanLayer;
    private int scanRow;
    private int scanDelay;
    private long scanSignature;
    private Vec3 scanCenter = Vec3.ZERO;
    private final PriorityQueue<SchematicBuilder.Ghost> nearest = new PriorityQueue<>(Comparator.comparingDouble(SchematicBuilder.Ghost::distSq).reversed());
    private final AtomicBoolean batchRunning = new AtomicBoolean();
    private boolean building;
    private int buildRegion;
    private int buildLy;
    private int buildLz;
    private int buildLx;
    private long placedCount;
    private boolean commandMode;
    private WalkBuilder walker;
    private boolean walking;
    private Input botInput;
    private String lastMissing = "";
    private String lastEasyMessage = "";
    private long lastEasyMessageAt;
    private BlockPos cornerA;
    private BlockPos cornerB;
    private AreaSaver saver;
    private CompletableFuture<Path> writing;

    public SchematicBuilder() {
        super("Schematic Builder", "Loads a .litematic file, projects it, lists materials and builds it in solo or as operator.", Category.BUILD);
    }

    public static Path folder() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("schematics");

        try {
            Files.createDirectories(dir);
        } catch (IOException var2) {
        }

        return dir;
    }

    public List<Path> roots() {
        List<Path> roots = new ArrayList<>();
        String custom = ((String)this.folderOverride.get()).trim();
        if (!custom.isEmpty()) {
            roots.add(Path.of(custom));
        }

        roots.add(folder());
        Path own = Config.directory().resolve("schematics");
        if (Files.isDirectory(own)) {
            roots.add(own);
        }

        return roots;
    }

    public List<Path> listFiles() {
        List<Path> files = new ArrayList<>();

        for (Path root : this.roots()) {
            if (Files.isDirectory(root)) {
                try (Stream<Path> walk = Files.walk(root, 16)) {
                    walk.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().toLowerCase().endsWith(".litematic")).forEach(f -> {
                        if (!files.contains(f)) {
                            files.add(f);
                        }
                    });
                } catch (IOException var9) {
                }
            }
        }

        files.sort(Comparator.comparing(f -> f.toString().toLowerCase()));
        return files;
    }

    public String displayName(Path file) {
        for (Path root : this.roots()) {
            if (file.startsWith(root)) {
                return root.relativize(file).toString().replace(File.separatorChar, '/');
            }
        }

        return file.toString();
    }

    private void say(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push(this.name, text, (Integer)this.missingColor.get());
        } else if (MC.player != null) {
            LocalPlayer var10000 = MC.player;
            String var10001 = Lang.t(this.name);
            var10000.displayClientMessage(Component.literal("[" + var10001 + "] " + text), true);
        }
    }

    private void openFolderAction() {
        Util.getPlatform().openPath(this.roots().getFirst());
    }

    private Path resolveFile() {
        String text = ((String)this.file.get()).trim();
        Path direct = Path.of(text);
        if (direct.isAbsolute() && Files.exists(direct)) {
            return direct;
        }

        List<String> names = new ArrayList<>(List.of(text));
        if (!text.toLowerCase().endsWith(".litematic")) {
            names.add(text + ".litematic");
        }

        for (Path root : this.roots()) {
            for (String n : names) {
                Path candidate = root.resolve(n);
                if (Files.isRegularFile(candidate)) {
                    return candidate;
                }
            }
        }

        for (Path f : this.listFiles()) {
            String fileName = f.getFileName().toString();
            if (names.stream().anyMatch(nx -> fileName.equalsIgnoreCase(nx))) {
                return f;
            }
        }

        return this.roots().getFirst().resolve(names.getLast());
    }

    public boolean loadPath(Path path) {
        this.file.set(this.displayName(path));
        Config.save();
        return this.loadFile();
    }

    public boolean loadFile() {
        Path path = this.resolveFile();
        if (!Files.exists(path)) {
            this.say(Lang.f("File not found: %s", path.getFileName().toString()));
            return false;
        }

        try {
            this.schematic = LitematicLoader.load(path);
        } catch (RuntimeException | IOException e) {
            this.schematic = null;
            this.say(Lang.f("Could not read the file: %s", String.valueOf(e.getMessage())));
            return false;
        } catch (OutOfMemoryError var4) {
            this.schematic = null;
            this.say(Lang.t("Not enough memory to load this file: give the game more RAM in your launcher"));
            return false;
        }

        this.clearProjection();
        this.scanning = false;
        this.building = false;
        String var10001 = Lang.f(
            "Loaded %s: %d x %d x %d, %d blocks",
            this.schematic.name,
            this.schematic.sizeX(),
            this.schematic.sizeY(),
            this.schematic.sizeZ(),
            this.schematic.solidBlocks()
        );
        this.say(var10001 + (this.schematic.unknownBlocks > 0 ? " " + Lang.f("(%d unknown blocks skipped)", this.schematic.unknownBlocks) : ""));
        this.setActive(true);
        return true;
    }

    public void placeAtPlayer() {
        if (MC.player != null) {
            if (this.schematic == null) {
                this.say(Lang.t("Load a file first"));
            } else {
                this.origin = BlockPos.containing(MC.player.position());
                this.clearProjection();
                this.scanning = false;
                this.setActive(true);
                this.say(Lang.f("Schematic placed at %d %d %d", this.origin.getX(), this.origin.getY(), this.origin.getZ()));
            }
        }
    }

    public Schematic schematic() {
        return this.schematic;
    }

    public void setOrigin(BlockPos pos) {
        this.origin = pos;
    }

    public boolean isBuilding() {
        return this.building;
    }

    public long placed() {
        return this.walker != null ? this.walker.placed : this.placedCount;
    }

    public boolean isWalking() {
        return this.walking;
    }

    public boolean walkFinished() {
        return this.walker != null && this.walker.finished;
    }

    public void setWalkMode(boolean value) {
        this.walkMode.set(value);
    }

    public Input botInput() {
        return this.walking ? this.botInput : null;
    }

    public void setFile(String name) {
        this.file.set(name);
    }

    public void setUseCommands(boolean value) {
        this.useCommands.set(value);
    }

    public void setEasyPlace(boolean value) {
        this.easyPlace.set(value);
    }

    private BlockState wantedAt(BlockPos pos) {
        BlockPos base = this.base();
        if (this.schematic != null && base != null) {
            int wantedLayer = ((Double)this.layer.get()).intValue();

            for (Schematic.Region r : this.schematic.regions) {
                int lx = pos.getX() - base.getX() - this.schematic.offsetX(r);
                int ly = pos.getY() - base.getY() - this.schematic.offsetY(r);
                int lz = pos.getZ() - base.getZ() - this.schematic.offsetZ(r);
                if (lx >= 0
                    && ly >= 0
                    && lz >= 0
                    && lx < r.sizeX()
                    && ly < r.sizeY()
                    && lz < r.sizeZ()
                    && (wantedLayer <= 0 || this.schematic.offsetY(r) + ly == wantedLayer - 1)) {
                    BlockState state = r.at(lx, ly, lz);
                    if (!state.isAir()) {
                        return state;
                    }
                }
            }

            return null;
        } else {
            return null;
        }
    }

    private void sayEasy(String text) {
        long now = MC.level.getGameTime();
        if (!text.equals(this.lastEasyMessage) || now < this.lastEasyMessageAt || now - this.lastEasyMessageAt > 60L) {
            this.lastEasyMessage = text;
            this.lastEasyMessageAt = now;
            this.say(text);
        }
    }

    public boolean easyPlaceClick() {
        if ((Boolean)this.easyPlace.get()
            && this.isActive()
            && !this.walking
            && this.schematic != null
            && this.base() != null
            && MC.player != null
            && MC.level != null
            && MC.gameMode != null
            && !MC.player.isSpectator()
            && !MC.gameMode.isDestroying()
            && !MC.player.isHandsBusy()) {
            BlockPos target = EasyPlace.aimedCell(MC, this::wantedAt);
            if (target == null) {
                return false;
            }

            if (!this.walkingPermitted(false)) {
                this.sayEasy(Lang.t("Easy place is off: this server is not in your Allowed servers list"));
                return false;
            }

            switch (EasyPlace.place(MC, target, this::wantedAt)) {
                case MISSING_ITEM:
                    this.sayEasy(Lang.f("Missing %s: put some in your inventory", EasyPlace.itemName(this.wantedAt(target))));
                    break;
                case NO_SUPPORT:
                    this.sayEasy(Lang.t("Nothing to place it against yet: build next to it first"));
                    break;
                case NEEDS_NEIGHBOUR:
                    this.sayEasy(Lang.t("Place the block next to it first, so it faces the right way"));
                    break;
                case TOO_FAR:
                    this.sayEasy(Lang.t("Step closer to place it the right way"));
                    break;
                case PLACED:
                    this.lastEasyMessage = "";
            }

            return true;
        } else {
            return false;
        }
    }

    private BlockPos base() {
        return this.origin == null
            ? null
            : this.origin.offset(((Double)this.offsetX.get()).intValue(), ((Double)this.offsetY.get()).intValue(), ((Double)this.offsetZ.get()).intValue());
    }

    public List<SchematicBuilder.Material> materials() {
        List<SchematicBuilder.Material> list = new ArrayList<>();
        BlockPos base = this.base();
        if (this.schematic != null && MC.level != null) {
            Map<Block, long[]> counts = new HashMap<>();
            MutableBlockPos pos = new MutableBlockPos();

            for (Schematic.Region r : this.schematic.regions) {
                int bx = base == null ? 0 : base.getX() + this.schematic.offsetX(r);
                int by = base == null ? 0 : base.getY() + this.schematic.offsetY(r);
                int bz = base == null ? 0 : base.getZ() + this.schematic.offsetZ(r);

                for (int ly = 0; ly < r.sizeY(); ly++) {
                    for (int lz = 0; lz < r.sizeZ(); lz++) {
                        for (int lx = 0; lx < r.sizeX(); lx++) {
                            BlockState want = r.at(lx, ly, lz);
                            if (!want.isAir()) {
                                long[] c = counts.computeIfAbsent(want.getBlock(), k -> new long[2]);
                                c[0]++;
                                if (base != null) {
                                    pos.set(bx + lx, by + ly, bz + lz);
                                    if (MC.level.getBlockState(pos).getBlock() != want.getBlock()) {
                                        c[1]++;
                                    }
                                } else {
                                    c[1]++;
                                }
                            }
                        }
                    }
                }
            }

            counts.forEach((block, cx) -> list.add(new SchematicBuilder.Material(block, cx[0], cx[1])));
            list.sort(Comparator.comparingLong(SchematicBuilder.Material::missing).reversed().thenComparing(m -> m.block().getName().getString()));
            return list;
        } else {
            return list;
        }
    }

    private BlockPos aimedBlock() {
        return MC.player.pick(128.0, 1.0F, false) instanceof BlockHitResult block && block.getType() == Type.BLOCK
            ? block.getBlockPos()
            : MC.player.blockPosition();
    }

    public void setCorner(boolean first) {
        if (MC.player != null) {
            this.setCornerAt(first, this.aimedBlock());
        }
    }

    public void setCornerAt(boolean first, BlockPos aimed) {
        BlockPos pos = aimed.immutable();
        if (first) {
            this.cornerA = pos;
        } else {
            this.cornerB = pos;
        }

        this.setActive(true);
        int number = first ? 1 : 2;
        if (this.cornerA != null && this.cornerB != null) {
            this.say(
                Lang.f(
                    "Corner %d set at %d %d %d. Area: %d x %d x %d",
                    number,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ(),
                    Math.abs(this.cornerA.getX() - this.cornerB.getX()) + 1,
                    Math.abs(this.cornerA.getY() - this.cornerB.getY()) + 1,
                    Math.abs(this.cornerA.getZ() - this.cornerB.getZ()) + 1
                )
            );
        } else {
            this.say(Lang.f("Corner %d set at %d %d %d", number, pos.getX(), pos.getY(), pos.getZ()));
        }
    }

    public BlockPos corner(boolean first) {
        return first ? this.cornerA : this.cornerB;
    }

    public boolean holdsSelectionTool() {
        return this.isActive() && (Boolean)this.stickSelect.get() && MC.player != null && MC.screen == null && MC.player.getMainHandItem().is(Items.STICK);
    }

    public boolean selectionClick(boolean attack) {
        if (!this.holdsSelectionTool()) {
            return false;
        }

        this.setCorner(attack);
        return true;
    }

    private void clearSelection() {
        this.cornerA = null;
        this.cornerB = null;
        this.say(Lang.t("Selection cleared"));
    }

    public void startSaving() {
        if (MC.level == null || this.cornerA == null || this.cornerB == null) {
            this.say(Lang.t("Set the two corners first"));
        } else if (this.saver != null) {
            this.say(Lang.t("A save is already running"));
        } else {
            long volume = (Math.abs(this.cornerA.getX() - this.cornerB.getX()) + 1L)
                * (Math.abs(this.cornerA.getY() - this.cornerB.getY()) + 1L)
                * (Math.abs(this.cornerA.getZ() - this.cornerB.getZ()) + 1L);
            if (volume > AreaSaver.room()) {
                this.say(Lang.f("This area is too big for the memory given to the game: %d blocks", volume));
            } else {
                this.saver = new AreaSaver(MC.level, this.cornerA, this.cornerB);
                this.writing = null;
                this.setActive(true);
            }
        }
    }

    private void saveTick() {
        if (this.saver.level != MC.level) {
            this.saver = null;
            this.writing = null;
            this.say(Lang.t("Save cancelled: the world changed"));
        } else if (this.writing == null) {
            if (this.saver.step(4000000L)) {
                AreaSaver done = this.saver;
                Path folder = this.roots().getFirst();
                String name = (String)this.saveName.get();
                String author = MC.player.getName().getString();
                this.writing = CompletableFuture.supplyAsync(() -> done.save(folder, name, author), Util.backgroundExecutor());
            }
        } else if (this.writing.isDone()) {
            try {
                Path file = this.writing.join();
                this.say(
                    Lang.f(
                        "Saved %s: %d x %d x %d, %d blocks",
                        file.getFileName().toString(),
                        this.saver.sizeX,
                        this.saver.sizeY,
                        this.saver.sizeZ,
                        this.saver.solidBlocks()
                    )
                );
                if (this.saver.hadUnloadedParts()) {
                    this.say(Lang.t("Part of the area was not loaded and was saved as air"));
                }
            } catch (RuntimeException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                this.say(Lang.f("Could not save the area: %s", String.valueOf(cause.getMessage())));
            }

            this.saver = null;
            this.writing = null;
        }
    }

    public boolean isSaving() {
        return this.saver != null;
    }

    public AABB selectionBox() {
        if (this.cornerA == null && this.cornerB == null) {
            return null;
        }

        BlockPos a = this.cornerA != null ? this.cornerA : this.cornerB;
        BlockPos b = this.cornerB != null ? this.cornerB : this.cornerA;
        return new AABB(
            Math.min(a.getX(), b.getX()),
            Math.min(a.getY(), b.getY()),
            Math.min(a.getZ(), b.getZ()),
            Math.max(a.getX(), b.getX()) + 1,
            Math.max(a.getY(), b.getY()) + 1,
            Math.max(a.getZ(), b.getZ()) + 1
        );
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        AABB area = this.selectionBox();
        if (area != null) {
            drawer.box(area, -6564);
            if (this.cornerA != null) {
                drawer.box(new AABB(this.cornerA).inflate(0.03), -41892);
            }

            if (this.cornerB != null) {
                drawer.box(new AABB(this.cornerB).inflate(0.03), -10711809);
            }
        }
    }

    @Override
    public void onReload() {
        this.clearProjection();
        this.scanning = false;
    }

    @Override
    public void onDisable() {
        this.clearProjection();
        this.scanning = false;
        this.building = false;
        this.walking = false;
        this.botInput = null;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            if (this.building) {
                this.buildTick();
            }

            if (this.walking) {
                this.walkTick();
            }

            if (this.saver != null) {
                this.saveTick();
            }

            this.scanStep();
        }
    }

    private void scanStep() {
        BlockPos base = this.base();
        if (this.schematic != null && base != null) {
            long signature = ((base.asLong() * 31L + ((Double)this.layer.get()).intValue()) * 31L + ((Double)this.range.get()).intValue()) * 31L
                + ((Double)this.maxGhosts.get()).intValue() * 4L
                + (this.showWrong.get() ? 1 : 0)
                + (this.ghostBlocks.get() ? 2 : 0);
            if (signature != this.scanSignature) {
                this.scanSignature = signature;
                this.scanning = false;
                this.scanDelay = 0;
            }

            if (!this.scanning) {
                if (--this.scanDelay > 0) {
                    return;
                }

                this.scanning = true;
                this.scanRegion = 0;
                this.scanLayer = 0;
                this.scanRow = 0;
                this.scanCenter = MC.player.position();
                this.nearest.clear();
            }

            int wantedLayer = ((Double)this.layer.get()).intValue();
            double reach = (Double)this.range.get();
            int limit = ((Double)this.maxGhosts.get()).intValue();
            long deadline = System.nanoTime() + 1500000L;

            while (this.scanRegion < this.schematic.regions.size()) {
                Schematic.Region r = this.schematic.regions.get(this.scanRegion);
                if (this.scanLayer >= r.sizeY()) {
                    this.scanLayer = 0;
                    this.scanRow = 0;
                    this.scanRegion++;
                } else {
                    int by = base.getY() + this.schematic.offsetY(r) + this.scanLayer;
                    boolean layerShown = (wantedLayer == 0 || this.schematic.offsetY(r) + this.scanLayer == wantedLayer - 1)
                        && Math.abs(by + 0.5 - this.scanCenter.y) <= reach;
                    int bz = base.getZ() + this.schematic.offsetZ(r);
                    int fromZ = Math.max(0, (int)Math.floor(this.scanCenter.z - reach) - bz);
                    int toZ = Math.min(r.sizeZ() - 1, (int)Math.ceil(this.scanCenter.z + reach) - bz);
                    this.scanRow = Math.max(this.scanRow, fromZ);
                    if (layerShown && this.scanRow <= toZ) {
                        this.compareRow(r, base, this.scanLayer, this.scanRow, reach, limit);
                        this.scanRow++;
                        if (System.nanoTime() >= deadline) {
                            return;
                        }
                    } else {
                        this.scanLayer++;
                        this.scanRow = 0;
                    }
                }
            }

            this.publish();
            this.scanning = false;
            this.scanDelay = 8;
        } else {
            this.clearProjection();
            this.scanning = false;
        }
    }

    private void compareRow(Schematic.Region r, BlockPos base, int ly, int lz, double reach, int limit) {
        int bx = base.getX() + this.schematic.offsetX(r);
        int y = base.getY() + this.schematic.offsetY(r) + ly;
        int z = base.getZ() + this.schematic.offsetZ(r) + lz;
        int fromX = Math.max(0, (int)Math.floor(this.scanCenter.x - reach) - bx);
        int toX = Math.min(r.sizeX() - 1, (int)Math.ceil(this.scanCenter.x + reach) - bx);
        double dy = y + 0.5 - this.scanCenter.y;
        double dz = z + 0.5 - this.scanCenter.z;
        double reachSq = reach * reach;
        MutableBlockPos pos = new MutableBlockPos();

        for (int lx = fromX; lx <= toX; lx++) {
            BlockState want = r.at(lx, ly, lz);
            if (!want.isAir()) {
                double dx = bx + lx + 0.5 - this.scanCenter.x;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (!(distSq > reachSq) && (this.nearest.size() < limit || !(distSq >= this.nearest.peek().distSq))) {
                    pos.set(bx + lx, y, z);
                    BlockState have = MC.level.getBlockState(pos);
                    if (have.getBlock() != want.getBlock()) {
                        boolean empty = have.isAir() || !have.getFluidState().isEmpty();
                        if (empty || (Boolean)this.showWrong.get()) {
                            this.nearest.add(new SchematicBuilder.Ghost(pos.immutable(), empty, distSq, want));
                            if (this.nearest.size() > limit) {
                                this.nearest.poll();
                            }
                        }
                    }
                }
            }
        }
    }

    private void publish() {
        List<EspModule.Target> shown = new ArrayList<>(this.nearest.size());
        Map<Block, String> names = new HashMap<>();

        for (SchematicBuilder.Ghost g : this.nearest) {
            shown.add(
                new EspModule.Target(
                    new AABB(g.pos),
                    g.empty ? (Integer)this.missingColor.get() : (Integer)this.wrongColor.get(),
                    null,
                    names.computeIfAbsent(g.state.getBlock(), b -> b.getName().getString())
                )
            );
        }

        List<GhostBlocks.Entry> list = List.of();
        if ((Boolean)this.ghostBlocks.get()) {
            List<SchematicBuilder.Ghost> near = new ArrayList<>();

            for (SchematicBuilder.Ghost g : this.nearest) {
                if (g.empty && g.distSq <= 9216.0) {
                    near.add(g);
                }
            }

            near.sort(Comparator.comparingDouble(SchematicBuilder.Ghost::distSq).reversed());
            Map<BlockState, GhostBlocks.Mesh> meshes = new HashMap<>();
            list = new ArrayList<>();

            for (SchematicBuilder.Ghost g : near.subList(Math.max(0, near.size() - 20000), near.size())) {
                GhostBlocks.Mesh mesh = meshes.computeIfAbsent(g.state, s -> GhostBlocks.mesh(s, MC.level));
                if (!mesh.isEmpty()) {
                    int sides = 0;

                    for (Direction d : Direction.values()) {
                        BlockState neighbour = this.wantedAt(g.pos.relative(d));
                        if (neighbour == null || !neighbour.isSolidRender()) {
                            sides |= 1 << d.ordinal();
                        }
                    }

                    list.add(new GhostBlocks.Entry(g.pos.getX(), g.pos.getY(), g.pos.getZ(), mesh, sides));
                }
            }
        }

        this.nearest.clear();
        this.ghost = shown;
        this.models = list;
    }

    public List<GhostBlocks.Entry> ghostBlocks() {
        return this.ghostBlocks.get() ? this.models : List.of();
    }

    public float ghostOpacity() {
        return ((Double)this.ghostOpacity.get()).floatValue();
    }

    private void clearProjection() {
        this.ghost = List.of();
        this.models = List.of();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.ghost);
    }

    @Override
    public String info() {
        if (this.saver != null) {
            return this.saver.percent() + "%";
        } else if (this.walking && this.walker != null && this.walker.total > 0L) {
            long var1 = Math.min(100L, this.walker.placed * 100L / this.walker.total);
            return var1 + "%";
        } else if (this.building && this.schematic != null && this.schematic.solidBlocks() > 0L) {
            long var10000 = Math.min(100L, this.placedCount * 100L / this.schematic.solidBlocks());
            return var10000 + "%";
        } else {
            return this.schematic == null ? "-" : String.valueOf(this.ghost.size());
        }
    }

    public void startBuild() {
        if (this.schematic == null) {
            this.say(Lang.t("Load a file first"));
        } else if (this.base() == null) {
            this.say(Lang.t("Place the schematic first"));
        } else if ((Boolean)this.walkMode.get()) {
            this.startWalking();
        } else {
            boolean viaCommands = !MC.hasSingleplayerServer() || (Boolean)this.useCommands.get();
            if (viaCommands && (MC.getConnection() == null || !MC.player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))) {
                this.say(Lang.t("Auto-build needs operator rights on this server: it builds with the server's own commands"));
            } else {
                this.commandMode = viaCommands;
                this.walker = null;
                this.batchRunning.set(false);
                this.building = true;
                this.buildRegion = 0;
                this.buildLy = 0;
                this.buildLz = 0;
                this.buildLx = 0;
                this.placedCount = 0L;
                this.setActive(true);
                this.say(Lang.f("Building %s...", this.schematic.name));
            }
        }
    }

    private String currentHost() {
        if (MC.getCurrentServer() == null) {
            return "";
        }

        String host = MC.getCurrentServer().ip.toLowerCase().trim();
        int colon = host.lastIndexOf(58);
        return colon > 0 && host.indexOf(58) == colon ? host.substring(0, colon) : host;
    }

    public static boolean hostBlocked(String host) {
        return host.contains("none");
    }

    public static boolean hostAllowed(String host, String list) {
        if (host.isEmpty()) {
            return false;
        }

        for (String entry : list.toLowerCase().split("[,;\\s]+")) {
            String e = entry.trim();
            int colon = e.lastIndexOf(58);
            if (colon > 0 && e.indexOf(58) == colon) {
                e = e.substring(0, colon);
            }

            if (!e.isEmpty() && (host.equals(e) || host.endsWith("." + e))) {
                return true;
            }
        }

        return false;
    }

    private boolean walkingPermitted(boolean announce) {
        if (MC.hasSingleplayerServer()) {
            return true;
        }

        String host = this.currentHost();
        if (host.isEmpty()) {
            return false;
        }

        if (hostBlocked(host)) {
            if (announce) {
                this.say(Lang.t("This server forbids automation: the walking build is never started here"));
            }

            return false;
        } else if (!hostAllowed(host, (String)this.allowedServers.get())) {
            if (announce) {
                this.say(Lang.f("%s is not in your Allowed servers list. Add it only if its rules or its owner allow automatic building", host));
            }

            return false;
        } else {
            return true;
        }
    }

    private void startWalking() {
        if (this.walkingPermitted(true)) {
            if (this.schematic.solidBlocks() > Runtime.getRuntime().maxMemory() / 4L / 100L) {
                this.say(Lang.t("This schematic is too big to build by walking: use the instant build"));
            } else {
                int delay = MC.hasSingleplayerServer() ? ((Double)this.placeDelay.get()).intValue() : Math.max(3, ((Double)this.placeDelay.get()).intValue());
                this.walker = new WalkBuilder(this.schematic, this.base(), delay);
                this.walking = true;
                this.building = false;
                this.lastMissing = "";
                this.setActive(true);
                this.say(Lang.f("%s is being built by your character...", this.schematic.name));
            }
        }
    }

    private void walkTick() {
        if (this.walker != null && this.walkingPermitted(false)) {
            this.botInput = this.walker.tick();
            if (this.walker.missingItem != null && !this.walker.missingItem.equals(this.lastMissing)) {
                this.lastMissing = this.walker.missingItem;
                this.say(Lang.f("Missing %s: put some in your inventory", this.lastMissing));
            } else if (this.walker.missingItem == null) {
                this.lastMissing = "";
            }

            if (this.walker.finished) {
                int skippedCount = this.walker.skippedCount();
                this.say(
                    skippedCount > 0
                        ? Lang.f("Done: %d blocks placed, %d could not be placed", this.walker.placed, skippedCount)
                        : Lang.f("Done: %d blocks placed", this.walker.placed)
                );
                this.stopWalking(false);
            }
        } else {
            this.stopWalking(false);
        }
    }

    private void stopWalking(boolean announce) {
        if (this.walking && announce) {
            this.say(Lang.f("Stopped after %d blocks", this.walker == null ? 0L : this.walker.placed));
        }

        this.walking = false;
        this.botInput = null;
    }

    public void stopBuilding() {
        if (this.walking) {
            this.stopWalking(true);
        }

        if (this.building) {
            this.building = false;
            this.say(Lang.f("Stopped after %d blocks", this.placedCount));
        }
    }

    private void advance(Schematic.Region r, int by) {
        this.buildLx += by;
        if (this.buildLx >= r.sizeX()) {
            this.buildLx = 0;
            this.buildLz++;
            if (this.buildLz >= r.sizeZ()) {
                this.buildLz = 0;
                this.buildLy++;
                if (this.buildLy >= r.sizeY()) {
                    this.buildLy = 0;
                    this.buildRegion++;
                }
            }
        }
    }

    private void commandTick() {
        BlockPos base = this.base();
        if (MC.getConnection() != null && this.schematic != null && base != null) {
            int budget = ((Double)this.commandsPerTick.get()).intValue();

            while (budget > 0 && this.buildRegion < this.schematic.regions.size()) {
                Schematic.Region r = this.schematic.regions.get(this.buildRegion);
                BlockState want = r.at(this.buildLx, this.buildLy, this.buildLz);
                if (want.isAir()) {
                    this.advance(r, 1);
                } else {
                    int run = 1;

                    while (this.buildLx + run < r.sizeX() && r.at(this.buildLx + run, this.buildLy, this.buildLz) == want) {
                        run++;
                    }

                    int x = base.getX() + this.schematic.offsetX(r) + this.buildLx;
                    int y = base.getY() + this.schematic.offsetY(r) + this.buildLy;
                    int z = base.getZ() + this.schematic.offsetZ(r) + this.buildLz;
                    MC.getConnection()
                        .sendCommand("fill " + x + " " + y + " " + z + " " + (x + run - 1) + " " + y + " " + z + " " + BlockStateParser.serialize(want));
                    this.placedCount += run;
                    budget--;
                    this.advance(r, run);
                }
            }

            if (this.buildRegion >= this.schematic.regions.size()) {
                this.building = false;
                this.say(Lang.f("Done: %d blocks placed", this.placedCount));
            }
        } else {
            this.building = false;
        }
    }

    private void buildTick() {
        if (this.commandMode) {
            this.commandTick();
        } else {
            IntegratedServer server = MC.getSingleplayerServer();
            if (server != null && this.schematic != null && this.base() != null) {
                ServerLevel level = server.getLevel(MC.level.dimension());
                if (level == null) {
                    this.building = false;
                } else if (!this.batchRunning.get()) {
                    BlockPos base = this.base();
                    int budget = ((Double)this.blocksPerTick.get()).intValue();
                    List<BlockPos> positions = new ArrayList<>();
                    List<BlockState> states = new ArrayList<>();

                    while (budget > 0 && this.buildRegion < this.schematic.regions.size()) {
                        Schematic.Region r = this.schematic.regions.get(this.buildRegion);
                        BlockState want = r.at(this.buildLx, this.buildLy, this.buildLz);
                        if (!want.isAir()) {
                            positions.add(
                                new BlockPos(
                                    base.getX() + this.schematic.offsetX(r) + this.buildLx,
                                    base.getY() + this.schematic.offsetY(r) + this.buildLy,
                                    base.getZ() + this.schematic.offsetZ(r) + this.buildLz
                                )
                            );
                            states.add(want);
                            budget--;
                        }

                        this.advance(r, 1);
                    }

                    if (!positions.isEmpty()) {
                        this.placedCount = this.placedCount + positions.size();
                        this.batchRunning.set(true);
                        server.execute(() -> {
                            try {
                                for (int i = 0; i < positions.size(); i++) {
                                    level.setBlock(positions.get(i), states.get(i), 2);
                                }
                            } finally {
                                this.batchRunning.set(false);
                            }
                        });
                    }

                    if (this.buildRegion >= this.schematic.regions.size()) {
                        this.building = false;
                        this.say(Lang.f("Done: %d blocks placed", this.placedCount));
                    }
                }
            } else {
                this.building = false;
            }
        }
    }

    private record Ghost(BlockPos pos, boolean empty, double distSq, BlockState state) {
    }

    public record Material(Block block, long needed, long missing) {
    }
}
