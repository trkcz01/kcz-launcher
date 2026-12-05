package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.Hud;

import com.kcz.client.EscKamera;

/** Esc kamerası dışarıdayken HUD (can, hotbar, KCZ göstergeleri) gizlenir. */
@Mixin(Hud.class)
public class HudGizleMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void kcz$escteHudYok(CallbackInfo ci) {
		if (EscKamera.disarida()) ci.cancel();
	}
}
