package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Camera;

import com.kcz.client.EscKamera;

/** Esc'ye basınca kamera karakterin etrafına çıkar (EscKamera hesaplar). Eski sürümler: Camera.setup. */
@Mixin(Camera.class)
public abstract class EscKameraMixin {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "setup", at = @At("RETURN"))
	private void kcz$escKamera(CallbackInfo ci, @Local(argsOnly = true) float kismi) {
		Camera k = (Camera) (Object) this;
		double[] p = EscKamera.hesapla(k.getPosition(), k.getYRot(), k.getXRot(), kismi);
		if (p != null) {
			setPosition(p[0], p[1], p[2]);
			setRotation((float) p[3], (float) p[4]);
			detached = true;
		}
	}
}