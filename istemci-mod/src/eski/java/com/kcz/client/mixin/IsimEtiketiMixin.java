package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;

import com.kcz.client.Performans;

/** Düşük sistem: uzaktaki isim etiketleri çizilmez. */
@Mixin(EntityRenderer.class)
public class IsimEtiketiMixin {
	@Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true)
	private void kcz$uzakIsim(CallbackInfo ci, @Local(argsOnly = true) Entity e) {
		if (!Performans.isimGizle) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && e.distanceToSqr(mc.player) > Performans.ISIM_MESAFE * Performans.ISIM_MESAFE) ci.cancel();
	}
}