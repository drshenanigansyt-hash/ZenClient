package fr.allan.zenclient.mixin;

import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The hashed seed the server sent when you joined (BiomeManager.obfuscateSeed), used by Seed Predictor's Check seed. */
@Mixin(BiomeManager.class)
public interface BiomeManagerAccessor {
    @Accessor("biomeZoomSeed")
    long zenclient$zoomSeed();
}
