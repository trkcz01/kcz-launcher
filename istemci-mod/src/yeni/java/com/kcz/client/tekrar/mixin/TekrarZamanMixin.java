package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.kcz.client.tekrar.TekrarVideo;

import net.minecraft.client.DeltaTracker;

/**
 * Tekrarı videoya çevirirken (TekrarVideo) oyunun saati: her kare tam 1/FPS saniye ilerler, bilgisayar ne kadar
 * yavaş olursa olsun video takılmaz. Video yokken saate dokunulmaz.
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class TekrarZamanMixin {
	@ModifyVariable(method = "advanceGameTime", at = @At("HEAD"), argsOnly = true)
	private long kcz$oyunZamani(long ms) {
		return TekrarVideo.saat(this, ms, true);
	}

	@ModifyVariable(method = "advanceRealTime", at = @At("HEAD"), argsOnly = true)
	private long kcz$gercekZaman(long ms) {
		return TekrarVideo.saat(this, ms, false);
	}
}
