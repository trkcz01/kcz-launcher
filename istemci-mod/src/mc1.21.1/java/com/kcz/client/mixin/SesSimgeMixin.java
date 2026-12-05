package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.network.chat.Component;

import com.kcz.client.Ses;
import com.kcz.client.surum.Uyum;

/** İsim etiketinin önüne sesli sohbet simgesi (1.21.1): kapalı, konuşuyor, susturdun, sadece arkadaşlar. */
@Mixin(PlayerRenderer.class)
public class SesSimgeMixin {
	@ModifyVariable(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
			at = @At("HEAD"), argsOnly = true)
	private Component kcz$sesSimgesi(Component isim, @Local(argsOnly = true) AbstractClientPlayer p) {
		return Ses.isimeEkle(isim, p.getUUID(), Uyum.profilAdi(p.getGameProfile()));
	}
}
