package fr.allan.zenclient.mixin;

import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Seed Predictor samples an ore's height range itself (the game's own HeightProvider, so the numbers match). */
@Mixin(HeightRangePlacement.class)
public interface HeightRangePlacementAccessor {
    @Accessor("height")
    HeightProvider zenclient$height();
}
