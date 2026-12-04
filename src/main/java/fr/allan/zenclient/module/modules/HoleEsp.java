package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.PosScanner;
import fr.allan.zenclient.module.scan.BlockView;
import fr.allan.zenclient.module.scan.HoleScan;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class HoleEsp extends EspModule {
    private static final long BUDGET_NANOS = 1500000L;
    private static final int RESCAN_TICKS = 10;
    private static final int MAX_RESULTS = 500;
    private final Setting.Number range = this.add(new Setting.Number("Range", "How far to look for holes (blocks)", 8.0, 2.0, 24.0));
    private final Setting.Number vertical = this.add(new Setting.Number("Vertical range", "How far up and down to look (blocks)", 4.0, 1.0, 12.0));
    private final Setting.Bool doubles = this.add(new Setting.Bool("Double holes", "Also show holes that are two blocks wide", true));
    private final Setting.Bool weak = this.add(
        new Setting.Bool("Weak holes", "Also show holes made of ordinary blocks (stone, netherrack...), not only obsidian and bedrock", false)
    );
    private final Setting.Bool flat = this.add(new Setting.Bool("Flat boxes", "Draw a flat rectangle on the floor instead of a full block", true));
    private final Setting.Color bedrockColor = this.add(new Setting.Color("Bedrock colour", "Holes made only of bedrock", -10682448));
    private final Setting.Color obsidianColor = this.add(new Setting.Color("Obsidian colour", "Holes with obsidian or other resistant blocks", -26052));
    private final Setting.Color weakColor = this.add(new Setting.Color("Weak colour", "Holes made of ordinary blocks", -1));
    private final Setting.Action report = this.add(
        new Setting.Action("Scan report", "Print in chat what the next scan saw (also done when you switch the module on)", () -> this.reportPending = true)
    );
    private List<EspModule.Target> found = new ArrayList<>();
    private HoleEsp.Job job;
    private int timer = 10;
    private boolean reportPending;

    public HoleEsp() {
        super("Hole ESP", "Highlights bedrock and obsidian holes around you.");
    }

    @Override
    public void onEnable() {
        this.reportPending = true;
        this.timer = 10;
    }

    @Override
    public void onReload() {
        this.found = new ArrayList<>();
        this.job = null;
        this.timer = 10;
    }

    @Override
    public void onDisable() {
        this.found = new ArrayList<>();
        this.job = null;
    }

    @Override
    public String info() {
        return String.valueOf(this.found.size());
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            if (this.job == null) {
                if (++this.timer < 10) {
                    return;
                }

                this.timer = 0;
                this.job = new HoleEsp.Job();
            }

            if (this.job.scanner.step(System.nanoTime() + 1500000L, this.job::visit)) {
                this.found = this.job.results;
                if (this.reportPending) {
                    this.reportPending = false;
                    this.say(this.job.summary());
                }

                this.job = null;
            }
        } else {
            this.job = null;
        }
    }

    private void say(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Hole ESP] " + text), false);
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        double reach = (Double)this.range.get() + 4.0;
        double maxSq = reach * reach;

        for (EspModule.Target t : this.found) {
            if (t.box().distanceToSqr(cameraPos) <= maxSq) {
                out.add(t);
            }
        }
    }

    private final class Job {
        final PosScanner scanner;
        final List<EspModule.Target> results = new ArrayList<>();
        final HoleScan.Stats stats = new HoleScan.Stats();
        private final BlockView view;
        private final boolean wantDoubles = (Boolean)HoleEsp.this.doubles.get();
        private final boolean wantWeak = (Boolean)HoleEsp.this.weak.get();
        private final double boxHeight = (Boolean)HoleEsp.this.flat.get() ? 0.03 : 1.0;
        private final int bedrockColour = (Integer)HoleEsp.this.bedrockColor.get();
        private final int obsidianColour = (Integer)HoleEsp.this.obsidianColor.get();
        private final int weakColour = (Integer)HoleEsp.this.weakColor.get();
        private final int radius = (int)((Double)HoleEsp.this.range.get()).doubleValue();
        private final int up = (int)((Double)HoleEsp.this.vertical.get()).doubleValue();
        private int bedrockCount;
        private int obsidianCount;
        private int weakCount;

        Job() {
            ClientLevel level = HoleEsp.MC.level;
            this.view = new BlockView(level);
            this.scanner = new PosScanner(HoleEsp.MC.player.blockPosition(), this.radius, this.up, level.getMinY(), level.getMaxY());
        }

        void visit(MutableBlockPos p) {
            if (this.results.size() < 500) {
                HoleScan.Hole hole = HoleScan.check(this.view, p.getX(), p.getY(), p.getZ(), this.wantDoubles, this.wantWeak, this.stats);
                if (hole != null) {
                    AABB box = new AABB(hole.minX(), hole.y(), hole.minZ(), hole.maxX(), hole.y() + this.boxHeight, hole.maxZ());
                    String label;
                    int colour;
                    switch (hole.kind()) {
                        case BEDROCK:
                            label = Lang.t("Bedrock hole");
                            colour = this.bedrockColour;
                            this.bedrockCount++;
                            break;
                        case OBSIDIAN:
                            label = Lang.t("Obsidian hole");
                            colour = this.obsidianColour;
                            this.obsidianCount++;
                            break;
                        default:
                            label = Lang.t("Weak hole");
                            colour = this.weakColour;
                            this.weakCount++;
                    }

                    this.results
                        .add(
                            new EspModule.Target(
                                box, colour, new BlockPos(hole.minX(), hole.y(), hole.minZ()), label + (hole.isDouble() ? Lang.t(" (double)") : "")
                            )
                        );
                }
            }
        }

        String summary() {
            String text = Lang.f(
                "scanned %d positions (%d blocks around you, %d up/down): %d usable floors, %d with room to stand, %d walled in on 3 sides, %d on all 4. Showing %d holes (%d bedrock, %d obsidian, %d weak).",
                this.stats.positions,
                this.radius,
                this.up,
                this.stats.floors,
                this.stats.standing,
                this.stats.nearly,
                this.stats.enclosed,
                this.results.size(),
                this.bedrockCount,
                this.obsidianCount,
                this.weakCount
            );
            if (this.results.isEmpty()) {
                text = text
                    + Lang.t(
                        this.wantWeak
                            ? " Nothing nearby is walled in on all sides."
                            : " A hole needs a floor and walls of obsidian or bedrock; turn on Weak holes to include ordinary blocks."
                    );
            }

            return text;
        }
    }
}
