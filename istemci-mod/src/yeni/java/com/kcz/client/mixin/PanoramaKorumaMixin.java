package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Panorama;

/**
 * Bir mod ilk yükleme bitmeden kaynakları yeniden yükletirse yükleme ekranı arkadaki panoramayı dokusu hazır olmadan
 * çizer ve oyun "Texture view does not exist" ile çöker. Doku yüklenene kadar panorama çizilmez.
 * Küp dokusu da aynı adımda yüklendiği için kaplamaya bakmak yeter.
 */
@Mixin(Panorama.class)
public class PanoramaKorumaMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void kcz$dokuHazirDegil(GuiGraphicsExtractor g, int genislik, int yukseklik, CallbackInfo ci) {
		try {
			Minecraft.getInstance().getTextureManager().getTexture(Panorama.PANORAMA_OVERLAY).getTextureView();
		} catch (IllegalStateException e) {
			ci.cancel();
		}
	}
}
