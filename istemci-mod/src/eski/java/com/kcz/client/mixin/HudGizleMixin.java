package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.Gui;

import com.kcz.client.EscKamera;

/** Esc kamerası dışarıdayken HUD (can, hotbar, KCZ göstergeleri) gizlenir. */
@Mixin(Gui.class)
public class HudGizleMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void kcz$escteHudYok(CallbackInfo ci) {
		if (EscKamera.disarida()) ci.cancel();
	}
}