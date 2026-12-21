package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

import com.kcz.client.Danslar;
import com.kcz.client.Poz;

/**
 * Esc'de karakter pozu: kol, bacak ve kafa açıları (sadece kendi karakterin). 26.x
 * Oyuncu modeli, zırh ve pelerin modelleri aynı durumla kurulduğu için hepsi pozu birlikte alır.
 */
@Mixin(HumanoidModel.class)
public class PozMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void kcz$poz(HumanoidRenderState durum, CallbackInfo ci) {
		if (durum instanceof AvatarRenderState a && Poz.bizim(a.id)) {
			HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
			Poz.uygula(m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
		} else if (durum instanceof AvatarRenderState a && Danslar.var(a.id)) {
			HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
			Danslar.uygula(a.id, m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
		}
	}
}
