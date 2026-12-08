package com.kcz.client;

import java.util.ArrayList;
import java.util.List;

import com.kcz.client.surum.Uyum;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;

/**
 * Geliştirici oyun testi: sadece `gradlew runClient -PoyunTesti=<senaryo> -Pdunya=<dünya>` ile derlenir ve çalışır.
 * Dünyaya girince senaryodaki adımları sırayla yapar (ekran aç/kapa, ekran görüntüsü), sonunda oyunu kapatır.
 * Ekran görüntüleri run/<sürüm>/screenshots, adımlar kayıtta "KCZ TEST" satırlarında.
 */
public final class OyunTesti {
	private OyunTesti() {
	}

	private record Adim(double sn, String ad, Runnable is) {
	}

	private static final List<Adim> ADIMLAR = new ArrayList<>();
	private static long basla = 0L;
	private static int sira = 0;

	public static void baslat(String senaryo) {
		KczClient.LOG.info("KCZ TEST: senaryo {}", senaryo);
		Minecraft mc = Minecraft.getInstance();
		if (senaryo.contains("esc")) {
			adim(3, "once", () -> foto(mc));
			adim(4, "esc-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			adim(5, "esc-1sn", () -> foto(mc));
			adim(8, "esc-4sn", () -> foto(mc));
			adim(8.5, "esc-kapat", () -> Uyum.ekranAc(null));
			adim(10, "sonra", () -> foto(mc));
		}
		if (senaryo.contains("eschover")) {
			// Esc paneli: açılışta satırların sırayla gelişi, üstüne gelme animasyonu (yarıda ve bitince)
			adim(4.15, "giris-yarida", () -> foto(mc));
			adim(5.5, "ust-kcz", () -> dugmeUstune(mc, 1));
			adim(5.62, "ust-kcz-yarida", () -> foto(mc));
			adim(6.2, "ust-kcz-tam", () -> foto(mc));
			adim(6.4, "ust-don", () -> dugmeUstune(mc, 0));
			adim(6.62, "ust-don-isik", () -> foto(mc));
			adim(6.9, "ust-basarim", () -> dugmeUstune(mc, 6));
			adim(7.1, "ust-basarim-tam", () -> foto(mc));
			adim(7.2, "ust-kes", () -> dugmeUstune(mc, -1));
			adim(7.7, "ust-kes-tam", () -> foto(mc));
		}
		if (senaryo.contains("poz")) {
			// Karakter pozları: Esc açılınca kendiliğinden selam (iki an), sonra normal; uzun bekleme pozları
			// (otur, dans) 1 dk beklememek için elle verilir; en sonda yine kendiliğinden (normal)
			adim(3, "poz-esc-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			// Kamera öne dönsün ve yaklaşsın (yüz ve kollar net görünsün)
			adim(3.6, "poz-one-don", () -> {
				// F5 arkadan bakar: 180° döndür (kuş bakışı zaten önden)
				if ("f5".equals(EscKamera.stil())) EscKamera.surukleIs(720, 30);
				for (int i = 0; i < 4; i++) EscKamera.tekerlekIs(1);
			});
			adim(4.6, "poz-selam-1", () -> foto(mc));
			adim(4.75, "poz-selam-2", () -> foto(mc));
			adim(6.9, "poz-normal", () -> foto(mc));
			adim(7.0, "poz-otur", () -> Poz.zorla("otur"));
			adim(8.0, "poz-otur-foto", () -> foto(mc));
			adim(8.2, "poz-dans", () -> Poz.zorla("dans"));
			adim(9.1, "poz-dans-1", () -> foto(mc));
			adim(9.35, "poz-dans-2", () -> foto(mc));
			adim(9.6, "poz-dans-3", () -> foto(mc));
			adim(13.6, "poz-dans-disko", () -> foto(mc));
			adim(13.9, "poz-dans-disko-2", () -> foto(mc));
			adim(14.2, "poz-kapat", () -> Poz.zorla(null));
			adim(15.0, "poz-kapali", () -> foto(mc));
			adim(15.2, "poz-esc-kapat", () -> Uyum.ekranAc(null));
		}
		if (senaryo.equals("hud")) {
			adim(3, "hud-ac", () -> Uyum.ekranAc(new HudDuzenleEkrani(null)));
			adim(4, "hud-1sn", () -> foto(mc));
			adim(6, "hud-3sn", () -> foto(mc));
			adim(6.5, "hud-kapat", () -> Uyum.ekranAc(null));
		} else if (senaryo.contains("hud")) {
			adim(11, "hud-ac", () -> Uyum.ekranAc(new HudDuzenleEkrani(null)));
			adim(12.5, "hud", () -> foto(mc));
			adim(13, "hud-kapat", () -> Uyum.ekranAc(null));
		}
		if (senaryo.contains("escmenu")) {
			// KCZ Menü'yü Esc sekmesinde aç (sekme alanı özel: yansımayla)
			adim(14, "escmenu-ac", () -> {
				try {
					var f = KczEkrani.class.getDeclaredField("sekme");
					f.setAccessible(true);
					f.setInt(null, 2);
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(15.5, "escmenu", () -> foto(mc));
			adim(16, "escmenu-kapat", () -> Uyum.ekranAc(null));
		} else if (senaryo.contains("menu")) {
			adim(14, "menu-ac", () -> Uyum.ekranAc(KczEkrani.sekmeyle(null, false)));
			adim(15.5, "menu", () -> foto(mc));
			adim(16, "menu-kapat", () -> Uyum.ekranAc(null));
		}
		double son = 17;
		if (senaryo.contains("ses")) {
			// Ses: baş üstü simgeler (mankenler, isme göre simge), ses ayarları ekranı (bas-konuş / sesle aç),
			// KCZ Menü'de yeni satırlar. Launcher yok: sahte durum dosyası yazılır.
			adim(2.5, "ses-hazirla", () -> {
				Ses.testSimge = true;
				Ayar.get().yakinSes = true;
				sesDurumu();
				var s = mc.getSingleplayerServer();
				if (s == null || mc.player == null) return;
				double yaw = Math.toRadians(mc.player.getYRot());
				double fx = -Math.sin(yaw), fz = Math.cos(yaw), yx = Math.cos(yaw), yz = Math.sin(yaw);
				String[] adlar = { "Kapali", "Konusuyor", "Sustur", "Kilit" };
				for (int i = 0; i < adlar.length; i++) {
					double yan = (i - 1.5) * 1.7;
					String k = String.format(java.util.Locale.ROOT, "summon minecraft:mannequin %.2f %.2f %.2f {CustomName:\"%s\",CustomNameVisible:1b}",
							mc.player.getX() + fx * 5 + yx * yan, mc.player.getY(), mc.player.getZ() + fz * 5 + yz * yan, adlar[i]);
					s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), k));
				}
			});
			adim(4.6, "ses-simgeler", () -> foto(mc));
			adim(4.8, "ses-ekran-ac", () -> {
				sesDurumu();
				Uyum.ekranAc(new SesEkrani(null));
			});
			adim(6.3, "ses-ekran-bas", () -> foto(mc));
			adim(6.4, "ses-mod-ses", () -> {
				Ayar.get().sesMod = "ses";
				sesDurumu();
			});
			adim(7.4, "ses-ekran-sesle", () -> foto(mc));
			adim(7.5, "ses-ekran-kapat", () -> {
				Ayar.get().sesMod = "bas";
				Uyum.ekranAc(null);
			});
			adim(8.0, "ses-menu-eklenti", () -> {
				sekme(6);
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(9.2, "ses-menu-eklenti-foto", () -> foto(mc));
			adim(9.4, "ses-menu-ekran", () -> {
				sekme(0);
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(10.6, "ses-menu-ekran-foto", () -> foto(mc));
			adim(10.8, "ses-kapat", () -> Uyum.ekranAc(null));
			son = 12;
		}
		if (senaryo.contains("kayit")) {
			// Kayıt menüsü (F9): launcher yerine sahte köprü (klip durumu + son klipler); Yüksek, mikrofon açık, Düşük kilitli
			adim(2.5, "kayit-hazirla", () -> kayitKoprusu("yuksek", true, true));
			adim(5.0, "kayit-ac", () -> Uyum.ekranAc(new KayitEkrani(null)));
			adim(6.0, "kayit-yuksek", () -> foto(mc));
			adim(6.2, "kayit-sure-degis", () -> Klip.yerel("sure", new com.google.gson.JsonPrimitive(120)));
			adim(6.3, "kayit-imlec", () -> imlec(mc, 0.30, 0.42));
			adim(7.0, "kayit-yuksek-120", () -> foto(mc));
			adim(7.2, "kayit-orta-kapali", () -> kayitKoprusu("orta", false, false));
			adim(9.8, "kayit-orta", () -> foto(mc));
			adim(10.0, "kayit-dusuk", () -> kayitKoprusu("dusuk", false, false));
			adim(12.6, "kayit-dusuk-foto", () -> foto(mc));
			adim(12.8, "kayit-kapat", () -> Uyum.ekranAc(null));
			adim(13.0, "kayit-f8-dusuk", () -> KczClient.klipKaydet(mc));
			adim(13.6, "kayit-f8-dusuk-foto", () -> foto(mc));
			son = Math.max(son, 15);
		}
		if (senaryo.contains("vitrin")) {
			// Karakter vitrini: imleç takibi, sürükleme, tekerlekle uzaklaşma (harita yok), fotoğraf düğmesi
			adim(3, "vitrin-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			adim(4.6, "vitrin-acildi", () -> foto(mc));
			adim(4.7, "foto-onden", EscKamera::fotoCek);
			adim(5.0, "imlec-sag-ust", () -> imlec(mc, 0.88, 0.12));
			adim(5.8, "imlec", () -> foto(mc));
			adim(6.0, "surukle", () -> EscKamera.surukleIs(420, 160));
			adim(7.2, "surukle-sonra", () -> foto(mc));
			adim(7.4, "uzaklas", () -> {
				for (int i = 0; i < 9; i++) EscKamera.tekerlekIs(-1);
			});
			adim(9.2, "en-uzak", () -> foto(mc));
			adim(9.4, "yaklas", () -> {
				for (int i = 0; i < 9; i++) EscKamera.tekerlekIs(1);
			});
			adim(12.4, "vitrine-dondu", () -> foto(mc));
			adim(12.6, "foto-dugmesi", EscKamera::fotoCek);
			adim(13.4, "foto-sonra", () -> foto(mc));
			adim(14.0, "vitrin-kapat", () -> Uyum.ekranAc(null));
			son = 15.5;
		}
		if (senaryo.contains("efekt")) {
			// Güçlü sistem ekran efektleri: hepsi kapalı, tek tek, hareket bulanıklığı dönerken, hepsi açık
			adim(3.0, "efekt-yok", () -> efekt(false, false, false, false));
			adim(3.8, "efekt-yok-foto", () -> foto(mc));
			adim(4.0, "efekt-kenar", () -> efekt(true, false, false, false));
			adim(4.8, "efekt-kenar-foto", () -> foto(mc));
			adim(5.0, "efekt-keskin", () -> efekt(false, true, false, false));
			adim(5.8, "efekt-keskin-foto", () -> foto(mc));
			adim(6.0, "efekt-renk", () -> efekt(false, false, true, false));
			adim(6.8, "efekt-renk-foto", () -> foto(mc));
			adim(7.0, "efekt-bulanik", () -> efekt(false, false, false, true));
			for (int i = 0; i < 24; i++) adim(7.2 + i * 0.05, "don", () -> mc.player.setYRot(mc.player.getYRot() + 6));
			adim(8.1, "efekt-bulanik-foto", () -> foto(mc));
			adim(8.6, "efekt-hepsi", () -> efekt(true, true, true, true));
			adim(9.6, "efekt-hepsi-foto", () -> foto(mc));
			adim(9.8, "efekt-geri", () -> efekt(false, false, false, false));
			son = Math.max(son, 11);
		}
		adim(son, "bitir", mc::stop);
		// Senaryolar birleşebilir: adımlar zamana göre (aynı zamandakiler eklendiği sırayla)
		ADIMLAR.sort(java.util.Comparator.comparingDouble(Adim::sn));
		ClientTickEvents.END_CLIENT_TICK.register(OyunTesti::tik);
	}

	/** İmleci Esc panelindeki düğmelerden birinin ortasına koy (yukarıdan sıra; -1 = en alttaki) */
	private static void dugmeUstune(Minecraft mc, int sira) {
		var ekran = Uyum.ekran();
		if (ekran == null) return;
		List<net.minecraft.client.gui.components.AbstractWidget> l = new ArrayList<>();
		for (var w : Uyum.ekranParcalari(ekran)) {
			if (w instanceof net.minecraft.client.gui.components.AbstractButton && w.visible && w.getWidth() > 60) l.add(w);
		}
		l.sort(java.util.Comparator.comparingInt(net.minecraft.client.gui.components.AbstractWidget::getY));
		if (l.isEmpty()) return;
		var w = l.get(sira < 0 ? l.size() - 1 : Math.min(sira, l.size() - 1));
		var p = mc.getWindow();
		double gx = w.getX() + w.getWidth() / 2.0, gy = w.getY() + w.getHeight() / 2.0;
		imlec(mc, gx / p.getGuiScaledWidth(), gy / p.getGuiScaledHeight());
		KczClient.LOG.info("KCZ TEST: imlec dugme {} ({}, {})", sira, (int) gx, (int) gy);
	}

	/** İmleci pencerenin bu oranına koy (gerçek fare oynatılmaz; sadece oyunun bildiği konum) */
	private static void imlec(Minecraft mc, double ox, double oy) {
		try {
			var w = mc.getWindow();
			for (String ad : new String[] { "xpos", "ypos" }) {
				var f = net.minecraft.client.MouseHandler.class.getDeclaredField(ad);
				f.setAccessible(true);
				f.setDouble(mc.mouseHandler, ad.equals("xpos") ? w.getScreenWidth() * ox : w.getScreenHeight() * oy);
			}
		} catch (ReflectiveOperationException e) {
			KczClient.LOG.error("KCZ TEST: imleç konamadı", e);
		}
	}

	/** Güçlü sistem ekran efektlerini aç/kapat (Performans.tick bir sonraki tikte uygular) */
	private static void efekt(boolean kenar, boolean keskin, boolean renk, boolean bulanik) {
		Ayar a = Ayar.get();
		a.dusukSistem = false;
		a.gucluSistem = kenar || keskin || renk || bulanik;
		a.guclu.kenar = kenar;
		a.guclu.keskin = keskin;
		a.guclu.renk = renk;
		a.guclu.bulaniklik = bulanik;
		KczClient.LOG.info("KCZ TEST: efekt kenar={} keskin={} renk={} bulanik={}", kenar, keskin, renk, bulanik);
	}

	/** KCZ Menü'nün açılacağı sekme (alan özel: yansımayla) */
	private static void sekme(int s) {
		try {
			var f = KczEkrani.class.getDeclaredField("sekme");
			f.setAccessible(true);
			f.setInt(null, s);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** Launcher yerine sahte ses durumu: odadasın, mikrofon seviyesi, cihazlar, Ayse konuşuyor */
	private static void sesDurumu() {
		try {
			var d = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("kcz-ses-durum.json");
			java.nio.file.Files.writeString(d, "{\"bagli\":2,\"konusanlar\":[\"Ayse\"],\"hata\":null,\"oda\":true,\"odada\":[],\"mik\":0.62,"
					+ "\"acik\":true,\"mikVar\":true,\"aktarma\":true,\"girisler\":[{\"id\":\"a\",\"ad\":\"Mikrofon (Realtek(R) Audio)\"}],"
					+ "\"cikislar\":[{\"id\":\"b\",\"ad\":\"Hoparlör (Realtek(R) Audio)\"}]}", java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception e) {
			KczClient.LOG.error("KCZ TEST: ses durumu yazılamadı", e);
		}
	}

	/** Launcher yerine sahte köprü: klip durumu (seviye, açık mı, mikrofon) + 3 son klip; Arkadaslar 2 sn içinde okur */
	private static void kayitKoprusu(String seviye, boolean acik, boolean mik) {
		try {
			var d = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("kcz-arkadaslar.json");
			long t = System.currentTimeMillis();
			String son = "[{\"ad\":\"KCZ-2026-12-08_01-12-40.mp4\",\"zaman\":" + (t - 60_000) + ",\"sure\":30.0,\"boyut\":48234496},"
					+ "{\"ad\":\"KCZ-2026-12-08_00-55-02.mp4\",\"zaman\":" + (t - 1_200_000) + ",\"sure\":60.2,\"boyut\":101711872},"
					+ "{\"ad\":\"KCZ-2026-12-07_22-10-11.mp4\",\"zaman\":" + (t - 86_400_000L - 3_600_000) + ",\"sure\":15.1,\"boyut\":21495808}]";
			String klip = "{\"destek\":true,\"seviye\":\"" + seviye + "\",\"acik\":" + acik + ",\"calisiyor\":" + acik
					+ ",\"kodlayici\":\"NVIDIA (NVENC)\",\"boyut\":\"1920×1080\",\"hata\":null,\"indiriliyor\":false,\"yuzde\":0,"
					+ "\"sure\":30,\"kalite\":\"normal\",\"fps\":60,\"boyutAyar\":\"ekran\",\"oyunSes\":true,\"oyunSeviye\":1.0,"
					+ "\"mikAcik\":" + mik + ",\"mikSeviye\":0.8,\"mikCihaz\":\"\",\"arkadas\":true,"
					+ "\"mikler\":[{\"id\":\"m1\",\"ad\":\"Mikrofon (HyperX Cloud II)\"},{\"id\":\"m2\",\"ad\":\"Mikrofon (Realtek(R) Audio)\"}],"
					+ "\"son\":" + (seviye.equals("dusuk") ? "[]" : son) + "}";
			java.nio.file.Files.writeString(d, "{\"arkadaslar\":[],\"davetler\":[],\"klip\":" + klip + "}", java.nio.charset.StandardCharsets.UTF_8);
			KczClient.LOG.info("KCZ TEST: kayit koprusu {} acik={} mik={}", seviye, acik, mik);
		} catch (Exception e) {
			KczClient.LOG.error("KCZ TEST: kayit koprusu yazilamadi", e);
		}
	}

	private static void adim(double sn, String ad, Runnable is) {
		ADIMLAR.add(new Adim(sn, ad, is));
	}

	private static int dunyaAdimi = 0, bekle = 0;

	/** Dünya verilmediyse (eski sürümler): ana menüden yeni bir dünya oluşturur, "Yeni dünya oluştur"a basar */
	private static void dunyaKur(Minecraft mc) {
		if (System.getProperty("kcz.yeniDunya") == null || mc.level != null) return;
		var ekran = Uyum.ekran();
		if (++bekle < 40) return;
		try {
			if (dunyaAdimi == 0 && ekran instanceof net.minecraft.client.gui.screens.TitleScreen) {
				dunyaAdimi = 1;
				bekle = 0;
				Class<?> c = Class.forName("net.minecraft.client.gui.screens.worldselection.CreateWorldScreen");
				for (var m : c.getMethods()) {
					if (m.getName().equals("openFresh") && m.getParameterCount() == 2) {
						// Eski sürümler: (Minecraft, Screen); 26.x: (Minecraft, Runnable geri dönüş)
						Object geri = m.getParameterTypes()[1] == Runnable.class ? (Runnable) () -> Uyum.ekranAc(ekran) : ekran;
						m.invoke(null, mc, geri);
						KczClient.LOG.info("KCZ TEST: yeni dünya ekranı açıldı");
						break;
					}
				}
			} else if (dunyaAdimi == 1 && ekran != null && ekran.getClass().getSimpleName().equals("CreateWorldScreen")) {
				for (var w : Uyum.ekranParcalari(ekran)) {
					if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
							&& t.getKey().equals("selectWorld.create")) {
						dunyaAdimi = 2;
						// Eski sürümler: onPress(); 26.x: onPress(InputWithModifiers) — girdi kullanılmıyor, null verilir
						for (var m : net.minecraft.client.gui.components.AbstractButton.class.getMethods()) {
							if (!m.getName().equals("onPress")) continue;
							if (m.getParameterCount() == 0) m.invoke(w);
							else if (m.getParameterCount() == 1) m.invoke(w, (Object) null);
							else continue;
							break;
						}
						KczClient.LOG.info("KCZ TEST: yeni dünya oluşturuluyor");
						break;
					}
				}
			}
		} catch (ReflectiveOperationException e) {
			KczClient.LOG.error("KCZ TEST: dünya kurulamadı", e);
			dunyaAdimi = 9;
		}
	}

	private static String sonEkran = "";

	private static void tik(Minecraft mc) {
		dunyaKur(mc);
		var e = Uyum.ekran();
		String ad = e == null ? "yok" : e.getClass().getSimpleName();
		if (!ad.equals(sonEkran)) {
			KczClient.LOG.info("KCZ TEST: ekran değişti {} -> {}", sonEkran, ad);
			sonEkran = ad;
		}
		if (mc.player == null || mc.level == null) return;
		long simdi = System.nanoTime();
		if (basla == 0L) {
			// Yükleme ekranı kapanmadan sayma
			if (Uyum.ekran() != null) return;
			basla = simdi;
			KczClient.LOG.info("KCZ TEST: dünyaya girildi, escKamera={}", Ayar.get().escKamera);
			for (var m : net.minecraft.client.Camera.class.getDeclaredMethods()) {
				if (m.getName().contains("kcz")) KczClient.LOG.info("KCZ TEST: Camera mixin metodu {}", m.getName());
			}
		}
		double gecen = (simdi - basla) / 1e9;
		while (sira < ADIMLAR.size() && gecen >= ADIMLAR.get(sira).sn()) {
			Adim a = ADIMLAR.get(sira++);
			KczClient.LOG.info("KCZ TEST: {} (ekran={}, kamera disarida={}, hesapla cagri={})", a.ad(),
					Uyum.ekran() == null ? "yok" : Uyum.ekran().getClass().getSimpleName(), EscKamera.disarida(), EscKamera.cagri);
			try {
				a.is().run();
			} catch (Throwable t) {
				KczClient.LOG.error("KCZ TEST: {} HATA", a.ad(), t);
			}
		}
	}

	private static void foto(Minecraft mc) {
		Screenshot.grab(mc.gameDirectory, Uyum.anaHedef(mc),m -> KczClient.LOG.info("KCZ TEST: foto {}", m.getString()));
	}
}
