package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;

import com.kcz.client.Ses;

/** İsim etiketinin önüne sesli sohbet simgesi: sesli sohbeti kapalı, konuşuyor, susturdun, sadece arkadaşlar. */
@Mixin(AvatarRenderer.class)
public class SesSimgeMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
			at = @At("TAIL"))
	private void kcz$sesSimgesi(Avatar varlik, AvatarRenderState durum, float t, CallbackInfo ci) {
		if (durum.nameTag == null || !(varlik instanceof Player || Ses.testSimge)) return;
		durum.nameTag = Ses.isimeEkle(durum.nameTag, varlik.getUUID(), varlik.getName().getString());
	}
}
