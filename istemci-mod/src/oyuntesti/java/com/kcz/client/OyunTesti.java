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
		if (senaryo.contains("vitrin")) {
			// Karakter vitrini: imleç takibi, sürükleme, tekerlekle harita, haritada kaydırma, fotoğraf düğmesi
			adim(3, "vitrin-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			adim(4.6, "vitrin-acildi", () -> foto(mc));
			adim(4.7, "foto-onden", EscKamera::fotoCek);
			adim(5.0, "imlec-sag-ust", () -> imlec(mc, 0.88, 0.12));
			adim(5.8, "imlec", () -> foto(mc));
			adim(6.0, "surukle", () -> EscKamera.surukleIs(420, 160));
			adim(7.2, "surukle-sonra", () -> foto(mc));
			adim(7.4, "uzaklas", () -> {
				for (int i = 0; i < 9; i++) EscKamera.tekerlekIs(-1);
				KczClient.LOG.info("KCZ TEST: harita uygun={} gorunur={}", EscKamera.haritaUygun(), EscKamera.haritaGorunur());
			});
			adim(9.2, "harita", () -> foto(mc));
			adim(9.4, "harita-kaydir", () -> EscKamera.surukleIs(-300, 120));
			adim(10.6, "harita-kaydirildi", () -> foto(mc));
			adim(10.8, "harita-kapat", () -> KczClient.LOG.info("KCZ TEST: sag tik tutuldu={}", EscKamera.fareTusu(1, 1)));
			adim(12.4, "vitrine-dondu", () -> foto(mc));
			adim(12.6, "foto-dugmesi", EscKamera::fotoCek);
			adim(13.4, "foto-sonra", () -> foto(mc));
			adim(14.0, "vitrin-kapat", () -> Uyum.ekranAc(null));
			son = 15.5;
		}
		adim(son, "bitir", mc::stop);
		ClientTickEvents.END_CLIENT_TICK.register(OyunTesti::tik);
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
						m.invoke(null, mc, ekran);
						KczClient.LOG.info("KCZ TEST: yeni dünya ekranı açıldı");
						break;
					}
				}
			} else if (dunyaAdimi == 1 && ekran != null && ekran.getClass().getSimpleName().equals("CreateWorldScreen")) {
				for (var w : Uyum.ekranParcalari(ekran)) {
					if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
							&& t.getKey().equals("selectWorld.create")) {
						dunyaAdimi = 2;
						var m = net.minecraft.client.gui.components.AbstractButton.class.getMethod("onPress");
						m.invoke(w);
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
