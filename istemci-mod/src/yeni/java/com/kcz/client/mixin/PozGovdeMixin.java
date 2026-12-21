package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.kcz.client.Danslar;
import com.kcz.client.Poz;

/** Esc'de karakter pozu: oturunca alçalma, dansta zıplama ve dönme (tüm katmanlar birlikte). 26.x */
@Mixin(LivingEntityRenderer.class)
public class PozGovdeMixin {
	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
	private void kcz$pozGovde(LivingEntityRenderState durum, PoseStack ps, SubmitNodeCollector toplayici, CameraRenderState kamera, CallbackInfo ci) {
		if (durum instanceof AvatarRenderState a && Poz.bizim(a.id)) Poz.govde(ps);
		else if (durum instanceof AvatarRenderState a && Danslar.var(a.id)) Danslar.govde(a.id, ps);
	}
}
