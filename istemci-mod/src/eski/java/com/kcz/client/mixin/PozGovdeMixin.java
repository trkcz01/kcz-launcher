package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

import com.kcz.client.Danslar;
import com.kcz.client.Poz;

/** Esc'de karakter pozu: oturunca alçalma, dansta zıplama ve dönme (tüm katmanlar birlikte). Eski sürümler */
@Mixin(LivingEntityRenderer.class)
public class PozGovdeMixin {
	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
	private void kcz$pozGovde(LivingEntity varlik, float yaw, float kismi, PoseStack ps, MultiBufferSource kaynak, int isik, CallbackInfo ci) {
		if (Poz.bizim(varlik)) Poz.govde(ps);
		else if (Danslar.var(varlik.getId())) Danslar.govde(varlik.getId(), ps);
	}
}
