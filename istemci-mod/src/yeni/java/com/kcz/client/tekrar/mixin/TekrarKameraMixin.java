package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.kcz.client.tekrar.Kamera;

import net.minecraft.client.Camera;

/** Tekrarda "etrafında" ve "sinematik" kamera: her karede yumuşakça hesaplanan konum ve bakış */
@Mixin(Camera.class)
public abstract class TekrarKameraMixin {
	@Shadow
	protected abstract void setPosition(double x, double y, double z);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void kcz$tekrarKamera(float kismi, CallbackInfo ci) {
		double[] k = Kamera.kare(kismi);
		if (k != null) {
			setPosition(k[0], k[1], k[2]);
			setRotation((float) k[3], (float) k[4]);
		}
	}
}