package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;

import com.kcz.client.Olcum;

/** Her karenin başı: performans ölçümü */
@Mixin(GameRenderer.class)
public class KareOlcumMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void kcz$kare(CallbackInfo ci) {
		Olcum.kare();
	}
}