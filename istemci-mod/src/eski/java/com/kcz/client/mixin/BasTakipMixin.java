package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

import com.kcz.client.EscKamera;

/** Esc kamerası açıkken kendi karakterinin kafası imleci takip eder (sadece çizim; gerçek bakış değişmez). Eski sürümler */
@Mixin(HumanoidModel.class)
public class BasTakipMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	private void kcz$basTakip(LivingEntity varlik, float a, float b, float c, float d, float e, CallbackInfo ci) {
		if (EscKamera.basTakip(varlik)) {
			HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
			m.head.yRot = EscKamera.basYaw() * ((float) Math.PI / 180f);
			m.head.xRot = EscKamera.basPitch() * ((float) Math.PI / 180f);
			m.hat.copyFrom(m.head);
		}
	}
}
