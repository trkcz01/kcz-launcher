package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;

import com.kcz.client.EskiEfekt;

/** Güçlü sistem ekran efektleri (1.20.1): dünya çizildikten hemen sonra, arayüzden önce */
@Mixin(GameRenderer.class)
public class PostEfektMixin {
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V", shift = At.Shift.AFTER))
	private void kcz$efektler(CallbackInfo ci) {
		EskiEfekt.uygula();
	}
}
