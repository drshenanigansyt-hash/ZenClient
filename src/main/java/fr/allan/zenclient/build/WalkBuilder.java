package fr.allan.zenclient.build;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class WalkBuilder {
    static final int EXACT = 1000;
    private static final int EXTRA_NODES = 300;
    private static final double REACH_MARGIN = 0.3;
    private static final int MARGIN = 24;
    private static final int MAX_NODES = 400000;
    private static final long SEARCH_BUDGET_NANOS = 2000000L;
    private static final float[] YAWS = new float[]{0.0F, 90.0F, 180.0F, 270.0F};
    private static final float[] PITCHES = new float[]{0.0F, 50.0F, -50.0F};
    private final Minecraft mc = Minecraft.getInstance();
    private final TreeMap<Integer, List<WalkBuilder.Cell>> layers = new TreeMap<>();
    private final LongOpenHashSet futureCells = new LongOpenHashSet();
    private final LongOpenHashSet skipped = new LongOpenHashSet();
    private final LongOpenHashSet deferred = new LongOpenHashSet();
    private final int placeDelay;
    public final long total;
    public long placed;
    public boolean finished;
    public String status = "";
    public String missingItem;
    private WalkBuilder.Cell target;
    private WalkBuilder.Plan plan;
    private int pathIndex;
    private int cooldown;
    private int targetTicks;
    private int timeLimit;
    private int attempts;
    private Long2LongOpenHashMap searchParent;
    private LongArrayFIFOQueue searchQueue;
    private BlockPos searchStart;
    private List<Direction> searchSupports;
    private List<Direction> searchExactSides = List.of();
    private boolean searchExactPossible;
    private WalkBuilder.Plan searchFallback;
    private int searchExtra;
    private int searchNodes;
    private int searchMinX;
    private int searchMaxX;
    private int searchMinZ;
    private int searchMaxZ;
    private int jumpCooldown;
    private boolean rotationSet;
    private boolean retried;
    private int skippedCount;
    private Vec3 lastPos = Vec3.ZERO;
    private int stuckTicks;

    public WalkBuilder(Schematic schematic, BlockPos base, int placeDelay) {
        this.placeDelay = placeDelay;
        long count = 0L;

        for (Schematic.Region r : schematic.regions) {
            int bx = base.getX() + schematic.offsetX(r);
            int by = base.getY() + schematic.offsetY(r);
            int bz = base.getZ() + schematic.offsetZ(r);

            for (int ly = 0; ly < r.sizeY(); ly++) {
                for (int lz = 0; lz < r.sizeZ(); lz++) {
                    for (int lx = 0; lx < r.sizeX(); lx++) {
                        BlockState state = r.at(lx, ly, lz);
                        if (!state.isAir()) {
                            BlockPos pos = new BlockPos(bx + lx, by + ly, bz + lz);
                            this.layers.computeIfAbsent(pos.getY(), k -> new ArrayList<>()).add(new WalkBuilder.Cell(pos, state));
                            this.futureCells.add(pos.asLong());
                            count++;
                        }
                    }
                }
            }
        }

        this.total = count;
    }

    public int skippedCount() {
        return this.skippedCount;
    }

    public Input tick() {
        LocalPlayer player = this.mc.player;
        ClientLevel level = this.mc.level;
        if (player != null && level != null && !this.finished) {
            player.getAbilities().flying = false;
            if (this.jumpCooldown > 0) {
                this.jumpCooldown--;
            }

            if (this.cooldown > 0) {
                this.cooldown--;
                return this.idle();
            }

            if (this.target == null) {
                this.target = this.pickTarget(player);
                this.plan = null;
                this.searchQueue = null;
                this.attempts = 0;
                this.targetTicks = 0;
                this.timeLimit = 600;
                this.rotationSet = false;
                if (this.target == null) {
                    this.finished = true;
                    this.status = this.skippedCount > 0 ? "Finished, " + this.skippedCount + " blocks could not be placed" : "Finished";
                    return null;
                }
            }

            if (!this.isDone(level, this.target)) {
                if (++this.targetTicks > this.timeLimit) {
                    this.skip(this.target);
                    return this.idle();
                }

                if (this.plan == null) {
                    if (this.searchQueue == null && !this.beginSearch(level, player, this.target)) {
                        this.skip(this.target);
                        return this.idle();
                    }

                    this.plan = this.continueSearch(level, player, this.target);
                    if (this.plan == null) {
                        if (this.searchQueue == null) {
                            this.skip(this.target);
                        }

                        return this.idle();
                    }

                    if (this.plan.score < 1000 && this.betterSupportComing(level, this.target)) {
                        this.deferred.add(this.target.pos.asLong());
                        this.target = null;
                        this.plan = null;
                        return this.idle();
                    }

                    this.pathIndex = 0;
                    this.rotationSet = false;
                    this.targetTicks = 0;
                    this.timeLimit = 300 + this.plan.path.size() * 12;
                }

                return this.follow(level, player);
            } else {
                this.placed++;

                for (Direction d : Direction.values()) {
                    this.deferred.remove(this.target.pos.relative(d).asLong());
                }

                this.target = null;
                this.plan = null;
                return this.idle();
            }
        } else {
            return null;
        }
    }

    private Input idle() {
        return new Input(false, false, false, false, false, false, false);
    }

    private void skip(WalkBuilder.Cell cell) {
        this.skipped.add(cell.pos.asLong());
        this.skippedCount++;
        this.target = null;
        this.plan = null;
    }

    private boolean isDone(ClientLevel level, WalkBuilder.Cell cell) {
        return level.getBlockState(cell.pos).getBlock() == cell.state.getBlock();
    }

    private WalkBuilder.Cell pickTarget(LocalPlayer player) {
        while (true) {
            for (Entry<Integer, List<WalkBuilder.Cell>> layer : this.layers.entrySet()) {
                WalkBuilder.Cell best = null;
                double bestDist = Double.MAX_VALUE;

                for (WalkBuilder.Cell c : layer.getValue()) {
                    long key = c.pos.asLong();
                    if (!this.skipped.contains(key) && !this.deferred.contains(key) && !this.isDone(this.mc.level, c)) {
                        double d = c.pos.distToCenterSqr(player.getX(), c.pos.getY() + 0.5, player.getZ());
                        if (d < bestDist) {
                            bestDist = d;
                            best = c;
                        }
                    }
                }

                if (best != null) {
                    return best;
                }
            }

            if (!this.deferred.isEmpty()) {
                this.deferred.clear();
            } else {
                if (this.retried || this.skipped.isEmpty()) {
                    return null;
                }

                this.retried = true;
                this.skippedCount = 0;
                this.skipped.clear();
            }
        }
    }

    static List<Direction> exactSides(ClientLevel level, LocalPlayer player, WalkBuilder.Cell cell) {
        Item item = cell.state.getBlock().asItem();
        List<Direction> sides = new ArrayList<>();

        for (Direction d : Direction.values()) {
            BlockPos n = cell.pos.relative(d);
            Direction face = d.getOpposite();

            for (double f : fractions(face)) {
                if (bestRotation(level, player, cell, item, n, face, hitPoint(n, face, f), new float[2]) >= 1000) {
                    sides.add(d);
                    break;
                }
            }
        }

        return sides;
    }

    private boolean betterSupportComing(ClientLevel level, WalkBuilder.Cell cell) {
        for (Direction d : this.searchExactSides) {
            BlockPos n = cell.pos.relative(d);
            long key = n.asLong();
            if (this.futureCells.contains(key) && !this.skipped.contains(key) && !this.deferred.contains(key) && !isSolidSupport(level.getBlockState(n))) {
                return true;
            }
        }

        return false;
    }

    static double[] fractions(Direction face) {
        return face.getAxis() == Axis.Y ? new double[]{0.5} : new double[]{0.25, 0.75};
    }

    static boolean isSolidSupport(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.canBeReplaced();
    }

    private boolean passable(ClientLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getCollisionShape(level, pos).isEmpty() && s.getFluidState().isEmpty() && !s.is(Blocks.FIRE) && !s.is(Blocks.SOUL_FIRE);
    }

    private boolean standable(ClientLevel level, BlockPos c) {
        if (!this.futureCells.contains(c.asLong()) && !this.futureCells.contains(c.above().asLong())) {
            BlockPos below = c.below();
            BlockState floor = level.getBlockState(below);
            boolean floorOk = !floor.getCollisionShape(level, below).isEmpty()
                && floor.getFluidState().isEmpty()
                && !floor.is(Blocks.MAGMA_BLOCK)
                && !floor.is(Blocks.CACTUS)
                && !floor.is(Blocks.CAMPFIRE);
            return floorOk && this.passable(level, c) && this.passable(level, c.above());
        } else {
            return false;
        }
    }

    private boolean beginSearch(ClientLevel level, LocalPlayer player, WalkBuilder.Cell cell) {
        if (cell.state.getBlock().asItem() == Items.AIR) {
            return false;
        }

        BlockPos t = cell.pos;
        this.searchSupports = new ArrayList<>();

        for (Direction d : Direction.values()) {
            if (isSolidSupport(level.getBlockState(t.relative(d)))) {
                this.searchSupports.add(d);
            }
        }

        if (this.searchSupports.isEmpty()) {
            return false;
        }

        this.searchStart = BlockPos.containing(player.position());
        this.searchMinX = Math.min(this.searchStart.getX(), t.getX()) - 24;
        this.searchMaxX = Math.max(this.searchStart.getX(), t.getX()) + 24;
        this.searchMinZ = Math.min(this.searchStart.getZ(), t.getZ()) - 24;
        this.searchMaxZ = Math.max(this.searchStart.getZ(), t.getZ()) + 24;
        this.searchParent = new Long2LongOpenHashMap();
        this.searchQueue = new LongArrayFIFOQueue();
        this.searchParent.put(this.searchStart.asLong(), this.searchStart.asLong());
        this.searchQueue.enqueue(this.searchStart.asLong());
        this.searchNodes = 0;
        this.searchFallback = null;
        this.searchExtra = 0;
        this.searchExactSides = exactSides(level, player, cell);
        Stream var10001 = this.searchExactSides.stream();
        List var10002 = this.searchSupports;
        this.searchExactPossible = var10001.anyMatch(var10002::contains);
        return true;
    }

    private WalkBuilder.Plan continueSearch(ClientLevel level, LocalPlayer player, WalkBuilder.Cell cell) {
        Item item = cell.state.getBlock().asItem();
        BlockPos t = cell.pos;
        long deadline = System.nanoTime() + 2000000L;

        while (!this.searchQueue.isEmpty() && this.searchNodes++ < 400000) {
            BlockPos c = BlockPos.of(this.searchQueue.dequeueLong());
            if (!c.equals(t) && !c.above().equals(t)) {
                WalkBuilder.Plan spot = this.placementFrom(level, player, cell, item, c, this.searchSupports);
                if (spot != null && (spot.score >= 1000 || this.searchFallback == null)) {
                    WalkBuilder.Plan found = new WalkBuilder.Plan(
                        this.pathTo(this.searchParent, this.searchStart, c), c, spot.support, spot.face, spot.hit, spot.yaw, spot.pitch, spot.score
                    );
                    if (spot.score >= 1000 || !this.searchExactPossible) {
                        this.searchQueue = null;
                        return found;
                    }

                    this.searchFallback = found;
                }
            }

            if (this.searchFallback != null && ++this.searchExtra > 300) {
                break;
            }

            for (Direction d : Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos n = c.relative(d).above(dy);
                    if (n.getX() >= this.searchMinX
                        && n.getX() <= this.searchMaxX
                        && n.getZ() >= this.searchMinZ
                        && n.getZ() <= this.searchMaxZ
                        && !this.searchParent.containsKey(n.asLong())
                        && this.standable(level, n)
                        && this.canMove(level, c, d, dy)) {
                        this.searchParent.put(n.asLong(), c.asLong());
                        this.searchQueue.enqueue(n.asLong());
                        break;
                    }
                }
            }

            if ((this.searchNodes & 63) == 0 && System.nanoTime() >= deadline) {
                return null;
            }
        }

        this.searchQueue = null;
        return this.searchFallback;
    }

    private boolean canMove(ClientLevel level, BlockPos from, Direction d, int dy) {
        BlockPos side = from.relative(d);
        if (dy == 1) {
            return this.passable(level, from.above(2)) && this.passable(level, side.above(2));
        }

        if (dy == 0) {
            return true;
        }

        for (int i = 0; i >= dy; i--) {
            if (!this.passable(level, side.above(i)) || !this.passable(level, side.above(i + 1))) {
                return false;
            }
        }

        return true;
    }

    private List<BlockPos> pathTo(Long2LongOpenHashMap parent, BlockPos start, BlockPos end) {
        List<BlockPos> path = new ArrayList<>();
        long cur = end.asLong();

        while (cur != start.asLong()) {
            path.add(BlockPos.of(cur));
            cur = parent.get(cur);
        }

        path.add(start);
        Collections.reverse(path);
        return path;
    }

    private WalkBuilder.Plan placementFrom(ClientLevel level, LocalPlayer player, WalkBuilder.Cell cell, Item item, BlockPos stand, List<Direction> supports) {
        Vec3 eye = new Vec3(stand.getX() + 0.5, stand.getY() + 1.62, stand.getZ() + 0.5);
        BlockPos t = cell.pos;
        double reach = player.blockInteractionRange() - 0.3;
        WalkBuilder.Plan best = null;
        int bestScore = -1;

        for (Direction d : supports) {
            BlockPos n = t.relative(d);
            Direction face = d.getOpposite();

            for (double f : fractions(face)) {
                Vec3 hit = hitPoint(n, face, f);
                if (!(eye.distanceTo(hit) > reach)) {
                    float[] angles = new float[2];
                    int score = bestRotation(level, player, cell, item, n, face, hit, angles);
                    if (score > bestScore) {
                        bestScore = score;
                        best = new WalkBuilder.Plan(List.of(), stand, n, face, hit, angles[0], angles[1], score);
                        if (score >= 1000) {
                            return best;
                        }
                    }
                }
            }
        }

        return best;
    }

    static Vec3 hitPoint(BlockPos block, Direction face, double fraction) {
        Vec3 center = Vec3.atCenterOf(block);
        Vec3 normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 p = center.add(normal.scale(0.5));
        if (face.getAxis() != Axis.Y) {
            p = new Vec3(p.x, block.getY() + fraction, p.z);
        }

        return p;
    }

    static int bestRotation(ClientLevel level, LocalPlayer player, WalkBuilder.Cell cell, Item item, BlockPos support, Direction face, Vec3 hit, float[] out) {
        float oy = player.getYRot();
        float ox = player.getXRot();
        float oyo = player.yRotO;
        float oxo = player.xRotO;
        int best = -1;

        try {
            for (float yaw : YAWS) {
                for (float pitch : PITCHES) {
                    player.setYRot(yaw);
                    player.setXRot(pitch);
                    player.yRotO = yaw;
                    player.xRotO = pitch;
                    BlockPlaceContext ctx = new BlockPlaceContext(
                        level, player, InteractionHand.MAIN_HAND, new ItemStack(item), new BlockHitResult(hit, face, support, false)
                    );
                    BlockState candidate = cell.state.getBlock().getStateForPlacement(ctx);
                    if (candidate != null) {
                        int score = score(cell.state, candidate);
                        if (score > best) {
                            best = score;
                            out[0] = yaw;
                            out[1] = pitch;
                        }
                    }
                }
            }
        } finally {
            player.setYRot(oy);
            player.setXRot(ox);
            player.yRotO = oyo;
            player.xRotO = oxo;
        }

        return best;
    }

    private static boolean ignored(Property<?> property) {
        return property == BlockStateProperties.WATERLOGGED
            || property == BlockStateProperties.POWERED
            || property == BlockStateProperties.OPEN
            || property == BlockStateProperties.LIT
            || property == BlockStateProperties.STAIRS_SHAPE;
    }

    private static int score(BlockState wanted, BlockState candidate) {
        int equal = 0;
        boolean exact = true;

        for (Property<?> p : wanted.getProperties()) {
            if (!ignored(p)) {
                if (candidate.hasProperty(p) && wanted.getValue(p).equals(candidate.getValue(p))) {
                    equal++;
                } else {
                    exact = false;
                }
            }
        }

        return exact ? 1000 + equal : equal;
    }

    private Input follow(ClientLevel level, LocalPlayer player) {
        Vec3 p = player.position();

        List<BlockPos> path;
        for (path = this.plan.path; this.pathIndex < path.size() && this.reached(p, path.get(this.pathIndex)); this.stuckTicks = 0) {
            this.pathIndex++;
        }

        if (this.pathIndex < path.size()) {
            return this.walkTo(player, path.get(this.pathIndex));
        }

        if (!player.onGround()) {
            return this.idle();
        }

        Item item = this.target.state.getBlock().asItem();
        if (!ensureItem(this.mc, player, item)) {
            ItemStack var10001 = new ItemStack(item);
            this.status = "Missing: " + var10001.getHoverName().getString();
            this.missingItem = new ItemStack(item).getHoverName().getString();
            return this.idle();
        }

        this.missingItem = null;
        this.status = "";
        if (!this.rotationSet) {
            player.setYRot(this.plan.yaw);
            player.setXRot(this.plan.pitch);
            player.yHeadRot = this.plan.yaw;
            this.rotationSet = true;
            return this.idle();
        }

        BlockHitResult hit = new BlockHitResult(this.plan.hit, this.plan.face, this.plan.support, false);
        InteractionResult result = this.mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
        player.swing(InteractionHand.MAIN_HAND);
        this.attempts++;
        this.cooldown = this.placeDelay;
        if ((!result.consumesAction() || this.attempts >= 3) && !this.isDone(level, this.target) && this.attempts >= 3) {
            this.skip(this.target);
        }

        return this.idle();
    }

    private boolean reached(Vec3 p, BlockPos cell) {
        double dx = p.x - (cell.getX() + 0.5);
        double dz = p.z - (cell.getZ() + 0.5);
        return dx * dx + dz * dz < 0.07 && Math.abs(p.y - cell.getY()) < 0.7;
    }

    private Input walkTo(LocalPlayer player, BlockPos cell) {
        Vec3 p = player.position();
        double dx = cell.getX() + 0.5 - p.x;
        double dz = cell.getZ() + 0.5 - p.z;
        float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
        player.setYRot(yaw);
        player.setXRot(10.0F);
        player.yHeadRot = yaw;
        boolean jump = false;
        if (player.onGround() && this.jumpCooldown == 0 && (cell.getY() > Math.floor(p.y + 0.01) || player.horizontalCollision)) {
            jump = true;
            this.jumpCooldown = 12;
        }

        if (p.distanceToSqr(this.lastPos) < 4.0E-4) {
            this.stuckTicks++;
        } else {
            this.stuckTicks = 0;
        }

        this.lastPos = p;
        if (this.stuckTicks > 50) {
            this.skip(this.target);
            return this.idle();
        } else {
            return new Input(true, false, false, false, jump, false, false);
        }
    }

    static boolean ensureItem(Minecraft mc, LocalPlayer player, Item item) {
        Inventory inventory = player.getInventory();

        for (int slot = 0; slot < 9; slot++) {
            if (inventory.getItem(slot).is(item)) {
                inventory.setSelectedSlot(slot);
                return true;
            }
        }

        if (player.getAbilities().instabuild) {
            inventory.setItem(0, new ItemStack(item, 64));
            mc.gameMode.handleCreativeModeItemAdd(new ItemStack(item, 64), 36);
            inventory.setSelectedSlot(0);
            return true;
        }

        for (int slot = 9; slot < 36; slot++) {
            if (inventory.getItem(slot).is(item)) {
                mc.gameMode.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, 0, ClickType.SWAP, player);
                inventory.setSelectedSlot(0);
                return true;
            }
        }

        return false;
    }

    public record Cell(BlockPos pos, BlockState state) {
    }

    private record Plan(List<BlockPos> path, BlockPos stand, BlockPos support, Direction face, Vec3 hit, float yaw, float pitch, int score) {
    }
}
