package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;

import com.kcz.client.EscKamera;

/**
 * Esc kamerası: oyun kamerayı göze yerleştirdikten sonra, Esc menüsü açıksa karakterin önüne alır.
 * detached = true olunca karakter de çizilir (F5'teki gibi). Oyuncunun bakışına dokunulmaz.
 */
@Mixin(Camera.class)
public abstract class EscKameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void kcz$escKamera(float kismi, CallbackInfo ci) {
		Camera k = (Camera) (Object) this;
		double[] p = EscKamera.hesapla(k.position(), k.yRot(), k.xRot(), kismi);
		if (p != null) {
			setPosition(p[0], p[1], p[2]);
			setRotation((float) p[3], (float) p[4]);
			detached = true;
		}
	}
}
