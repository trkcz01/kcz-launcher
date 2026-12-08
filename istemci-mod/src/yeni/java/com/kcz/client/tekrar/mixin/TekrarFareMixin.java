package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.kcz.client.tekrar.Kamera;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

/** Tekrarda kamera başkasındayken fare, kameranın açısını çevirir (görünmez kamera dönmez) */
@Mixin(Entity.class)
public abstract class TekrarFareMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void kcz$tekrarFare(double xo, double yo, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer && Kamera.fare(xo, yo)) ci.cancel();
	}
}