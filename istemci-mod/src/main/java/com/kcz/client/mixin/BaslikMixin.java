package com.kcz.client.mixin;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pencere başlığının başında hesap adı ("TRkcz · Minecraft 26.3"): launcher'dan iki oyun açıkken görev
 * çubuğunda hangisinin hangi hesap olduğu belli olsun. Tüm sürümlerde aynı (createTitle her sürümde var);
 * bulunamazsa oyun yine açılır (require = 0).
 */
@Mixin(Minecraft.class)
public abstract class BaslikMixin {
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true, require = 0)
	private void kcz$hesapAdi(CallbackInfoReturnable<String> cir) {
		try {
			var kullanici = ((Minecraft) (Object) this).getUser();
			String ad = kullanici == null ? null : kullanici.getName();
			String baslik = cir.getReturnValue();
			if (ad != null && !ad.isEmpty() && baslik != null) cir.setReturnValue(ad + " · " + baslik);
		} catch (Throwable ignored) {
			// Başlık süs: hiçbir durumda oyunu bozmasın
		}
	}
}
