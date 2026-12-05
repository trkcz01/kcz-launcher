package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

import com.kcz.client.EscKamera;

/** Esc kamerası açıkken Esc menüsünün karartması/bulanıklığı çizilmez: karakter net görünür. */
@Mixin(Screen.class)
public class EscArkaplanMixin {
	@Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
	private void kcz$karartmaYok(CallbackInfo ci) {
		if ((Object) this instanceof PauseScreen && EscKamera.arkaplanYok()) ci.cancel();
	}
}