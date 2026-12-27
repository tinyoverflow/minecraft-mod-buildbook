package me.tinyoverflow.buildbook.mixin;

import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The only thing that differs between two worlds of the same dimension. */
@Mixin(BiomeManager.class)
public interface BiomeManagerAccessor {
    @Accessor
    long getBiomeZoomSeed();
}
