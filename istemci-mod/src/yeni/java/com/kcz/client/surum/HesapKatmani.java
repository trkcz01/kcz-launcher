package com.kcz.client.surum;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import com.kcz.client.KczClient;
import com.kcz.client.hesap.SurumServisi;
import com.kcz.client.mixin.MinecraftHesapErisim;

/**
 * Oyun içinde hesap değiştirmenin sürüme bağlı kısmı: Minecraft'ın hesaba bağlı nesnelerini (kullanıcı,
 * servisler, sohbet imza anahtarları, raporlama, telemetri, arkadaş listesi) yeni hesapla yeniden kurar.
 * 26.x katmanı (servisler: src/mc26.x SurumServisi).
 */
public final class HesapKatmani {
	private HesapKatmani() {
	}

	/** Arka planda hazırlanan yeni hesap */
	public static final class Hazir {
		final User kullanici;
		final SurumServisi servis;
		final UserApiService api;

		Hazir(User kullanici, SurumServisi servis, UserApiService api) {
			this.kullanici = kullanici;
			this.servis = servis;
			this.api = api;
		}
	}

	/** Ağ işleri için iş havuzu */
	public static Executor havuz() {
		return Util.nonCriticalIoPool();
	}

	/** Ağ işi yapabilir: ana thread dışında çağrılır. */
	public static Hazir hazirla(Minecraft mc, String ad, UUID uuid, String erisim, boolean cevrimdisi) {
		User yeni = new User(ad, uuid, erisim, Optional.empty(), Optional.empty());
		SurumServisi s = new SurumServisi((MinecraftHesapErisim) mc, yeni, cevrimdisi);
		return new Hazir(yeni, s, s.kullaniciApi());
	}

	/**
	 * Dünyadan/sunucudan çık (hesap değişmeden önce). Sunucudaysa doku paketi kaldırılmaz: hesap değişince aynı
	 * sunucuya dönülür, sunucu aynı paketi gönderirse yeniden yüklenmez (PaketKoruma).
	 */
	public static void dunyadanCik(Minecraft mc, Component sebep) {
		if (!mc.isLocalServer() && mc.getCurrentServer() != null && PaketKoruma.tut(mc)) {
			if (mc.level != null) {
				mc.level.disconnect(sebep);
			}
			mc.disconnect(new ProgressScreen(true), true);
			Uyum.ekranAc(new JoinMultiplayerScreen(new TitleScreen()));
			return;
		}
		mc.disconnectFromWorld(sebep);
	}

	/** Hesap değiştikten sonra aynı sunucuya yeniden bağlan */
	public static void baglan(Minecraft mc, ServerData sunucu) {
		ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(sunucu.ip), sunucu, false, null);
	}

	/** Minecraft'ın hesaba bağlı nesnelerini, oyunun açılışta kurduğu şekilde yeniden kurar (ana thread). */
	public static void uygula(Minecraft mc, Hazir h) {
		MinecraftHesapErisim e = (MinecraftHesapErisim) mc;
		User yeni = h.kullanici;
		UserApiService api = h.api;
		e.kcz$kullaniciYaz(yeni);
		e.kcz$kullaniciApiYaz(api);
		e.kcz$ozelliklerYaz(CompletableFuture.supplyAsync(() -> {
			try {
				return api.fetchProperties();
			} catch (AuthenticationException ex) {
				KczClient.LOG.error("Hesap özellikleri alınamadı", ex);
				return UserApiService.OFFLINE_PROPERTIES;
			}
		}, Util.nonCriticalIoPool()));
		UUID id = yeni.getProfileId();
		e.kcz$profilYaz(CompletableFuture.supplyAsync(() -> mc.services().sessionService().fetchProfile(id, true), Util.nonCriticalIoPool()));
		h.servis.sosyalKur(mc, e, api);
		try {
			mc.getTelemetryManager().close();
		} catch (Exception ignored) {
		}
		e.kcz$telemetriYaz(new ClientTelemetryManager(mc, api, yeni));
		// Sohbet imza anahtarları yeni hesabın olmalı, yoksa sunucu sohbette atar
		e.kcz$anahtarlarYaz(ProfileKeyPairManager.create(api, yeni, mc.gameDirectory.toPath()));
		e.kcz$raporlamaYaz(ReportingContext.create(ReportEnvironment.local(), api));
		KczClient.LOG.info("Oyundaki hesap değiştirildi: {}", yeni.getName());
	}
}
