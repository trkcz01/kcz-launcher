package com.kcz.client.surum;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.minecraft.UserApiService;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.network.chat.Component;

import com.kcz.client.KczClient;
import com.kcz.client.mixin.MinecraftHesapErisim;

/**
 * Oyun içinde hesap değiştirmenin sürüme bağlı kısmı: Minecraft'ın hesaba bağlı nesnelerini yeni hesapla
 * yeniden kurar (oyunun açılışta yaptığı gibi). 1.21.1 katmanı.
 */
public final class HesapKatmani {
	private HesapKatmani() {
	}

	public static final class Hazir {
		final User kullanici;
		final UserApiService api;

		Hazir(User kullanici, UserApiService api) {
			this.kullanici = kullanici;
			this.api = api;
		}
	}

	public static Executor havuz() {
		return Util.nonCriticalIoPool();
	}

	/** Ağ işi yapabilir: ana thread dışında çağrılır. */
	public static Hazir hazirla(Minecraft mc, String ad, UUID uuid, String erisim, boolean cevrimdisi) {
		User yeni = new User(ad, uuid, erisim, Optional.empty(), Optional.empty(), User.Type.MSA);
		UserApiService api = cevrimdisi ? UserApiService.OFFLINE
				: ((MinecraftHesapErisim) mc).kcz$kimlikServisi().createUserApiService(erisim);
		return new Hazir(yeni, api);
	}

	public static void dunyadanCik(Minecraft mc, Component sebep) {
		if (mc.level != null) mc.level.disconnect();
		mc.disconnect();
	}

	public static void baglan(Minecraft mc, ServerData sunucu) {
		ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(sunucu.ip), sunucu, false, null);
	}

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
		e.kcz$profilYaz(CompletableFuture.supplyAsync(() -> e.kcz$oturumServisi().fetchProfile(id, true), Util.nonCriticalIoPool()));
		e.kcz$sosyalYaz(new PlayerSocialManager(mc, api));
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
