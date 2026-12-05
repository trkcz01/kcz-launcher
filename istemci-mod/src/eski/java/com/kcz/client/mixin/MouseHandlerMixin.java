package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import com.kcz.client.CarkEkrani;
import com.kcz.client.EscKamera;
import com.kcz.client.KczClient;

/** Zoom yaparken: tekerlek yakınlaştırır/uzaklaştırır (eşya çubuğu kaymaz), fare hassasiyeti zooma göre azalır. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;

	@Shadow
	private double accumulatedDY;

	/** Komut çarkı açıkken fare kamerayı çevirmez, çarkta yön seçer (yürümek serbest) */
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void kcz$carkFare(CallbackInfo ci) {
		if (CarkEkrani.acikMi()) {
			CarkEkrani.fare(accumulatedDX, accumulatedDY);
			accumulatedDX = 0;
			accumulatedDY = 0;
			ci.cancel();
		}
	}

	/** Komut çarkı açıkken sol tık seçer, sağ tık düzenler (saldırma/koyma olmaz) */
	@Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
	private void kcz$carkTik(long pencere, int tus, int eylem, int degistirici, CallbackInfo ci) {
		if (pencere != Minecraft.getInstance().getWindow().getWindow()) return;
		if (CarkEkrani.acikMi() && CarkEkrani.tikla(tus, eylem)) {
			ci.cancel();
		}
	}

	/** Esc kamerası: boş yeri sürükle = çevir (haritada kaydır), sağ tık = haritadan karaktere dön */
	@Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
	private void kcz$escFare(long pencere, int tus, int eylem, int degistirici, CallbackInfo ci) {
		if (pencere != Minecraft.getInstance().getWindow().getWindow()) return;
		if (EscKamera.fareTusu(tus, eylem)) ci.cancel();
	}

	/** Esc kamerası: tekerlek = yakın / uzak / harita */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void kcz$escTekerlek(long pencere, double yatay, double dikey, CallbackInfo ci) {
		if (pencere != Minecraft.getInstance().getWindow().getWindow()) return;
		if (EscKamera.tekerlek(dikey)) ci.cancel();
	}

	/** Oyunda (ekran kapalıyken) tekerlek: çark açıkken hiçbir şey, zoomdayken yakınlaştırma */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void kcz$tekerlekZoom(long pencere, double yatay, double dikey, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (pencere != mc.getWindow().getWindow() || mc.screen != null || mc.player == null) return;
		if (CarkEkrani.acikMi()) {
			ci.cancel();
			return;
		}
		int adim = (int) Math.signum(dikey) + (int) Math.signum(yatay);
		if (adim != 0 && KczClient.zoomdaMi()) {
			KczClient.tekerlek(adim);
			ci.cancel();
		}
	}

	@ModifyExpressionValue(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0))
	private Object kcz$hassasiyet(Object deger) {
		if (deger instanceof Double d && KczClient.zoomdaMi()) {
			return d / KczClient.fareBoleni();
		}
		return deger;
	}
}