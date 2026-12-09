package com.kcz.client.tekrar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import com.kcz.client.Arkadaslar;
import com.kcz.client.Ayar;
import com.kcz.client.Dil;
import com.kcz.client.KczClient;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Uyum;
import com.kcz.client.tekrar.mixin.OrtakDinleyiciErisim;
import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

/**
 * KCZ Tekrar (3D tekrar, "replay"). Sadece launcher'daki "Oyun kaydı" açıkken yüklenir
 * (TekrarEklentisi); kapalıyken bu sınıfların hiçbiri yüklenmez.
 *
 * F7: kaydı başlat / bitir. Ayarlardan "Sürekli kayıt" açıksa son X dakika hep tutulur, F8 (klip) ile birlikte
 * kaydedilir. İzlerken: K durdur, ←/→ 5 sn, ↑/↓ hız, sol tık birini seç, 1-5 kamera, Esc menü.
 */
public final class Tekrar {
	private Tekrar() {
	}

	public static KeyMapping KAYIT, DURAKLAT, GERI, ILERI, HIZLAN, YAVASLA, YOL_NOKTA, YOL_OYNAT;
	private static boolean halkaBekliyor, otoBekliyor;
	private static String bildirim;
	private static long bildirimZamani;

	public static String t(String s) {
		return Dil.t(s);
	}

	public static Ayar ayar() {
		return Ayar.get();
	}

	/** Kayıt biçimi: "otomatik" / "elle" / "halka" */
	public static String mod() {
		String m = ayar().tekrarMod;
		if ("otomatik".equals(m) || "elle".equals(m) || "halka".equals(m)) return m;
		return ayar().tekrarHalka ? "halka" : "otomatik";
	}

	/** Kayıt biçimini değiştir ve hemen uygula (dünyadaysan) */
	public static void modAyarla(String m) {
		String eski = mod();
		Ayar a = ayar();
		a.tekrarMod = m;
		a.tekrarHalka = "halka".equals(m);
		Ayar.kaydet();
		if (m.equals(eski)) return;
		Minecraft mc = Minecraft.getInstance();
		boolean dunyada = mc.player != null && mc.level != null && Oynatici.aktif() == null;
		if (!"halka".equals(m)) Kaydedici.halkaBitir();
		if ("otomatik".equals(eski) && Kaydedici.otomatikte()) {
			Path p = Kaydedici.elleBitir(() -> mc.execute(() -> bildir(t("Otomatik kayıt kaydedildi") + " · " + t("F9 > Tekrarlar"))));
			if (p == null) bildir(t("Otomatik kayıt durdu"));
		}
		if (!dunyada) return;
		if ("halka".equals(m) && !Kaydedici.halkada()) {
			String h = Kaydedici.halkaBaslat(mc);
			if (h != null) bildir(t(h));
		} else if ("otomatik".equals(m) && !Kaydedici.kayitta()) {
			String h = Kaydedici.elleBaslat(mc, true);
			if (h != null) bildir(t(h));
		}
	}

	public static void baslat() {
		KAYIT = Uyum.tus("key.kcz-client.tekrar", InputConstants.KEY_F7);
		DURAKLAT = Uyum.tus("key.kcz-client.tekrarDuraklat", InputConstants.KEY_K);
		GERI = Uyum.tus("key.kcz-client.tekrarGeri", InputConstants.KEY_LEFT);
		ILERI = Uyum.tus("key.kcz-client.tekrarIleri", InputConstants.KEY_RIGHT);
		HIZLAN = Uyum.tus("key.kcz-client.tekrarHizlan", InputConstants.KEY_UP);
		YAVASLA = Uyum.tus("key.kcz-client.tekrarYavasla", InputConstants.KEY_DOWN);
		YOL_NOKTA = Uyum.tus("key.kcz-client.tekrarYolNokta", InputConstants.KEY_N);
		YOL_OYNAT = Uyum.tus("key.kcz-client.tekrarYolOynat", InputConstants.KEY_M);
		for (KeyMapping k : new KeyMapping[] { KAYIT, DURAKLAT, GERI, ILERI, HIZLAN, YAVASLA, YOL_NOKTA, YOL_OYNAT }) Uyum.tusKaydet(k);

		// Ayar aşaması: kayıtlar (registries) saklanır, kayıt ortadan başlarsa dosyanın başına yazılır
		ClientConfigurationConnectionEvents.INIT.register((l, mc) -> {
			Connection c = ((OrtakDinleyiciErisim) l).kcz$baglanti();
			if (!Oynatici.tekrarBaglantisi(c)) Kaydedici.ayarBasladi(c);
		});
		ClientConfigurationConnectionEvents.COMPLETE.register((l, mc) -> {
			Connection c = ((OrtakDinleyiciErisim) l).kcz$baglanti();
			if (!Oynatici.tekrarBaglantisi(c)) Kaydedici.ayarBitti(c);
		});
		ClientPlayConnectionEvents.JOIN.register((l, gonderen, mc) -> {
			if (Oynatici.tekrarBaglantisi(l.getConnection())) return;
			String m = mod();
			if ("halka".equals(m)) halkaBekliyor = true;
			else if ("otomatik".equals(m)) otoBekliyor = true;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((l, mc) -> {
			if (Oynatici.tekrarBaglantisi(l.getConnection())) return;
			halkaBekliyor = false;
			otoBekliyor = false;
			boolean oto = Kaydedici.otomatikte();
			Path p = Kaydedici.baglantiKoptu(null);
			if (p != null) bildir((oto ? t("Otomatik tekrar kaydedildi") : t("Tekrar kaydedildi")) + " · " + t("F9 > Tekrarlar"));
		});
		ClientTickEvents.START_CLIENT_TICK.register(mc -> guvenli("bas", () -> basTik(mc)));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> guvenli("son", () -> sonTik(mc)));
		Uyum.hudEkle("tekrar", g -> guvenli("hud", () -> Izleyici.ciz(g)));
		ScreenEvents.AFTER_INIT.register((mc, ekran, g, y) -> {
			if (ekran instanceof TitleScreen) {
				Uyum.ekranParcalari(ekran).add(Button.builder(Component.literal(t("Tekrarlar")), b -> Uyum.ekranAc(new TekrarlarEkrani(ekran)))
						.bounds(6, 6, 80, 20).build());
			}
		});
		// Çökmeden kalan geçici halka bölümleri; otomatik kayıtların sınırı
		TekrarDosyasi.arkaPlanda(Tekrar::geciciTemizle);
		TekrarDosyasi.arkaPlanda(Kaydedici::sinirTemizle);
		KczClient.LOG.info("KCZ Tekrar hazır (F7 kayıt)");
	}

	private static void geciciTemizle() {
		Path g = Kaydedici.klasor().resolve(".gecici");
		if (!Files.isDirectory(g)) return;
		try (Stream<Path> s = Files.list(g)) {
			s.forEach(p -> {
				try {
					Files.deleteIfExists(p);
				} catch (IOException ignored) {
				}
			});
		} catch (IOException ignored) {
		}
	}

	private static int hatalar;

	/** Tekrardaki bir hata oyunu çökertmesin (en fazla birkaç kere yazılır) */
	static void guvenli(String ad, Runnable r) {
		try {
			r.run();
		} catch (Throwable e) {
			if (hatalar++ < 10) KczClient.LOG.warn("KCZ Tekrar ({}) hata", ad, e);
		}
	}

	/* ---------- Tikler ---------- */

	/** Oyunun tuşlarından önce: izlerken sayı tuşları ve tıklar kameranındır */
	private static void basTik(Minecraft mc) {
		if (Oynatici.aktif() == null || mc.player == null || mc.gui.screen() != null || TekrarVideo.aktif()) return;
		// Alt basılıyken fare serbest: üst çubuktan oynat / sar / hız (bırakınca kamera geri gelir)
		if (TekrarSurum.alt() && !Oynatici.aktif().yukleniyor()) {
			mc.gui.setScreen(new IzlemeEkrani());
			return;
		}
		var o = mc.options;
		for (int i = 0; i < o.keyHotbarSlots.length; i++) {
			while (o.keyHotbarSlots[i].consumeClick()) {
				if (i < Kamera.Mod.values().length) {
					Kamera.Mod m = Kamera.Mod.values()[i];
					Kamera.sec(m);
					if (Kamera.mod() == m) bildir(t("Kamera: ") + t(m.ad));
				}
			}
		}
		while (o.keyAttack.consumeClick()) Kamera.tikla(mc);
		while (o.keyUse.consumeClick()) {
			// Sağ tık: etrafında dönmeyi durdur / başlat
			if (Kamera.mod() == Kamera.Mod.ETRAF) {
				Kamera.otomatikDon = !Kamera.otomatikDon;
				bildir(Kamera.otomatikDon ? t("Kendiliğinden dönüyor") : t("Dönme durdu"));
			}
		}
		while (o.keyPickItem.consumeClick()) {
		}
		while (o.keyInventory.consumeClick()) {
		}
		while (o.keyDrop.consumeClick()) {
		}
		while (o.keySwapOffhand.consumeClick()) {
		}
	}

	private static void sonTik(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o != null) {
			Oynatici.tik(mc);
			Kamera.tik(mc);
			KameraYolu.tik(mc);
			izleTuslari(mc);
		} else {
			while (YOL_NOKTA.consumeClick()) {
			}
			while (YOL_OYNAT.consumeClick()) {
			}
			while (DURAKLAT.consumeClick()) {
			}
			while (GERI.consumeClick()) {
			}
			while (ILERI.consumeClick()) {
			}
			while (HIZLAN.consumeClick()) {
			}
			while (YAVASLA.consumeClick()) {
			}
		}
		while (KAYIT.consumeClick()) kayitTusu(mc);
		if (o == null) {
			boolean hazir = mc.player != null && mc.level != null && !(mc.gui.screen() instanceof LevelLoadingScreen);
			if (halkaBekliyor && hazir) {
				halkaBekliyor = false;
				if ("halka".equals(mod()) && !Kaydedici.halkada()) {
					String h = Kaydedici.halkaBaslat(mc);
					if (h != null) KczClient.LOG.warn("KCZ Tekrar: sürekli kayıt başlamadı: {}", h);
				}
			}
			if (otoBekliyor && hazir) {
				otoBekliyor = false;
				if ("otomatik".equals(mod()) && !Kaydedici.kayitta()) {
					String h = Kaydedici.elleBaslat(mc, true);
					if (h != null) KczClient.LOG.warn("KCZ Tekrar: otomatik kayıt başlamadı: {}", h);
				}
			}
			Kaydedici.tik(mc);
			Kaydedici.kapakTik(mc);
		}
	}

	private static void izleTuslari(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return;
		boolean serbest = mc.gui.screen() == null;
		while (YOL_NOKTA.consumeClick()) if (serbest) KameraYolu.ekle(mc);
		while (YOL_OYNAT.consumeClick()) if (serbest) KameraYolu.oynatDurdur(mc);
		while (DURAKLAT.consumeClick()) if (serbest) o.durdurDevam();
		while (GERI.consumeClick()) if (serbest) o.sar(-(ustKarakter(mc) ? 30_000 : 5_000));
		while (ILERI.consumeClick()) if (serbest) o.sar(ustKarakter(mc) ? 30_000 : 5_000);
		while (HIZLAN.consumeClick()) if (serbest) {
			o.hizDegistir(1);
			bildir(t("Hız: ") + Izleyici.hizYazi(o.hiz()));
		}
		while (YAVASLA.consumeClick()) if (serbest) {
			o.hizDegistir(-1);
			bildir(t("Hız: ") + Izleyici.hizYazi(o.hiz()));
		}
	}

	private static boolean ustKarakter(Minecraft mc) {
		return TekrarSurum.shift();
	}

	/** İzlerken Esc: tekrar menüsü (oyunun duraklatma menüsü açılmaz) */
	public static boolean menuAc() {
		Minecraft mc = Minecraft.getInstance();
		if (Oynatici.aktif() == null || mc.level == null) return false;
		if (TekrarVideo.aktif()) {
			// Video hazırlanırken Esc: durdur (şimdiye kadarki kısım kaydedilir)
			TekrarVideo.iptal();
			return true;
		}
		if (mc.gui.screen() == null) mc.gui.setScreen(new TekrarMenusu());
		return true;
	}

	/** F7: kaydı başlat / bitir */
	public static void kayitTusu(Minecraft mc) {
		if (Oynatici.aktif() != null) {
			bildir(t("İzlerken kayıt olmaz · videoya almak için F8"));
			return;
		}
		if (Kaydedici.otomatikte()) {
			// Otomatik kayıtta F7: zaman çizelgesine işaret (izlerken sarıyla görünür)
			Kaydedici.olay("isaret");
			bildir(t("★ İşaret kondu") + " · " + Izleyici.sureYazi(Kaydedici.elleSure()));
			sesCal(mc, 1.8f);
			return;
		}
		if (Kaydedici.kayitta()) {
			long sure = Kaydedici.elleSure();
			Path p = Kaydedici.elleBitir(() -> mc.execute(() -> bildir(t("Tekrar kaydedildi") + " · " + Izleyici.sureYazi(sure) + " · " + t("F9 > Tekrarlar"))));
			if (p == null) bildir(t("Kayıt bitti"));
			sesCal(mc, 0.6f);
			return;
		}
		String h = Kaydedici.elleBaslat(mc);
		if (h != null) {
			bildir(t(h));
			return;
		}
		bildir(t("Tekrar kaydı başladı") + " · " + KAYIT.getTranslatedKeyMessage().getString() + " " + t("ile bitir"));
		sesCal(mc, 1.4f);
	}

	/** F8 (klip) basılınca: sürekli kayıt açıksa son dakikalar tekrar olarak da kaydedilir */
	public static String klipIleKaydet(Minecraft mc) {
		if (!Kaydedici.halkada() || Oynatici.aktif() != null) return null;
		Path p = Kaydedici.halkayiKaydet(yol -> mc.execute(() -> {
			if (yol != null) bildir(t("Son {n} dk tekrar olarak kaydedildi").replace("{n}", String.valueOf(Kaydedici.geriDakika())));
			else bildir(t("Tekrar kaydedilemedi"));
		}));
		return p == null ? null : p.getFileName().toString();
	}

	/** Sürekli kaydı aç / kapat (ayardan) */
	public static void halkaAyarla(boolean acik) {
		modAyarla(acik ? "halka" : "elle");
	}

	static void sesCal(Minecraft mc, float perde) {
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
				.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), perde, 0.4f));
	}

	/** Ekranın üstünde kısa yazı (izlerken) ya da KCZ bildirimi */
	public static void bildir(String m) {
		Minecraft mc = Minecraft.getInstance();
		if (Oynatici.aktif() != null) {
			bildirim = m;
			bildirimZamani = System.currentTimeMillis();
		} else {
			Arkadaslar.bildir(mc, t("Tekrar"), m);
		}
	}

	static String bildirim() {
		return System.currentTimeMillis() - bildirimZamani < 2500 ? bildirim : null;
	}

	static float bildirimSaydam() {
		long g = System.currentTimeMillis() - bildirimZamani;
		return g < 2000 ? 1f : Math.max(0f, 1f - (g - 2000) / 500f);
	}
}
