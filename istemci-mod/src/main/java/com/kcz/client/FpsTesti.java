package com.kcz.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * KCZ Menü > Performans > FPS testi: oyun kendini ölçer ve öneri verir.
 * 1) Hazırlık 3 sn  2) Şu anki ayarlarla 12 sn ölçüm (karakter yavaşça 360° döner, her iki ölçüm aynı manzarayı görsün)
 * 3) Karşılaştırma: Düşük sistem kapalıysa açık haliyle (Güçlü sistem açıksa kapalı haliyle) 3 sn bekleme + 12 sn ölçüm
 * 4) Ayarlar ve bakış yönü geri alınır, sonuç 14 sn ekranda kalır. Hiçbir ayar kalıcı değişmez.
 */
public final class FpsTesti {
	private FpsTesti() {
	}

	private static final int HAZIRLIK = 60, OLCUM = 240, BEKLE = 60;

	private enum Asama { YOK, HAZIRLIK, OLCUM1, BEKLE, OLCUM2, SONUC }

	private static Asama asama = Asama.YOK;
	private static int sayac;
	private static float basYaw;
	/** "dusuk": düşük sistemi açarak dener · "guclu": güçlü sistemi kapatarak · "": karşılaştırma yok */
	private static String deneme = "";
	private static boolean eskiDusuk, eskiGuclu;
	private static final List<Double> kareler = new ArrayList<>();
	private static long sonKare;
	private static double[] sonuc1, sonuc2;
	private static long sonucBitis;
	/** Testin önerisi: KCZ Menü'deki satır 2 dakika "Öneriyi uygula" olur, tıklayınca uygulanır */
	private static Runnable oneri;
	private static long oneriBitis;

	public static boolean calisiyor() {
		return asama != Asama.YOK && asama != Asama.SONUC;
	}

	/** Menüdeki satırın sağındaki yazı */
	public static String durum() {
		return calisiyor() ? Dil.t("[ Ölçülüyor… ]") : oneriVar() ? Dil.t("[ Öneriyi uygula ]") : Dil.t("[ Başlat ]");
	}

	private static boolean oneriVar() {
		return oneri != null && System.currentTimeMillis() < oneriBitis;
	}

	public static void baslat() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || calisiyor()) return;
		if (oneriVar()) {
			oneri.run();
			oneri = null;
			Ayar.kaydet();
			return;
		}
		oneri = null;
		Ayar a = Ayar.get();
		eskiDusuk = a.dusukSistem;
		eskiGuclu = a.gucluSistem;
		deneme = a.gucluSistem ? "guclu" : !a.dusukSistem ? "dusuk" : "";
		basYaw = mc.player.getYRot();
		asama = Asama.HAZIRLIK;
		sayac = 0;
		sonuc1 = sonuc2 = null;
		Uyum.ekranAc(null);
	}

	/** Her kare (Olcum.kare'den): kare süresini kaydet */
	public static void kare() {
		long simdi = System.nanoTime();
		long once = sonKare;
		sonKare = simdi;
		if (asama != Asama.OLCUM1 && asama != Asama.OLCUM2) return;
		Minecraft mc = Minecraft.getInstance();
		if (once == 0 || Uyum.ekran() != null || !mc.isWindowActive() || mc.isPaused()) return;
		double ms = (simdi - once) / 1_000_000.0;
		if (ms > 0 && ms < 2000) kareler.add(ms);
	}

	public static void tick(Minecraft mc) {
		if (asama == Asama.YOK) return;
		if (asama == Asama.SONUC) {
			if (System.currentTimeMillis() > sonucBitis) asama = Asama.YOK;
			return;
		}
		if (mc.player == null || mc.level == null) { iptal(); return; }
		if (mc.isPaused()) return;
		sayac++;
		switch (asama) {
			case HAZIRLIK -> {
				if (sayac >= HAZIRLIK) gec(Asama.OLCUM1);
			}
			case OLCUM1 -> {
				don(mc, sayac / (float) OLCUM);
				if (sayac >= OLCUM) {
					sonuc1 = hesapla();
					if (deneme.isEmpty()) bitir(mc);
					else {
						Ayar a = Ayar.get();
						if ("dusuk".equals(deneme)) { a.dusukSistem = true; a.gucluSistem = false; }
						else a.gucluSistem = false;
						gec(Asama.BEKLE);
					}
				}
			}
			case BEKLE -> {
				don(mc, 0);
				if (sayac >= BEKLE) gec(Asama.OLCUM2);
			}
			case OLCUM2 -> {
				don(mc, sayac / (float) OLCUM);
				if (sayac >= OLCUM) {
					sonuc2 = hesapla();
					bitir(mc);
				}
			}
			default -> {
			}
		}
	}

	private static void gec(Asama a) {
		asama = a;
		sayac = 0;
		kareler.clear();
	}

	private static void don(Minecraft mc, float t) {
		float y = basYaw + t * 360f;
		mc.player.setYRot(y);
		mc.player.yRotO = y;
	}

	/** {ortalama FPS, en kötü %1 FPS} */
	private static double[] hesapla() {
		if (kareler.size() < 20) return new double[] { 0, 0 };
		double top = 0;
		for (double k : kareler) top += k;
		List<Double> s = new ArrayList<>(kareler);
		Collections.sort(s, Collections.reverseOrder());
		int n = Math.max(1, s.size() / 100);
		double kotu = 0;
		for (int i = 0; i < n; i++) kotu += s.get(i);
		return new double[] { 1000.0 * s.size() / top, 1000.0 * n / kotu };
	}

	private static void geriAl() {
		Ayar a = Ayar.get();
		a.dusukSistem = eskiDusuk;
		a.gucluSistem = eskiGuclu;
	}

	private static void bitir(Minecraft mc) {
		geriAl();
		if (mc.player != null) don(mc, 0);
		asama = Asama.SONUC;
		sonucBitis = System.currentTimeMillis() + 14000;
		kareler.clear();
		oneriBelirle(mc);
	}

	/** Sonuç yazılarıyla aynı karar: uygulanabilir bir öneri varsa sakla */
	private static void oneriBelirle(Minecraft mc) {
		oneri = null;
		if (sonuc1 == null || sonuc1[0] <= 0) return;
		Ayar a = Ayar.get();
		if (sonuc2 != null && sonuc2[0] > 0) {
			int fark = (int) Math.round((sonuc2[0] / sonuc1[0] - 1) * 100);
			if ("dusuk".equals(deneme) && (fark >= 15 || sonuc1[0] < 50 && fark >= 8)) oneri = () -> { a.dusukSistem = true; a.gucluSistem = false; };
			else if ("guclu".equals(deneme) && sonuc1[0] < 45 && fark >= 15) oneri = () -> a.gucluSistem = false;
		} else if (a.dusukSistem && sonuc1[0] < 40 && mc.options.renderDistance().get() > 4) {
			oneri = () -> {
				var op = Minecraft.getInstance().options;
				op.renderDistance().set(Math.max(4, op.renderDistance().get() - 2));
				op.save();
			};
		}
		if (oneri == null && sonuc1[0] >= 120 && !a.gucluSistem && !a.dusukSistem) oneri = () -> a.gucluSistem = true;
		oneriBitis = System.currentTimeMillis() + 120_000;
	}

	private static void iptal() {
		geriAl();
		asama = Asama.YOK;
		kareler.clear();
	}

	/* ---------- Ekranda ---------- */
	public static void ciz(Ciz g) {
		if (asama == Asama.YOK) return;
		Minecraft mc = Minecraft.getInstance();
		List<String> l = new ArrayList<>();
		l.add(Dil.t("FPS testi"));
		switch (asama) {
			case HAZIRLIK -> l.add(Dil.t("Hazırlanıyor… fareye dokunma"));
			case OLCUM1 -> l.add(Dil.t("Şu anki ayarlar ölçülüyor") + "  " + yuzde(sayac, OLCUM));
			case BEKLE, OLCUM2 -> l.add(("dusuk".equals(deneme) ? Dil.t("Düşük sistemle deneniyor") : Dil.t("Güçlü sistem kapalı deneniyor"))
					+ (asama == Asama.OLCUM2 ? "  " + yuzde(sayac, OLCUM) : ""));
			case SONUC -> sonucYazilari(l);
			default -> {
			}
		}
		int en = 0;
		for (String s : l) en = Math.max(en, mc.font.width(s));
		int w = en + 16, h = l.size() * 11 + 10, x = (g.guiWidth() - w) / 2, y = 34;
		g.fill(x, y, x + w, y + h, 0xD0101014);
		g.fill(x, y, x + w, y + 1, Ayar.renk(Ayar.get().tema.vurgu, 0xFF, 0xFFA1A1AA));
		for (int i = 0; i < l.size(); i++)
			g.text(mc.font, l.get(i), x + 8, y + 6 + i * 11, i == 0 ? Ayar.renk(Ayar.get().tema.vurgu, 0xFF, 0xFFA1A1AA) : 0xFFE8E8EC, false);
	}

	private static String yuzde(int s, int top) {
		int y = Mth.clamp(s * 100 / top, 0, 100);
		return "tr".equals(Ayar.get().dil) || "az".equals(Ayar.get().dil) ? "%" + y : y + "%";
	}

	private static String yuzdeYaz(int y) {
		return "tr".equals(Ayar.get().dil) || "az".equals(Ayar.get().dil) ? "%" + y : y + "%";
	}

	private static void sonucYazilari(List<String> l) {
		if (sonuc1 == null || sonuc1[0] <= 0) { l.add(Dil.t("Ölçülemedi (oyun duraklatıldı ya da arkadaydı)")); return; }
		l.add(Dil.t("Şu an: {f} FPS · en kötü anlarda {k}").replace("{f}", "" + Math.round(sonuc1[0])).replace("{k}", "" + Math.round(sonuc1[1])));
		if (sonuc2 != null && sonuc2[0] > 0) {
			int fark = (int) Math.round((sonuc2[0] / sonuc1[0] - 1) * 100);
			String ad = "dusuk".equals(deneme) ? Dil.t("Düşük sistemle") : Dil.t("Güçlü sistem kapalı");
			l.add(ad + ": " + Math.round(sonuc2[0]) + " FPS (" + (fark >= 0 ? "+" : "") + yuzdeYaz(fark) + ")");
			if ("dusuk".equals(deneme)) {
				if (fark >= 15 || sonuc1[0] < 50 && fark >= 8) l.add(Dil.t("Öneri: Düşük sistemi aç (Performans sekmesi)"));
				else l.add(Dil.t("Düşük sistem pek fark etmiyor, ayarların iyi"));
			} else {
				if (sonuc1[0] < 45 && fark >= 15) l.add(Dil.t("Öneri: Güçlü sistemi kapat, oyun daha akıcı olur"));
				else l.add(Dil.t("Güçlü sistem sana uygun, açık kalabilir"));
			}
		} else if (Ayar.get().dusukSistem) {
			l.add(sonuc1[0] < 40 ? Dil.t("Öneri: görüş mesafesini düşür") : Dil.t("Zaten en hafif ayardasın"));
		}
		if (sonuc1[0] >= 120 && !Ayar.get().gucluSistem && !Ayar.get().dusukSistem) l.add(Dil.t("Bilgisayarın güçlü: Güçlü sistemi deneyebilirsin"));
		if (oneriVar()) l.add(Dil.t("Tek tıkla uygula: KCZ Menü > Performans > FPS testi"));
	}
}
