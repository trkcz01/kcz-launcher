package com.kcz.client;

import com.kcz.client.surum.Uyum;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonObject;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import net.minecraft.client.Minecraft;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

public class KczClient implements ClientModInitializer {
	public static final String ID = "kcz-client";
	public static final Logger LOG = LoggerFactory.getLogger("KCZ Client");
	/**
	 * Launcher'dan "+ Bir oyun daha aç" ile açılan ikinci (üçüncü...) oyun. Aynı klasörü ilk oyunla paylaşır:
	 * sesli sohbet ve performans ölçümü sadece ilk oyunda çalışır (ortak dosyalara iki oyun birden yazmasın).
	 */
	public static final boolean EK_OYUN = Boolean.getBoolean("kcz.ekOyun") || System.getProperty("kcz.afk") != null;

	// Menü ESC ekranındaki KCZ düğmesiyle açılır; istersen Kontroller'den bir tuş da atanabilir (varsayılan: yok)
	public static final KeyMapping MENU = Uyum.tus("key.kcz-client.menu", Uyum.tusYok());
	public static final KeyMapping ZOOM = Uyum.tus("key.kcz-client.zoom", InputConstants.KEY_C);
	/** KCZ yakınlık sesli sohbeti: basılı tutunca konuşursun */
	// Komut çarkı (basılı tut); F2'den hemen sonra, fotoğraf kartı ekrandayken: son fotoğrafı arkadaşa gönder
	public static final KeyMapping FOTO = Uyum.tus("key.kcz-client.foto", InputConstants.KEY_G);
	public static final KeyMapping KONUS = Uyum.tus("key.kcz-client.konus", InputConstants.KEY_B);
	/** Ses ayarları ekranı: V (Simple Voice Chat kuruluysa onun V'siyle çakışmasın diye J) */
	public static final KeyMapping SES_MENU = Uyum.tus("key.kcz-client.sesMenu",
			net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat") ? InputConstants.KEY_J : InputConstants.KEY_V);
	/** Klip: launcher son 15/30/60/120 sn'yi video olarak kaydeder (geçmiş kaydı açıksa) */
	public static final KeyMapping KLIP = Uyum.tus("key.kcz-client.klip", InputConstants.KEY_F8);
	/** Kayıt menüsü (KayitEkrani): geçmiş kaydı ayarları ve son klipler; tuşu menünün içinden de değişir */
	public static final KeyMapping KAYIT_MENU = Uyum.tus("key.kcz-client.kayitMenu", InputConstants.KEY_F9);
	/** Pet: kısa basış hareket yaptırır, basılı tutuş oturup bekletir ya da çağırır (Petler) */
	public static final KeyMapping PET = Uyum.tus("key.kcz-client.pet", InputConstants.KEY_H);
	/** Danslar ve el hareketleri çarkı (basılı tut) */
	public static final KeyMapping HAREKET = Uyum.tus("key.kcz-client.hareket", InputConstants.KEY_N);
	private static long sonKlip = 0L;

	private static volatile boolean zoomda = false;
	private static float zoomDegeri = 1f;
	private static long sonZaman = 0L;
	// Tekerlekle ayarlanan ek çarpan: her yeni zoomda ayardaki güçten başlar
	private static float tekerlekCarpani = 1f;
	private static final float EN_AZ_ZOOM = 1.5f;
	private static final float EN_COK_ZOOM = 128f;

	@Override
	public void onInitializeClient() {
		Ayar.yukle();
		// KCZ AFK (launcher "AFK bırak" ile açtıysa): gizli pencere, yeniden bağlanma, anti-AFK
		Afk.baslat();
		// Sadece geliştirici denemesi (gradlew runClient -PoyunTesti=...): OyunTesti sınıfı yayın jar'ında yok
		String test = System.getProperty("kcz.oyunTesti");
		if (test != null) {
			try {
				Class.forName("com.kcz.client.OyunTesti").getMethod("baslat", String.class).invoke(null, test);
			} catch (ReflectiveOperationException e) {
				LOG.warn("Oyun testi başlatılamadı: {}", e.toString());
			}
		}
		Uyum.tusKaydet(MENU);
		Uyum.tusKaydet(ZOOM);
		Uyum.tusKaydet(KONUS);
		Uyum.tusKaydet(SES_MENU);
		Uyum.tusKaydet(FOTO);
		Uyum.tusKaydet(KLIP);
		Uyum.tusKaydet(KAYIT_MENU);
		Uyum.tusKaydet(PET);
		Uyum.tusKaydet(HAREKET);
		// 3D tekrar: sadece "Oyun kaydı" açıksa yüklenir (kapalıyken hiçbir sınıfı yüklenmez)
		com.kcz.client.surum.TekrarKopru.baslat();
		Sifreler.baslat();
		com.kcz.client.surum.PetCizici.baslat();
		Uyum.hudEkle("hud", Hud::ciz);
		Uyum.hudEkle("ses", Ses::ciz);
		Uyum.hudEkle("foto", Foto::ciz);
		Uyum.hudEkle("fpstesti", FpsTesti::ciz);
		Uyum.hudEkle("cark", CarkEkrani::ciz);
		ClientTickEvents.START_CLIENT_TICK.register(CarkEkrani::basTick);
		// Özel nişangah şimdilik kapalı: oyunun kendi nişangahı çizilir (Nisangah.ciz duruyor)

		// KÇZ kullanan birine eğilip eli boşken sağ tık: KÇZ menüsü (arkadaş ekle, mesaj).
		// ŞİMDİLİK KAPALI (2026-12-05, kullanıcı istedi). Geri açmak için alttaki satırı aç:
		// net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register(
		//		(oyuncu, dunya, el, varlik, isabet) -> KczOyunculari.sagTik(oyuncu, dunya, el, varlik));

		// ESC (duraklatma) ekranının sol üstüne KCZ düğmesi
		ScreenEvents.AFTER_INIT.register((mc, ekran, genislik, yukseklik) -> {
			// Cam / Sinema / Gece temasında Esc menüsü solda sade panel olur (KCZ Menü, Arkadaşlar, hesap onun içinde)
			// Panel ilk çizimden hemen önce kurulur: başka modların (Replay Mod: kaydı duraklat/durdur) sonradan
			// eklediği düğmeler de panele girsin. Kurulamazsa eski düğmeler gelir.
			if (ekran instanceof PauseScreen ps && Uyum.duraklatmaMenusu(ps) && EscTema.aktif()) {
				Uyum.ilkCizimdenOnce(ps, () -> {
					try {
						if (EscTema.kur(mc, ps, genislik, yukseklik)) return;
					} catch (Throwable t) {
						LOG.warn("Temalı Esc menüsü kurulamadı: {}", t.toString());
					}
					escDugmeleri(mc, ps, genislik, yukseklik);
				});
				return;
			}
			escDugmeleri(mc, ekran, genislik, yukseklik);
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			EscKamera.tik(mc);
			while (MENU.consumeClick()) {
				if (Uyum.ekran() == null) {
					Uyum.ekranAc(new KczEkrani(null));
				}
			}
			while (KLIP.consumeClick()) {
				klipKaydet(mc);
			}
			while (KAYIT_MENU.consumeClick()) {
				if (Uyum.ekran() == null) Uyum.ekranAc(new KayitEkrani(null));
			}
			while (SES_MENU.consumeClick()) {
				if (EK_OYUN) Arkadaslar.bildir(mc, Dil.t("Sesli sohbet"), Dil.t("Sesli sohbet ilk açılan oyunda çalışır"));
				else if (Uyum.ekran() == null) Uyum.ekranAc(new SesEkrani(null));
			}
			boolean simdi = Ayar.get().zoom && mc.player != null && Uyum.ekran() == null && ZOOM.isDown();
			if (!simdi) {
				tekerlekCarpani = 1f;
			}
			zoomda = simdi;
			Performans.tick(mc);
			Olcum.tick(mc);
			Kenarliksiz.tick(mc);
			Hareket.tick(mc);
			Arkadaslar.tick(mc);
			Sifreler.tick(mc);
			Hesaplar.tick(mc);
			KczOyunculari.tick(mc);
			Petler.tick(mc);
			FpsTesti.tick(mc);
			Ses.tick(mc);
			Foto.tick(mc);
			Danslar.tick(mc);
			CarkEkrani.tick(mc);
		});
		// Oyun kapanırken FPS ve görüş ayarlarını eski hâline getir (geçici değerler kaydedilmesin)
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			// Önce ölçümü yaz (oyun dünyadayken kapatıldıysa), sonra geçici ayarları geri al
			Olcum.bitir();
			Performans.geriAl(mc);
		});
		LOG.info("KCZ Client hazır.");
	}

	/** Launcher'dan klip iste; sonucu (kaydedildi / kapalı / hata) launcher bildirim olarak gönderir */
	static void klipKaydet(Minecraft mc) {
		long simdi = System.currentTimeMillis();
		if (simdi - sonKlip < 1500) return;
		sonKlip = simdi;
		// Sürekli tekrar kaydı açıksa son dakikalar 3D tekrar olarak da kaydedilir
		boolean tekrar = com.kcz.client.surum.TekrarKopru.klip(mc);
		// Launcher yeni sürümse durumu biliyoruz: kapalıysa hemen söyle (menü tuşunun adıyla)
		if (Klip.bagli()) {
			if (Klip.kilitli()) {
				if (tekrar) return;
				Arkadaslar.bildir(mc, Dil.t("Geçmiş kaydı kapalı"), Dil.t("Bu bilgisayar Düşük seviyede"));
				return;
			}
			if (!Klip.dogru("acik")) {
				if (tekrar) return;
				String tus = KAYIT_MENU.getTranslatedKeyMessage().getString();
				Arkadaslar.bildir(mc, Dil.t("Geçmiş kaydı kapalı"), Dil.t("{tus} ile Kayıt menüsünü açıp aç").replace("{tus}", tus));
				return;
			}
		}
		JsonObject o = new JsonObject();
		o.addProperty("tur", "klip");
		if (Arkadaslar.istekBirak(mc, o)) {
			Arkadaslar.bildir(mc, "KCZ", Dil.t("Klip kaydediliyor…"));
			mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
					.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.4f));
		}
	}

	public static boolean zoomdaMi() {
		return zoomda;
	}

	/** Şu anki (yumuşatılmış) zoom katı */
	public static float anlikZoom() {
		return Math.max(1f, zoomDegeri);
	}

	/** C'ye basınca ilk yakınlaşma; ayardaki en fazla değeri geçmez */
	private static float baslangic() {
		Ayar a = Ayar.get();
		return Math.min(a.zoomBaslangic, Math.max(EN_AZ_ZOOM, a.zoomKat));
	}

	private static float hedefZoom() {
		float enCok = Math.max(EN_AZ_ZOOM, Math.min(EN_COK_ZOOM, Ayar.get().zoomKat));
		return Math.max(EN_AZ_ZOOM, Math.min(enCok, baslangic() * tekerlekCarpani));
	}

	/** Tekerlek: yukarı yakınlaştırır, aşağı uzaklaştırır (her adım %25). Üst sınır ayardaki "en fazla zoom". */
	public static void tekerlek(int adim) {
		float yeni = tekerlekCarpani * (float) Math.pow(1.25, adim);
		float b = baslangic();
		float enCok = Math.max(EN_AZ_ZOOM, Math.min(EN_COK_ZOOM, Ayar.get().zoomKat));
		tekerlekCarpani = Math.max(EN_AZ_ZOOM / b, Math.min(enCok / b, yeni));
	}

	// Zoom bir "yay" gibi hareket eder: hızlanarak başlar, yavaşlayarak durur, hedefi aşmaz.
	// Logaritmik ölçekte çalışır: 2x→4x ile 32x→64x aynı hızda ve aynı yumuşaklıkta geçer.
	private static double logZoom = 0.0, logHiz = 0.0;
	private static final double YAY = 11.0;

	/** Kameranın görüş açısı bu sayıya bölünür (1 = zoom yok). Kare hızından bağımsız yumuşak geçiş. */
	public static float zoomBoleni() {
		long simdi = System.nanoTime();
		double dt = sonZaman == 0L ? 0.0 : Math.min((simdi - sonZaman) / 1.0e9, 0.1);
		sonZaman = simdi;
		double hedef = Math.log(zoomda ? hedefZoom() : 1f);
		// Küçük adımlarla ilerle: düşük FPS'te de aynı yumuşaklık
		while (dt > 0) {
			double h = Math.min(dt, 1.0 / 240.0);
			double ivme = -2.0 * YAY * logHiz - YAY * YAY * (logZoom - hedef);
			logHiz += ivme * h;
			logZoom += logHiz * h;
			dt -= h;
		}
		if (Math.abs(logZoom - hedef) < 0.0005 && Math.abs(logHiz) < 0.001) {
			logZoom = hedef;
			logHiz = 0.0;
		}
		zoomDegeri = (float) Math.exp(logZoom);
		return Math.max(1f, zoomDegeri);
	}

	/** Zoom yaparken fare hızı: görüş daraldıkça yavaşlar (128x'te de kontrol edilebilir kalsın) */
	public static double fareBoleni() {
		float z = anlikZoom();
		return z <= 4f ? Math.sqrt(z) : 2.0 * Math.pow(z / 4.0, 0.85);
	}

	/** Zoom görünüyor mu? (el ve kafa sallanması gizlenir) */
	public static boolean zoomGorunuyor() {
		return zoomDegeri > 1.03f;
	}

	/** Temasız Esc menüsü ve ana menü: hesap, KCZ Menü, Arkadaşlar, Launcher'ı aç düğmeleri */
	private static void escDugmeleri(Minecraft mc, net.minecraft.client.gui.screens.Screen ekran, int genislik, int yukseklik) {
		// Ana menü ve Esc menüsünün sağ üstü: hesap değiştir / ekle
		if (ekran instanceof TitleScreen || ekran instanceof PauseScreen) {
			String hesap = Dil.t("Hesap: ") + mc.getUser().getName();
			int w = Math.min(170, mc.font.width(hesap) + 16);
			Uyum.ekranParcalari(ekran).add(Button.builder(Component.literal(hesap), b -> Uyum.ekranAc(new HesapEkrani(ekran)))
					.bounds(genislik - w - 6, 6, w, 20)
					.build());
		}
		if (ekran instanceof PauseScreen) {
			Uyum.ekranParcalari(ekran).add(Button.builder(Component.literal(Dil.t("KCZ Menü")), b -> Uyum.ekranAc(KczEkrani.sekmeyle(ekran, false)))
					.bounds(6, 6, 80, 20)
					.build());
			// Arkadaşlar: gelen davet varsa sayısı, yoksa çevrimiçi arkadaş sayısı
			int davet = Arkadaslar.davetler().size();
			long acik = Arkadaslar.liste().stream().filter(x -> x.cevrimici() || x.oyunda()).count();
			int mesaj = Arkadaslar.okunmamisToplam();
			String yazi = mesaj > 0 ? Dil.t("Arkadaşlar · ") + mesaj + Dil.t(" mesaj") : davet > 0 ? Dil.t("Arkadaşlar · ") + davet + Dil.t(" davet")
					: acik > 0 ? Dil.t("Arkadaşlar · ") + acik : Dil.t("Arkadaşlar");
			int arkW = Math.max(80, mc.font.width(yazi) + 16);
			Uyum.ekranParcalari(ekran).add(Button.builder(Component.literal(yazi), b -> Uyum.ekranAc(KczEkrani.sekmeyle(ekran, true)))
					.bounds(90, 6, arkW, 20)
					.build());
			// Launcher'ı aç (uyuyorsa uyanır)
			String lyazi = Dil.t("Launcher'ı aç");
			Uyum.ekranParcalari(ekran).add(Button.builder(Component.literal(lyazi), b -> {
				com.google.gson.JsonObject o = new com.google.gson.JsonObject();
				o.addProperty("tur", "launcher_ac");
				if (Arkadaslar.istekBirak(mc, o)) Arkadaslar.bildir(mc, "KCZ", Dil.t("Launcher açılıyor…"));
			}).bounds(94 + arkW, 6, mc.font.width(lyazi) + 16, 20).build());
		}
	}
}
