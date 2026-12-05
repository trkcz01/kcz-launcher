package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import com.kcz.client.EscKamera;

/** Esc kamerası açıkken kendi karakterinin kafası imleci takip eder (sadece çizim; gerçek bakış değişmez). 26.x */
@Mixin(LivingEntityRenderer.class)
public class BasTakipMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void kcz$basTakip(LivingEntity varlik, LivingEntityRenderState durum, float kismi, CallbackInfo ci) {
		if (EscKamera.basTakip(varlik)) {
			durum.yRot = EscKamera.basYaw();
			durum.xRot = EscKamera.basPitch();
		}
	}
}
