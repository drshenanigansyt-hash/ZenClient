package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Set;

/**
 * Actively prods the server to reveal blocks it is hiding. Many anti-xray engines (Paper engine-mode 1/2) send plain
 * stone where there are really ores / obsidian until the client interacts near them; a dig-start packet on a nearby
 * solid block makes the server de-obfuscate that spot and send the real blocks. This sends a START then an immediate
 * ABORT dig, so nothing is actually broken, rate-limited to stay inside the server's packet budget. The reveals it
 * triggers are picked up and marked by Reveal Probe / Chunk Memory. It does NOT flood the server: over-sending only
 * gets you kicked, it never makes the server send more than it would.
 *
 * Honest limits: this is server-visible. Rapid dig-start/abort is exactly the pattern anti-cheats (Grim, etc.) watch
 * for, so keep the rate low, and on a server with no anti-xray (classic 2b2t) it reveals nothing. Survival only; it
 * never runs in creative (where a dig would break the block instantly).
 */
public class RevealPing extends Module {
    private static final Set<Block> FILLERS = Set.of(
        Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.NETHERRACK, Blocks.END_STONE, Blocks.GRANITE, Blocks.DIORITE,
        Blocks.ANDESITE, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.CALCITE, Blocks.SMOOTH_BASALT
    );
    private final Setting.Number reach = this.add(
        new Setting.Number("Reach", "Only prod blocks within this distance of your eyes (the server ignores digs past about 6)", 4.5, 2.0, 6.0)
    );
    private final Setting.Number perSecond = this.add(
        new Setting.Number("Probes per second", "How many dig-start/abort pairs to send each second. Keep it low: this is visible to anti-cheat", 3.0, 1.0, 10.0)
    );
    private final Setting.Bool sweep = this.add(
        new Setting.Bool("Sweep nearby", "Also prod exposed stone around you, not only the block your crosshair is on (more reveals, more visible)", false)
    );
    private final Setting.Number reprobe = this.add(
        new Setting.Number("Re-probe delay", "Seconds before the same block may be prodded again", 8.0, 1.0, 60.0)
    );
    private final Map<Long, Long> recent = new HashMap<>();
    private double credit;
    private int sent;

    public RevealPing() {
        super("Reveal Ping", "Prods the server to reveal anti-xray-hidden blocks (ores, obsidian) by sending a dig-start then an immediate abort, rate-limited. Reveal Probe / Chunk Memory mark what shows up.", Category.RENDER);
        this.restoreOnLoad = false;
    }

    @Override
    public void onDisable() {
        this.credit = 0.0;
        this.recent.clear();
        if (MC.gameMode != null && MC.gameMode.isDestroying()) {
            MC.gameMode.stopDestroyBlock();
        }
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        // Survival only: in creative a dig breaks the block instantly, and spectator/adventure can't trigger a reveal
        if (MC.gameMode.getPlayerMode() != GameType.SURVIVAL) {
            return;
        }
        // Don't fight the player's own mining
        if (MC.player.isUsingItem() || MC.options.keyAttack.isDown() || MC.options.keyUse.isDown()) {
            return;
        }

        double rate = this.perSecond.get();
        this.credit = Math.min(rate, this.credit + rate / 20.0);
        long now = System.currentTimeMillis();
        long delayMs = (long)(this.reprobe.get() * 1000.0);
        this.prune(now, delayMs);

        while (this.credit >= 1.0) {
            BlockPos target = this.pick(now, delayMs);
            if (target == null) {
                break;
            }
            this.probe(target);
            this.recent.put(target.asLong(), now);
            this.credit -= 1.0;
            this.sent++;
        }
    }

    private void prune(long now, long delayMs) {
        Iterator<Map.Entry<Long, Long>> it = this.recent.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > delayMs) {
                it.remove();
            }
        }
    }

    private boolean filler(BlockState s) {
        return FILLERS.contains(s.getBlock());
    }

    private BlockPos pick(long now, long delayMs) {
        Vec3 eye = MC.player.getEyePosition();
        double reachSq = this.reach.get() * this.reach.get();

        // The block the crosshair is on, if it is plain filler and in reach
        if (MC.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            if (this.filler(MC.level.getBlockState(pos)) && eye.distanceToSqr(Vec3.atCenterOf(pos)) <= reachSq && this.fresh(pos, now, delayMs)) {
                return pos;
            }
        }

        if (!this.sweep.get()) {
            return null;
        }

        // Nearest exposed filler block within reach that wasn't prodded recently
        int r = (int)Math.ceil(this.reach.get());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int bx = MC.player.getBlockX();
        int by = (int)Math.floor(eye.y);
        int bz = MC.player.getBlockZ();
        BlockPos best = null;
        double bestSq = reachSq;

        for (int dy = -r; dy <= r; dy++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    p.set(bx + dx, by + dy, bz + dz);
                    BlockState s = MC.level.getBlockState(p);
                    if (this.filler(s)) {
                        double dsq = eye.distanceToSqr(Vec3.atCenterOf(p));
                        if (dsq <= reachSq && dsq < bestSq && this.fresh(p, now, delayMs) && this.exposed(p)) {
                            bestSq = dsq;
                            best = p.immutable();
                        }
                    }
                }
            }
        }

        return best;
    }

    private boolean fresh(BlockPos pos, long now, long delayMs) {
        Long last = this.recent.get(pos.asLong());
        return last == null || now - last > delayMs;
    }

    private boolean exposed(BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (!MC.level.getBlockState(pos.relative(d)).isSolidRender()) {
                return true;
            }
        }
        return false;
    }

    // START then immediate ABORT: triggers the server's de-obfuscation without breaking anything
    private void probe(BlockPos pos) {
        MC.gameMode.startDestroyBlock(pos, Direction.UP);
        MC.gameMode.stopDestroyBlock();
    }

    @Override
    public String info() {
        return String.valueOf(this.sent);
    }
}
