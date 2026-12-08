package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.kcz.client.tekrar.Tekrar;

import net.minecraft.client.Minecraft;

/** Tekrar izlerken Esc: oyunun duraklatma menüsü yerine tekrar menüsü */
@Mixin(Minecraft.class)
public abstract class TekrarDuraklatMixin {
	@Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
	private void kcz$tekrarMenusu(boolean sessiz, CallbackInfo ci) {
		if (Tekrar.menuAc()) ci.cancel();
	}
}