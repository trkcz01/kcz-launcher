package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.renderer.LevelRenderer;

import com.kcz.client.Performans;

/** Düşük sistem: yağmur ve kar daha küçük bir alanda çizilir (oyunun "hızlı" grafik yarıçapı). */
@Mixin(LevelRenderer.class)
public class YagisMixin {
	@ModifyExpressionValue(method = "renderSnowAndRain", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Minecraft;useFancyGraphics()Z"))
	private boolean kcz$yagisAzalt(boolean guzel) {
		return guzel && !Performans.yagisAzalt;
	}
}