package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

import com.kcz.client.EscKamera;
import com.kcz.client.Danslar;
import com.kcz.client.Poz;

/**
 * Esc kamerası açıkken kendi karakterinin kafası imleci takip eder ve pozu verir (açılışta el sallama, uzun beklemede oturma/dans).
 * Sadece çizim; gerçek bakış değişmez. Eski sürümler (zırh bu açıları oyuncu modelinden kopyalar).
 */
@Mixin(HumanoidModel.class)
public class BasTakipMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
	private void kcz$pozTemizle(LivingEntity varlik, float a, float b, float c, float d, float e, CallbackInfo ci) {
		if (Poz.temizle(this)) {
			HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
			m.head.resetPose();
			m.hat.resetPose();
			m.body.resetPose();
			m.rightArm.resetPose();
			m.leftArm.resetPose();
			m.rightLeg.resetPose();
			m.leftLeg.resetPose();
		}
	}

	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	private void kcz$basTakip(LivingEntity varlik, float a, float b, float c, float d, float e, CallbackInfo ci) {
		HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
		if (EscKamera.basTakip(varlik)) {
			m.head.yRot = EscKamera.basYaw() * ((float) Math.PI / 180f);
			m.head.xRot = EscKamera.basPitch() * ((float) Math.PI / 180f);
			m.hat.copyFrom(m.head);
		}
		if (Poz.bizim(varlik)) {
			Poz.uygula(m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
			m.hat.copyFrom(m.head);
			Poz.kirlendi(this);
		} else if (Danslar.var(varlik.getId())) {
			Danslar.uygula(varlik.getId(), m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
			m.hat.copyFrom(m.head);
			Poz.kirlendi(this);
		}
	}
}
