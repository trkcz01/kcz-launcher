package com.kcz.client.mixin;

import java.net.URL;
import java.util.UUID;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.google.common.hash.HashCode;
import com.kcz.client.surum.PaketKoruma;

import net.minecraft.client.resources.server.PackLoadFeedback;
import net.minecraft.client.resources.server.ServerPackManager;

/**
 * Hesap geçişinden sonra sunucu, elde tutulan paketin aynısını (aynı kimlik + aynı SHA-1) gönderirse oyun normalde
 * eskisini atıp aynısını yeniden yükler. Burada eldeki paket kullanılır ve sunucuya "yüklendi" denir.
 * Paket değişmişse, kabul edilmemişse ya da hesap geçişi yoksa oyun her zamanki gibi yükler.
 */
@Mixin(ServerPackManager.class)
public abstract class SunucuPaketiMixin {
	@Shadow
	@Final
	private PackLoadFeedback packLoadFeedback;

	@Shadow
	private ServerPackManager.PackPromptStatus packPromptStatus;

	@Inject(method = "pushPack", at = @At("HEAD"), cancellable = true)
	private void kcz$ayniPaket(UUID id, URL url, HashCode sha1, CallbackInfo ci) {
		boolean izinli = this.packPromptStatus == ServerPackManager.PackPromptStatus.ALLOWED;
		if (PaketKoruma.ayniPaket(((PaketYoneticisiErisim) (Object) this).kcz$paketler(), id, sha1, izinli)) {
			// Sunucu paketin yüklendiğini bekler (zorunlu pakette cevap gelmezse içeri almaz)
			this.packLoadFeedback.reportUpdate(id, PackLoadFeedback.Update.ACCEPTED);
			this.packLoadFeedback.reportUpdate(id, PackLoadFeedback.Update.DOWNLOADED);
			this.packLoadFeedback.reportFinalResult(id, PackLoadFeedback.FinalResult.APPLIED);
			ci.cancel();
		}
	}
}
