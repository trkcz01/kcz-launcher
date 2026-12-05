package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.renderer.LevelRenderer;

import com.kcz.client.Performans;

/** Düşük sistem: yıldızlar ve gün doğumu/batımı renkleri çizilmez. Güneş ve ay kalır. */
@Mixin(LevelRenderer.class)
public class GokyuzuMixin {
	@ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
	private float kcz$yildizYok(float parlaklik) {
		return Performans.gokyuzuSade ? 0f : parlaklik;
	}

	@ModifyExpressionValue(method = "renderSky", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"))
	private float[] kcz$gunBatimiYok(float[] renk) {
		return Performans.gokyuzuSade ? null : renk;
	}
}