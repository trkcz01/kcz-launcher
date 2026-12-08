package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.biome.BiomeManager;

/** Biyom geçişlerinin tohumu (giriş paketinde gider; yanlışsa çimen renkleri biraz kayar) */
@Mixin(BiomeManager.class)
public interface BiyomErisim {
	@Accessor("biomeZoomSeed")
	long kcz$tohum();
}