package fr.allan.zenclient.module.duel;

import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class LevelArena implements CrystalBrain.Arena {
    private ServerLevel level;
    private Fighter meFighter;
    private Entity meEntity;
    private Fighter foeFighter;
    private Entity foeEntity;
    private final MutableBlockPos pos = new MutableBlockPos();

    public void set(ServerLevel level, Fighter me, Entity meEntity, Fighter foe, Entity foeEntity) {
        this.level = level;
        this.meFighter = me;
        this.meEntity = meEntity;
        this.foeFighter = foe;
        this.foeEntity = foeEntity;
    }

    @Override
    public int base(int x, int z, int nearY) {
        for (int y = nearY + 1; y >= nearY - 3; y--) {
            this.pos.set(x, y, z);
            BlockState state = this.level.getBlockState(this.pos);
            if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) {
                this.pos.set(x, y + 1, z);
                return this.level.isEmptyBlock(this.pos) ? y : Integer.MIN_VALUE;
            }
        }

        return Integer.MIN_VALUE;
    }

    @Override
    public float seen(double cx, double cy, double cz, Fighter f) {
        Entity e = f == this.meFighter ? this.meEntity : (f == this.foeFighter ? this.foeEntity : null);
        return e == null ? 1.0F : ServerExplosion.getSeenPercent(new Vec3(cx, cy, cz), e);
    }

    @Override
    public boolean inside(double x, double z) {
        return Math.abs(x) <= 9.5 && Math.abs(z) <= 9.5;
    }

    @Override
    public int difficulty() {
        return this.level.getDifficulty().getId();
    }
}
