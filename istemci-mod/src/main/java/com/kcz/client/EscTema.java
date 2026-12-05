package com.kcz.client;

import com.kcz.client.surum.Uyum;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.kcz.client.surum.Ciz;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.kcz.client.surum.KczWidgetTabani;
import net.minecraft.network.chat.contents.TranslatableContents;

import net.fabricmc.fabric.api.client.screen.v1.Screens;

/**
 * KCZ Esc menüsü: solda sade bir panel (her temada; renkler launcher temasından). Esc kamerası açıksa
 * karakter sağda görünür. Başlıklar Exo 2, düğmeler Montserrat (assets/kcz-client/font/esc_*.json).
 * Oyunun kendi düğmeleri yerinde kalır (tıklama, klavye, ipuçları onlarla çalışır), sadece panele dizilir
 * ve görünmez yapılır; görünüşü en üstteki Cizici çizer (KczEkrani ile aynı yöntem).
 */
final class EscTema {
	private EscTema() {
	}

	static boolean aktif() {
		return Ayar.get().escTasarim;
	}

	/** Yazı tipleri (Exo 2 başlık, Montserrat yazı / ince): assets/kcz-client/font/<ad>.json */
	private static final String BASLIK = "esc_baslik";
	private static final String YAZI = "esc_yazi";
	private static final String INCE = "esc_ince";

	/** Yazı tipi açıksa yazıyı o yazı tipiyle, değilse oyunun yazısıyla */
	static Component yz(String s, String f) {
		Component c = Component.literal(s == null ? "" : s);
		return Ayar.get().yaziTipi ? Uyum.yaziTipi(c.copy(), f) : c;
	}

	private enum Tur { DON, KCZ, ARKADAS, LAUNCHER, AYAR, BASARIM, ISTATISTIK, DUNYA, EKSTRA, CIP, HESAP, KES, FOTO, HARITA, POZ }

	private static final class Satir {
		final AbstractWidget w;
		final Tur tur;
		String yazi;
		String[] ikon;
		/** Kurulurken görünür müydü (sığmayan simge düğmeleri gizli kalır) */
		boolean gorunur = true;
		/** Üstüne gelme animasyonu (0..1, yumuşak) ve üstüne gelindiği an (ışık geçişi için) */
		float h = 0f;
		long hBas = 0L;
		/** Poz seçeneği: hangi poz ve seçili olma animasyonu (0..1) */
		String poz;
		float sec = 0f;

		Satir(AbstractWidget w, Tur tur, String yazi, String[] ikon) {
			this.w = w;
			this.tur = tur;
			this.yazi = yazi;
			this.ikon = ikon;
		}
	}

	/** Tema renkleri */
	private record Stil(int panel, int kenar, int yazi, int soluk, int hover, int v1, int v2, int v3, int vurguYazi, int cip, int karart) {
	}

	private static Stil stil(String t) {
		return switch (t) {
			case "sinema" -> new Stil(0, 0, 0xFFFFF7ED, 0xFFD9BBA6, 0x1FFF7A1A, 0xFFFF7A1A, 0xFFFF7A1A, 0xFFFF9A4D, 0xFF1A0D05, 0xFF241430, 0xD80A0614);
			case "gece" -> new Stil(0xD80C0C30, 0x55C4B5FD, 0xFFEEF2FF, 0xFFA5B4FC, 0x3A7C3AED, 0xFF06B6D4, 0xFF7C3AED, 0xFFDB2777, 0xFFFFFFFF, 0xFF17174A, 0xA004061A);
			case "cam" -> new Stil(0xC4141A24, 0x40FFFFFF, 0xFFF8FAFC, 0xFFA9B6C8, 0x22FFFFFF, 0xFFF7797D, 0xFFFBD786, 0xFFC6FFDD, 0xFF0B0A10, 0xFF1E2532, 0x96060810);
			default -> temadan();
		};
	}

	/** Diğer temalar (gri, siyah, end, nether, dünya, performans, sade): launcher'ın tema renklerinden */
	private static Stil temadan() {
		Ayar.Tema m = Ayar.get().tema;
		int zemin = Ayar.renk(m.zemin, 0xFF, 0xFF232328);
		int zemin2 = Ayar.renk(m.zemin2, 0xFF, 0xFF0D0D10);
		int vurgu = Ayar.renk(m.vurgu, 0xFF, 0xFFA1A1AA);
		int panel = alfa(karistir(zemin, zemin2, 0.55f), 0.88f);
		return new Stil(panel, 0x30FFFFFF, 0xFFF8FAFC, 0xFFA9B6C8, 0x22FFFFFF, vurgu, Ayar.ac(vurgu, 0.18f), Ayar.ac(vurgu, 0.36f),
				Ayar.ustYazi(vurgu), alfa(Ayar.ac(zemin, 0.07f), 0.95f), 0x96060810);
	}

	// 7x7 simgeler ('o' dolu)
	private static final String[] I_OYNA = { "o......", "ooo....", "ooooo..", "ooooooo", "ooooo..", "ooo....", "o......" };
	private static final String[] I_KCZ = { "o...oo.", "o..oo..", "o.oo...", "ooo....", "o.oo...", "o..oo..", "o...oo." };
	private static final String[] I_ARKADAS = { ".o...o.", "ooo.ooo", ".o...o.", ".......", "ooo.ooo", "ooo.ooo", "ooo.ooo" };
	private static final String[] I_AYAR = { "..o.o..", ".ooooo.", "oo...oo", ".o...o.", "oo...oo", ".ooooo.", "..o.o.." };
	private static final String[] I_BASARIM = { "ooooooo", "ooooooo", ".ooooo.", "..ooo..", "...o...", "..ooo..", ".ooooo." };
	private static final String[] I_ISTAT = { "......o", "....o.o", "....o.o", "..o.o.o", "..o.o.o", "o.o.o.o", "o.o.o.o" };
	private static final String[] I_DUNYA = { "..ooo..", ".o.o.o.", "ooooooo", "o..o..o", "ooooooo", ".o.o.o.", "..ooo.." };
	private static final String[] I_NOKTA = { ".......", ".......", ".......", "oo.o.oo", ".......", ".......", "......." };
	private static final String[] I_BAYRAK = { "oooooo.", "oooooo.", "oooooo.", "o......", "o......", "o......", "o......" };
	private static final String[] I_HESAP = { "..ooo..", "..ooo..", "..ooo..", ".......", ".ooooo.", "ooooooo", "ooooooo" };
	private static final String[] I_KES = { "oooo...", "o..o...", "o..o.o.", "o..oooo", "o..o.o.", "o..o...", "oooo..." };
	/** Pencere: launcher'ı aç */
	private static final String[] I_LAUNCHER = { "ooooooo", "ooooooo", "o.....o", "o.....o", "o.....o", "o.....o", "ooooooo" };
	/** Fotoğraf makinesi */
	private static final String[] I_FOTO = { "..ooo..", "ooooooo", "oo...oo", "o..o..o", "oo...oo", "ooooooo", "......." };
	/** Harita: konum iğnesi */
	private static final String[] I_HARITA = { "..ooo..", ".o...o.", ".o.o.o.", ".o...o.", "..o.o..", "...o...", "......." };
	/** Pusula oku (kuzey) */
	private static final String[] I_KUZEY = { "...o...", "..ooo..", ".ooooo.", "ooooooo", "...o...", "...o...", "...o..." };
	/** Poz: el sallayan çöp adam */
	private static final String[] I_POZ = { "...o..o", "..ooo.o", ".o.o.o.", "o..o...", "...o...", "..o.o..", ".o...o." };
	/** Satırın sağında üstüne gelince çıkan küçük ok (3x5) */
	private static final String[] I_SAG = { "o..", ".o.", "..o", ".o.", "o.." };

	/** Panelin sağ kenarı (ekran genişliğinin oranı) ve son çizildiği an: Esc kamerası karakteri bunun sağına alır */
	private static float panelSag = 0f;
	private static long panelSagAn = 0L;

	/** Panel az önce çizildiyse sağ kenarının oranı (0..1), değilse -1 */
	static float panelSagOrani() {
		return System.currentTimeMillis() - panelSagAn < 250 ? panelSag : -1f;
	}

	/** İmleç Esc panelinin ya da görünen bir düğmenin üstünde mi (GUI pikseli): değilse fareyle kamera çevrilir */
	static boolean fareUstunde(PauseScreen ekran, double gx, double gy) {
		for (AbstractWidget w : Uyum.ekranParcalari(ekran)) {
			if (w instanceof Cizici c) {
				if (gx >= c.px && gx < c.px + c.pw && gy >= c.py && gy < c.py + c.ph) return true;
			} else if (w.visible && w.isMouseOver(gx, gy)) {
				return true;
			}
		}
		return false;
	}

	private static String anahtar(Component c) {
		return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : null;
	}

	/** PauseScreen.init'ten sonra: düğmeleri panele diz, kendi düğmelerimizi ekle, en üste çiziciyi koy */
	static boolean kur(Minecraft mc, PauseScreen ekran, int gen, int yuk) {
		List<AbstractWidget> ws = Uyum.ekranParcalari(ekran);
		String[] cikis = Uyum.cikisAnahtarlari();
		String kes1 = cikis[0], kes2 = cikis[1];
		Satir don = null, kes = null, basarim = null, istat = null, ayar = null;
		List<Satir> dunya = new ArrayList<>(), ekstra = new ArrayList<>(), cipler = new ArrayList<>();
		List<AbstractWidget> gizle = new ArrayList<>();
		for (AbstractWidget w : new ArrayList<>(ws)) {
			if (w instanceof StringWidget) {
				gizle.add(w); // "Oyun Menüsü" başlığı: kendimiz yazıyoruz
				continue;
			}
			if (!(w instanceof AbstractButton b) || !w.visible) continue;
			String k = anahtar(b.getMessage());
			String yazi = b.getMessage().getString();
			if ("menu.sendFeedback".equals(k) || "menu.reportBugs".equals(k)) {
				gizle.add(w); // sade: geri bildirim ve hata bildirme Mojang sitesine gider
			} else if ("menu.returnToGame".equals(k)) {
				don = new Satir(w, Tur.DON, Dil.t("Oyuna dön"), I_OYNA);
			} else if ("gui.advancements".equals(k)) {
				basarim = new Satir(w, Tur.BASARIM, Dil.t("Başarımlar"), I_BASARIM);
			} else if ("gui.stats".equals(k)) {
				istat = new Satir(w, Tur.ISTATISTIK, Dil.t("İstatistik"), I_ISTAT);
			} else if ("menu.options".equals(k)) {
				ayar = new Satir(w, Tur.AYAR, Dil.t("Ayarlar"), I_AYAR);
			} else if ("options.worldOptions.button".equals(k)) {
				dunya.add(new Satir(w, Tur.DUNYA, Dil.t("Dünya ayarları"), I_DUNYA));
			} else if ("menu.multiplayerOptions.button".equals(k)) {
				dunya.add(new Satir(w, Tur.DUNYA, Dil.t("Çok oyunculu"), I_DUNYA));
			} else if ("menu.shareToLan".equals(k)) {
				dunya.add(new Satir(w, Tur.DUNYA, Dil.t("LAN'a aç"), I_DUNYA));
			} else if (k != null && (k.equals(kes1) || k.equals(kes2))) {
				// Oyunun uzun yazısı ("Kaydet ve Ana Menüye Dön") panele sığmıyordu: kısa ve net
				kes = new Satir(w, Tur.KES, mc.isLocalServer() ? Dil.t("Kaydet ve çık") : Dil.t("Sunucudan çık"), I_KES);
			} else if (Uyum.simgeDugmesi(w)) {
				// Oyuncu bildir, Minecraft arkadaşları vb.: küçük simge düğmesi (ipucu yazısı oyunun kendisi)
				cipler.add(new Satir(w, Tur.CIP, "", "menu.playerReporting".equals(k) ? I_BAYRAK : I_ARKADAS));
			} else {
				// Sunucunun özel düğmeleri, başka modların düğmeleri: kendi yazısıyla satır
				ekstra.add(new Satir(w, Tur.EKSTRA, yazi, I_NOKTA));
			}
		}
		if (don == null) return false; // beklenmeyen Esc ekranı: dokunma, eski düğmeler gelsin
		for (AbstractWidget w : gizle) w.visible = false;

		// Bizim düğmeler (yazısız; görünüşü çizici verir)
		Satir kcz = new Satir(Button.builder(Component.empty(), b -> Uyum.ekranAc(KczEkrani.sekmeyle(ekran, false))).build(),
				Tur.KCZ, Dil.t("KCZ Menü"), I_KCZ);
		Satir ark = new Satir(Button.builder(Component.empty(), b -> Uyum.ekranAc(KczEkrani.sekmeyle(ekran, true))).build(),
				Tur.ARKADAS, Dil.t("Arkadaşlar"), I_ARKADAS);
		Satir hesap = new Satir(Button.builder(Component.empty(), b -> Uyum.ekranAc(new HesapEkrani(ekran))).build(),
				Tur.HESAP, mc.getUser().getName(), I_HESAP);
		// Launcher'ı aç (uyuyorsa uyanır): oyundayken galeriye, arkadaşlara bakmak için
		Satir launcher = new Satir(Button.builder(Component.empty(), b -> {
			com.google.gson.JsonObject o = new com.google.gson.JsonObject();
			o.addProperty("tur", "launcher_ac");
			if (Arkadaslar.istekBirak(mc, o)) Arkadaslar.bildir(mc, "KCZ", Dil.t("Launcher açılıyor…"));
		}).build(), Tur.LAUNCHER, Dil.t("Launcher'ı aç"), I_LAUNCHER);
		ws.add(kcz.w);
		ws.add(ark.w);
		ws.add(launcher.w);
		ws.add(hesap.w);
		// Esc kamerası açıksa: Fotoğraf (panel gizlenir, karakter objektife bakar) ve Harita (tepeden)
		boolean kamera = !"kapali".equals(EscKamera.stil());
		Satir foto = null, harita = null;
		// Karakter pozu: Selam / Otur / Dans (seçiliye tekrar basınca normale döner)
		List<Satir> pozlar = new ArrayList<>();
		if (kamera) {
			foto = new Satir(Button.builder(Component.empty(), b -> EscKamera.fotoCek()).build(), Tur.FOTO, Dil.t("Fotoğraf"), I_FOTO);
			harita = new Satir(Button.builder(Component.empty(), b -> EscKamera.haritaDugmesi()).build(), Tur.HARITA, Dil.t("Harita"), I_HARITA);
			ws.add(foto.w);
			ws.add(harita.w);
			for (String p : Poz.POZLAR) {
				Satir s = new Satir(Button.builder(Component.empty(), b -> Poz.sec(p)).build(), Tur.POZ, Poz.ad(p), I_POZ);
				s.poz = p;
				s.sec = p.equals(Poz.secili()) ? 1f : 0f;
				pozlar.add(s);
				ws.add(s.w);
			}
		}

		// Sıra: Oyuna dön | KCZ Menü, Arkadaşlar, Launcher, Ayarlar, Başarımlar+İstatistik, dünya, ekstra | hesap + simgeler | çıkış
		List<Satir> liste = new ArrayList<>();
		liste.add(kcz);
		liste.add(ark);
		liste.add(launcher);
		if (ayar != null) liste.add(ayar);
		liste.addAll(dunya);
		liste.addAll(ekstra);
		boolean ciftSatir = basarim != null || istat != null;

		String t = Ayar.get().tema.ad;
		boolean sinema = "sinema".equals(t);
		int pad = 11, bas = sinema ? 50 : 40, buyuk = 24, ara = 3, satirH = 19;
		int satirSayisi = liste.size() + (ciftSatir ? 1 : 0) + (kamera ? 2 : 0);
		// Sığmazsa sırayla küçült: satırlar, "Oyuna dön", aralıklar, başlık (sinema şeritleri de hesaba katılır)
		int serit = sinema ? Math.max(12, yuk / 16) : 0;
		int alan = yuk - 10 - 2 * serit;
		while (panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi) > alan && satirH > 14) satirH--;
		while (panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi) > alan && buyuk > 18) buyuk--;
		if (panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi) > alan) ara = 2;
		while (panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi) > alan && bas > (sinema ? 36 : 30)) bas--;
		while (panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi) > alan && pad > 7) pad--;
		int ph = panelBoyu(pad, bas, buyuk, ara, satirH, satirSayisi);
		int pw = Math.max(182, Math.min(222, (int) (gen * 0.34f)));
		pw = Math.min(pw, gen - 20);
		int px = sinema ? 22 : 16;
		int py = Math.max(4 + serit, (yuk - ph) / 2);

		int x = px + pad, w = pw - pad * 2, y = py + pad + bas;
		yerlestir(don.w, x, y, w, buyuk);
		y += buyuk + 7;
		for (Satir s : liste) {
			yerlestir(s.w, x, y, w, satirH);
			y += satirH + ara;
		}
		if (ciftSatir) {
			int yarim = (w - ara) / 2;
			if (basarim != null && istat != null) {
				yerlestir(basarim.w, x, y, yarim, satirH);
				yerlestir(istat.w, x + yarim + ara, y, w - yarim - ara, satirH);
			} else {
				yerlestir((basarim != null ? basarim : istat).w, x, y, w, satirH);
			}
			y += satirH + ara;
		}
		if (kamera) {
			int yarim = (w - ara) / 2;
			yerlestir(foto.w, x, y, yarim, satirH);
			yerlestir(harita.w, x + yarim + ara, y, w - yarim - ara, satirH);
			y += satirH + ara;
			// Poz sırası: solda simge + "Poz" (çizici yazar), sağda eşit seçenekler
			int etiket = pozEtiketi(mc.font);
			int n = pozlar.size(), sx = x + etiket;
			int sw = (w - etiket - (n - 1) * 2) / n;
			for (int i = 0; i < n; i++) {
				yerlestir(pozlar.get(i).w, sx, y, i == n - 1 ? x + w - sx : sw, satirH);
				sx += sw + 2;
			}
			y += satirH + ara;
		}
		y += 7 - ara;
		// Alt sıra: hesap (kalan genişlik) + simge düğmeleri
		int cipW = satirH + 2;
		int hesapW = Math.max(60, w - cipler.size() * (cipW + ara));
		yerlestir(hesap.w, x, y, hesapW, satirH);
		int cx = x + hesapW + ara;
		for (Satir c : cipler) {
			if (cx + cipW > x + w) {
				c.w.visible = false;
				continue;
			}
			yerlestir(c.w, cx, y, cipW, satirH);
			cx += cipW + ara;
		}
		y += satirH + ara;
		if (kes != null) yerlestir(kes.w, x, y, w, satirH);

		List<Satir> hepsi = new ArrayList<>();
		hepsi.add(don);
		hepsi.addAll(liste);
		if (basarim != null) hepsi.add(basarim);
		if (istat != null) hepsi.add(istat);
		if (kamera) {
			hepsi.add(foto);
			hepsi.add(harita);
			hepsi.addAll(pozlar);
		}
		hepsi.add(hesap);
		hepsi.addAll(cipler);
		if (kes != null) hepsi.add(kes);
		for (Satir s : hepsi) {
			if (s.w instanceof AbstractButton b && s.tur != Tur.CIP) b.setMessage(Component.empty());
			s.w.setAlpha(0f);
			s.gorunur = s.w.visible;
		}
		ws.add(new Cizici(gen, yuk, px, py, pw, ph, pad, bas, t, hepsi));
		return true;
	}

	/** Panelin toplam yüksekliği: başlık + "Oyuna dön" + satırlar + hesap sırası + çıkış */
	private static int panelBoyu(int pad, int bas, int buyuk, int ara, int satirH, int satirSayisi) {
		return pad + bas + buyuk + 7 + satirSayisi * (satirH + ara) + 7 + satirH + ara + satirH + pad;
	}

	/** Poz sırasının solundaki simge + "Poz" yazısının genişliği */
	private static int pozEtiketi(Font font) {
		return Math.max(34, 5 + 7 + 5 + font.width(yz(Dil.t("Poz"), YAZI)) + 7);
	}

	private static void yerlestir(AbstractWidget w, int x, int y, int gen, int yuk) {
		w.setX(x);
		w.setY(y);
		Uyum.boyutVer(w, gen, yuk);
	}

	/** En üstte duran, tıklanmayan çizim katmanı */
	private static final class Cizici extends KczWidgetTabani {
		private final int px, py, pw, ph, pad, bas;
		private final String tema;
		private final Stil s;
		private final List<Satir> satirlar;
		private final long acilis = System.currentTimeMillis();
		/** Son karenin zamanı (üstüne gelme animasyonu kareden bağımsız aynı hızda) */
		private long son = acilis;
		/** Çizilen satırın görünürlüğü (açılışta satırlar sırayla gelir) */
		private float ra = 1f;

		/** Rengi o anki satır görünürlüğüyle çarp */
		private int al(int c) {
			return ra >= 0.999f ? c : alfa(c, (c >>> 24) / 255f * ra);
		}

		Cizici(int gen, int yuk, int px, int py, int pw, int ph, int pad, int bas, String tema, List<Satir> satirlar) {
			super(0, 0, gen, yuk);
			this.px = px;
			this.py = py;
			this.pw = pw;
			this.ph = ph;
			this.pad = pad;
			this.bas = bas;
			this.tema = tema;
			this.s = stil(tema);
			this.satirlar = satirlar;
			this.active = false;
		}

		@Override
		public boolean isMouseOver(double x, double y) {
			return false;
		}

		@Override
		protected void ciz(Ciz g, int mx, int my, float dt) {
			// Fotoğraf çekilirken hiçbir şey çizilmez (sadece dünya ve karakter)
			if (EscKamera.fotoGizli()) {
				EscKamera.fotoKaresi();
				return;
			}
			Minecraft mc = Minecraft.getInstance();
			Font font = mc.font;
			long simdi = System.currentTimeMillis();
			float gir = Math.min(1f, (simdi - acilis) / 240f);
			gir = 1 - (1 - gir) * (1 - gir) * (1 - gir);
			// Haritada panel sola kayıp kaybolur, karartma ve sinema şeritleri de söner
			float hg = EscKamera.haritaGorunur();
			int kay = (int) ((1 - gir) * -16) - (int) ((px + pw + 40) * hg);
			int gen = this.getWidth(), yuk = this.getHeight();
			boolean sinema = "sinema".equals(tema), gece = "gece".equals(tema);
			boolean haritaUygun = EscKamera.haritaUygun();
			panelSag = gen > 0 ? (px + pw) / (float) gen * (1 - hg) : 0f;
			panelSagAn = simdi;
			// Haritadayken panelin (görünmez) düğmeleri tıklanmasın, ipucu balonu çıkmasın
			for (Satir r : satirlar) r.w.visible = r.gorunur && hg < 0.5f;

			// Sol kenardan sağa doğru kararma (panelin arkası okunaklı olsun, sağdaki karakter net kalsın)
			int kararmaW = Math.min(gen, px + pw + 130);
			for (int i = 0; i < kararmaW && hg < 0.99f; i += 2) {
				float t = i / (float) kararmaW;
				float a = t < 0.45f ? 1f : 1f - (t - 0.45f) / 0.55f;
				g.fill(i, 0, i + 2, yuk, alfa(s.karart, (s.karart >>> 24) / 255f * a * a * gir * (1 - hg)));
			}
			if (sinema && hg < 0.99f) {
				// Sinema şeritleri
				int bant = Math.max(12, yuk / 16);
				g.fill(0, 0, gen, bant, alfa(0xFF000000, 0.94f * (1 - hg)));
				g.fill(0, yuk - bant, gen, yuk, alfa(0xFF000000, 0.94f * (1 - hg)));
			}

			g.pose().pushMatrix();
			g.pose().translate(kay, 0);

			// Panel: yumuşak gölge + zemin + ince kenar + üstte ışık çizgisi
			if (!sinema) {
				for (int i = 1; i <= 4; i++) kutu(g, px - i + 2, py - i + 4, pw + 2 * i - 4, ph + 2 * i - 4, alfa(0xFF000000, 0.07f));
				kutu(g, px, py, pw, ph, s.panel);
				cerceve(g, px, py, pw, ph, s.kenar);
				g.fill(px + 3, py + 1, px + pw - 3, py + 2, 0x1CFFFFFF);
			}
			if (gece) {
				// Neon kenar çizgisi: camgöbeği → mor → pembe
				int y0 = py + 10, y1 = py + ph - 10, orta = (y0 + y1) / 2;
				g.fillGradient(px - 2, y0, px + 2, orta, alfa(s.v1, 0.28f), alfa(s.v2, 0.28f));
				g.fillGradient(px - 2, orta, px + 2, y1, alfa(s.v2, 0.28f), alfa(s.v3, 0.28f));
				g.fillGradient(px - 1, y0, px + 1, orta, s.v1, s.v2);
				g.fillGradient(px - 1, orta, px + 1, y1, s.v2, s.v3);
			}

			// Başlık
			int bx = px + 11, by = py + pad;
			String sunucu = sunucuAdi(mc);
			if (sinema) {
				yazi(g, font, yz(Dil.t("OYUN DURDURULDU"), INCE), bx, by, s.v1, 1f);
				Component buyuk = yz(Dil.t("DURAKLATILDI"), BASLIK);
				// Alçak pencerede başlık alanı küçülür: büyük yazı da ona göre küçülür
				float olcek = Math.min(Math.min(1.5f, (bas - 23) / 16f), (pw - 22) / (float) Math.max(1, font.width(buyuk)));
				if (olcek >= 1f) {
					// Başlık yazı tipinin harfleri satırın 4 piksel üstünden başlar
					yazi(g, font, buyuk, bx, by + 12 + 4 * olcek, s.yazi, olcek);
					yazi(g, font, yz(kirp(font, sunucu, pw - 22, INCE), INCE), bx, by + 14 + 16 * olcek, s.soluk, 1f);
				} else {
					// Alçak pencere: büyük başlık küçülüp garip durmasın, hiç çizilmesin
					yazi(g, font, yz(kirp(font, sunucu, pw - 22, INCE), INCE), bx, by + 13, s.soluk, 1f);
				}
			} else {
				// Logo: renk geçişli kare + K
				yatay(g, bx, by, 16, 16, s.v1, s.v2, s.v3, true);
				Component k = yz("K", BASLIK);
				float ko = Ayar.get().yaziTipi ? 0.75f : 1f;
				yazi(g, font, k, bx + (16 - font.width(k) * ko) / 2f, by + (Ayar.get().yaziTipi ? 6.5f : 4f), s.vurguYazi, ko);
				Component baslik = yz(Dil.t("Oyun durduruldu"), BASLIK);
				float bo = Math.min(1f, (pw - 22 - 22) / (float) Math.max(1, font.width(baslik)));
				yazi(g, font, baslik, bx + 22, by + (Ayar.get().yaziTipi ? 4 * bo : 0), s.yazi, bo);
				yazi(g, font, yz(kirp(font, sunucu, pw - 44, INCE), INCE), bx + 22, by + 16, s.soluk, 1f);
			}

			// Bölüm ayırıcıları: "Oyuna dön"ün altında ve hesap sırasının üstünde, kenarlara doğru sönen ince çizgi
			for (Satir r : satirlar) {
				int cy = r.tur == Tur.DON ? r.w.getY() + r.w.getHeight() + 3 : r.tur == Tur.HESAP ? r.w.getY() - 4 : -1;
				if (cy >= 0 && r.gorunur) {
					int x0 = px + 11, x1 = px + pw - 11;
					yatay(g, x0, cy, x1 - x0, 1, 0x00FFFFFF, alfa(0xFFFFFFFF, 0.1f * gir), 0x00FFFFFF, false);
				}
			}

			// Satırlar: açılışta sırayla soldan kayarak gelir; üstüne gelince yumuşak geçiş
			// (zemin belirir, soldaki çizgi ortadan uzar, simge ve yazı hafifçe kayıp parlar, sağda ok çıkar)
			float dts = Math.min(0.1f, (simdi - son) / 1000f);
			son = simdi;
			int vurgu = sinema ? s.v1 : s.v2;
			int sira = 0;
			boolean pozEtiket = false;
			for (Satir r : satirlar) {
				AbstractWidget w = r.w;
				if (!r.gorunur) continue;
				float gi = Math.max(0f, Math.min(1f, (simdi - acilis - 50 - sira++ * 22) / 260f));
				gi = 1 - (1 - gi) * (1 - gi) * (1 - gi);
				boolean ust = w.active && w.isHoveredOrFocused() && hg < 0.5f;
				r.h += ((ust ? 1f : 0f) - r.h) * (1f - (float) Math.exp(-dts * 14));
				if (ust && r.hBas == 0L) r.hBas = simdi;
				else if (!ust) r.hBas = 0L;
				// Yazı saydamlığı çok düşükken eski sürümler yazıyı tam opak çizer: hiç çizme
				if (gi < 0.04f) continue;
				float t = r.h;
				ra = gi;
				g.pose().pushMatrix();
				g.pose().translate((1 - gi) * -10f, 0);
				int x = w.getX(), y = w.getY(), ww = w.getWidth(), h = w.getHeight();
				int ty = y + (h - 8) / 2;
				switch (r.tur) {
					case DON -> {
						float nabiz = gece ? (float) (0.5 + 0.5 * Math.sin(simdi / 420.0)) : 0f;
						if (gece) kutu(g, x - 2, y - 2, ww + 4, h + 4, al(alfa(s.v2, 0.18f + 0.22f * nabiz)));
						if (sinema) {
							kutu(g, x, y, ww, h, al(karistir(s.v1, Ayar.ac(s.v1, 0.16f), t)));
						} else {
							yatay(g, x, y, ww, h, al(karistir(s.v1, Ayar.ac(s.v1, 0.18f), t)), al(karistir(s.v2, Ayar.ac(s.v2, 0.18f), t)),
									al(karistir(s.v3, Ayar.ac(s.v3, 0.18f), t)), true);
						}
						g.fill(x + 1, y, x + ww - 1, y + 1, al(0x40FFFFFF));
						// Üstüne gelince soldan sağa ince bir ışık geçer
						if (r.hBas > 0L) {
							float p = (simdi - r.hBas) / 560f;
							if (p < 1f) {
								int bx0 = x + (int) ((ww + 28) * (1 - (1 - p) * (1 - p))) - 14;
								for (int i = 0; i < 14; i++) {
									int xx = bx0 + i;
									if (xx <= x || xx >= x + ww - 1) continue;
									g.fill(xx, y + 1, xx + 1, y + h - 1, al(alfa(0xFFFFFFFF, 0.3f * (1 - Math.abs(i - 6.5f) / 7f))));
								}
							}
						}
						Component c = yz(r.yazi, YAZI);
						int yw = font.width(c) + 12;
						int sx = x + (ww - yw) / 2;
						// Sağda "Esc" tuşu: bu düğmenin kısayolu
						Component esc = yz("Esc", INCE);
						int ew = font.width(esc) + 8;
						if (x + ww - ew - 6 > sx + yw + 6) {
							kutu(g, x + ww - ew - 5, y + (h - 11) / 2, ew, 11, al(alfa(0xFF000000, 0.18f)));
							g.text(font, esc, x + ww - ew - 1, y + (h - 11) / 2 + 2, al(alfa(s.vurguYazi, 0.75f)), false);
						}
						g.pose().pushMatrix();
						g.pose().translate(2f * t, 0);
						ikon(g, I_OYNA, sx, y + (h - 7) / 2, al(s.vurguYazi));
						g.pose().popMatrix();
						g.text(font, c, sx + 12, ty, al(s.vurguYazi), false);
					}
					case CIP -> {
						kutu(g, x, y, ww, h, al(karistir(s.cip, Ayar.ac(s.cip, 0.12f), t)));
						cerceve(g, x, y, ww, h, al(alfa(vurgu, 0.6f * t)));
						ikon(g, r.ikon, x + (ww - 7) / 2, y + (h - 7) / 2, al(w.active ? karistir(s.soluk, s.yazi, 0.6f + 0.4f * t) : alfa(s.soluk, 0.45f)));
					}
					case KES -> {
						if (t > 0.01f) kutu(g, x, y, ww, h, al(alfa(0xFFEF4444, 0.24f * t)));
						g.pose().pushMatrix();
						g.pose().translate(3f * t, 0);
						ikon(g, I_KES, x + 7, y + (h - 7) / 2, al(karistir(0xFFF87171, 0xFFFECACA, t)));
						g.text(font, yz(kirp(font, r.yazi, ww - 29, YAZI), YAZI), x + 20, ty, al(karistir(0xFFFCA5A5, 0xFFFEE2E2, t)), false);
						g.pose().popMatrix();
					}
					case HESAP -> {
						kutu(g, x, y, ww, h, al(karistir(s.cip, Ayar.ac(s.cip, 0.12f), t)));
						cerceve(g, x, y, ww, h, al(alfa(vurgu, 0.6f * t)));
						ikon(g, I_HESAP, x + 6, y + (h - 7) / 2, al(karistir(s.soluk, vurgu, t)));
						int renk = w.active ? karistir(karistir(s.yazi, s.soluk, 0.15f), 0xFFFFFFFF, t) : alfa(s.soluk, 0.5f);
						g.text(font, yz(kirp(font, r.yazi, ww - 24, YAZI), YAZI), x + 18, ty, al(renk), false);
					}
					case POZ -> {
						// Seçili poz vurgu rengiyle dolar (yumuşak); diğerleri üstüne gelince aydınlanır
						r.sec += ((r.poz.equals(Poz.secili()) ? 1f : 0f) - r.sec) * (1f - (float) Math.exp(-dts * 12));
						float sc = r.sec;
						if (!pozEtiket) {
							pozEtiket = true;
							int lx = px + pad;
							ikon(g, I_POZ, lx + 5, y + (h - 7) / 2, al(vurgu));
							g.text(font, yz(Dil.t("Poz"), YAZI), lx + 17, ty, al(s.soluk), false);
						}
						kutu(g, x, y, ww, h, al(karistir(karistir(s.cip, Ayar.ac(s.cip, 0.12f), t), s.v1, sc)));
						if (sc < 0.99f) cerceve(g, x, y, ww, h, al(alfa(vurgu, 0.6f * t * (1 - sc))));
						if (sc > 0.01f) g.fill(x + 1, y, x + ww - 1, y + 1, al(alfa(0xFFFFFFFF, 0.25f * sc)));
						Component c = yz(kirp(font, r.yazi, ww - 6, YAZI), YAZI);
						int renk = karistir(karistir(s.soluk, s.yazi, 0.5f + 0.5f * t), s.vurguYazi, sc);
						g.text(font, c, x + (ww - font.width(c)) / 2, ty, al(renk), false);
					}
					default -> {
						if (t > 0.01f) {
							// Zemin: sinemada soldan sağa sönen turuncu ışık, diğerlerinde yumuşak kutu
							if (sinema) yatay(g, x, y, ww, h, al(alfa(s.v1, 0.2f * t)), al(alfa(s.v1, 0.07f * t)), al(alfa(s.v1, 0f)), false);
							else kutu(g, x, y, ww, h, al(alfa(s.hover, (s.hover >>> 24) / 255f * t)));
							int bh = Math.round((h - 4) * t), by0 = y + (h - bh) / 2;
							if (bh > 0) {
								if (sinema) g.fill(x, by0, x + 2, by0 + bh, al(s.v1));
								else g.fillGradient(x, by0, x + 2, by0 + bh, al(s.v1), al(s.v3));
							}
						}
						// Harita: gökyüzü kapalıysa soluk (tıklanınca nedenini söyler)
						boolean soluk = !w.active || (r.tur == Tur.HARITA && !haritaUygun);
						int sag = r.tur == Tur.ARKADAS ? rozet(g, font, x + ww - 4, y, h) : 0;
						int ikonRenk = soluk ? alfa(s.soluk, 0.45f) : karistir(s.soluk, vurgu, t);
						int renk = soluk ? alfa(s.soluk, 0.5f) : karistir(karistir(s.yazi, s.soluk, 0.15f), 0xFFFFFFFF, t);
						// Yarım genişlikteki ikili satırlar (Başarımlar | İstatistik) daha sıkı: yazı sığsın
						boolean dar = ww < 90;
						g.pose().pushMatrix();
						g.pose().translate((dar ? 2f : 3f) * t, 0);
						ikon(g, r.ikon, x + (dar ? 5 : 7), y + (h - 7) / 2, al(ikonRenk));
						g.text(font, yz(kirp(font, r.yazi, ww - (dar ? 18 : 29) - sag, YAZI), YAZI), x + (dar ? 15 : 20), ty, al(renk), false);
						g.pose().popMatrix();
						// Geniş satırlarda sağda küçük ok
						if (sag == 0 && ww >= 90 && t > 0.02f && !soluk) {
							g.pose().pushMatrix();
							g.pose().translate(-4f * (1 - t), 0);
							ikon(g, I_SAG, x + ww - 10, y + (h - 5) / 2, al(alfa(vurgu, t)));
							g.pose().popMatrix();
						}
					}
				}
				g.pose().popMatrix();
			}
			ra = 1f;
			g.pose().popMatrix();

			// Sağ alt: FPS · ping · saat
			int ping = Hud.ping(mc);
			Component durum = yz(mc.getFps() + " FPS" + (ping >= 0 ? " · " + ping + " ms" : "") + " · "
					+ java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), INCE);
			int dw = font.width(durum);
			int dy = sinema ? yuk - Math.max(12, yuk / 16) / 2 - 4 : yuk - 14;
			if (!sinema || hg > 0.5f) kutu(g, gen - dw - 16, dy - 4, dw + 10, 15, alfa(s.cip, 0.75f));
			g.text(font, durum, gen - dw - 11, dy, sinema ? 0xFFD9BBA6 : s.soluk, false);

			if (hg > 0.02f) haritaUstu(g, font, gen, yuk, hg);

			// Altta, karakterin hizasında kısa yazı: fotoğraf kaydedildi > uyarı > "Sürükle: çevir..." ipucu
			int cx = hg > 0.5f ? gen / 2 : (int) ((panelSag + 1) / 2 * gen);
			String uyari = EscKamera.uyari();
			if (EscKamera.fotoYeni()) hap(g, font, Dil.t("Fotoğraf kaydedildi"), cx, yuk - 40, 1f, s.v1, s.vurguYazi);
			else if (uyari != null) hap(g, font, uyari, cx, yuk - 40, 1f, alfa(s.cip, 0.92f), 0xFFFCA5A5);
			else if (hg < 0.01f && EscKamera.ipucu() > 0.05f) {
				hap(g, font, Dil.t("Sürükle: çevir · Tekerlek: yakın / uzak / harita"), cx, yuk - 40, EscKamera.ipucu(), alfa(s.cip, 0.85f), s.soluk);
			}
			// Fotoğraf parlaması
			float fl = EscKamera.flas();
			if (fl > 0.02f) g.fill(0, 0, gen, yuk, alfa(0xFFFFFFFF, 0.75f * fl));
		}

		/** Haritanın üstü: pusula (kuzey yukarıda), karakterin yeri ve yönü, koordinat ve kısa yardım */
		private void haritaUstu(Ciz g, Font font, int gen, int yuk, float hg) {
			float a = Math.min(1f, (hg - 0.6f) / 0.4f);
			if (a < 0.05f) return;
			int cx = gen / 2;
			// Pusula: ok + "K" (kuzey) yan yana
			Component k = yz(Dil.t("K"), YAZI);
			int pw2 = 7 + 5 + font.width(k) + 14;
			kutu(g, cx - pw2 / 2, 6, pw2, 17, alfa(s.cip, 0.85f * a));
			ikon(g, I_KUZEY, cx - pw2 / 2 + 7, 11, alfa(s.v1, a));
			g.text(font, k, cx - pw2 / 2 + 7 + 7 + 5, 11, alfa(s.yazi, a), false);
			// Karakter: bakış yönünü gösteren ok (gölgeli)
			float[] p = EscKamera.haritaIsareti(gen, yuk);
			if (p != null) {
				float nabiz = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0));
				g.pose().pushMatrix();
				g.pose().translate(p[0], p[1]);
				kutu(g, -9, -9, 18, 18, alfa(s.v1, (0.12f + 0.16f * nabiz) * a));
				g.pose().rotate((float) (Math.PI + Math.toRadians(p[2])));
				ok(g, 7, alfa(0xFF000000, 0.6f * a), 1);
				ok(g, 6, alfa(s.v1, a), 0);
				g.pose().popMatrix();
			}
			// Altta: koordinat ve yardım
			int[] b = EscKamera.haritaBilgi();
			Component c1 = yz("X " + b[0] + "   Y " + b[1] + "   Z " + b[2] + "   ·   " + b[3] + Dil.t(" blok yukarıdan"), YAZI);
			Component c2 = yz(Dil.t("Sürükle: kaydır · Tekerlek: yakın / uzak · Sağ tık: geri"), INCE);
			int w = Math.max(font.width(c1), font.width(c2)) + 20;
			int by = yuk - 50;
			kutu(g, cx - w / 2, by, w, 30, alfa(s.cip, 0.88f * a));
			g.text(font, c1, cx - font.width(c1) / 2, by + 6, alfa(s.yazi, a), false);
			g.text(font, c2, cx - font.width(c2) / 2, by + 18, alfa(s.soluk, a), false);
		}

		/** Yukarı bakan ok (merkez 0,0): döndürülmüş pozda çizilir; kalin = gölge için 1 piksel geniş */
		private static void ok(Ciz g, int boy, int renk, int kalin) {
			for (int j = 0; j < 2 * boy; j++) {
				int yarim = j / 2 + kalin;
				int y = j - boy;
				if (j > boy * 1.3f) {
					// Okun altındaki çentik
					int bosluk = (int) (j - boy * 1.3f);
					g.fill(-yarim, y, -bosluk, y + 1, renk);
					g.fill(bosluk + 1, y, yarim + 1, y + 1, renk);
				} else {
					g.fill(-yarim, y, yarim + 1, y + 1, renk);
				}
			}
		}

		/** Ortalı küçük kutu yazı (a: saydamlık) */
		private void hap(Ciz g, Font font, String metin, int cx, int y, float a, int zemin, int yazi) {
			if (a < 0.05f) return;
			Component c = yz(metin, INCE);
			int w = font.width(c) + 16;
			int x = Math.max(4, Math.min(getWidth() - w - 4, cx - w / 2));
			kutu(g, x, y, w, 16, alfa(zemin, (zemin >>> 24) / 255f * a));
			g.text(font, c, x + 8, y + 4, alfa(yazi, a), false);
		}

		/** Arkadaşlar satırının sağındaki sayı: okunmamış mesaj, davet ya da çevrimiçi arkadaş */
		private int rozet(Ciz g, Font font, int sagX, int y, int h) {
			int mesaj = Arkadaslar.okunmamisToplam(), davet = Arkadaslar.davetler().size();
			long acik = Arkadaslar.liste().stream().filter(a -> a.cevrimici() || a.oyunda()).count();
			String r;
			int zemin, yazi;
			if (mesaj > 0 || davet > 0) {
				r = String.valueOf(mesaj > 0 ? mesaj : davet);
				zemin = s.v1;
				yazi = s.vurguYazi;
			} else if (acik > 0) {
				r = acik + " " + Dil.t("çevrimiçi");
				zemin = 0x3322C55E;
				yazi = 0xFF86EFAC;
			} else {
				return 0;
			}
			Component c = yz(r, INCE);
			int rw = font.width(c) + 8;
			kutu(g, sagX - rw, y + (h - 11) / 2, rw, 11, al(zemin));
			g.text(font, c, sagX - rw + 4, y + (h - 11) / 2 + 2, al(yazi), false);
			return rw + 4;
		}
	}

	private static String sunucuAdi(Minecraft mc) {
		if (mc.isLocalServer()) return Dil.t("Tek oyunculu dünya");
		ServerData d = mc.getCurrentServer();
		if (d == null) return "";
		return d.name != null && !d.name.isBlank() ? d.name : d.ip;
	}

	/** Yazı verilen genişliğe sığmazsa sonu "…" ile kısaltılır (seçili yazı tipine göre ölçülür) */
	private static String kirp(Font font, String s, int gen, String f) {
		if (s == null) return "";
		if (font.width(yz(s, f)) <= gen) return s;
		String k = s;
		while (!k.isEmpty() && font.width(yz(k + "…", f)) > gen) k = k.substring(0, k.length() - 1);
		return k + "…";
	}

	private static void yazi(Ciz g, Font font, Component m, float x, float y, int renk, float olcek) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(olcek, olcek);
		g.text(font, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	/** Köşeleri 1 piksel kesik dolu kutu (üst üste binmeden: saydam renkte de düzgün) */
	private static void kutu(Ciz g, int x, int y, int w, int h, int c) {
		if ((c >>> 24) == 0 || w < 3 || h < 3) return;
		g.fill(x + 1, y, x + w - 1, y + h, c);
		g.fill(x, y + 1, x + 1, y + h - 1, c);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
	}

	private static void cerceve(Ciz g, int x, int y, int w, int h, int c) {
		if ((c >>> 24) == 0) return;
		g.fill(x + 1, y, x + w - 1, y + 1, c);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
		g.fill(x, y + 1, x + 1, y + h - 1, c);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
	}

	/** Soldan sağa üç renkli geçiş (1 piksellik sütunlarla) */
	private static void yatay(Ciz g, int x, int y, int w, int h, int c1, int c2, int c3, boolean kose) {
		for (int i = 0; i < w; i++) {
			float t = w <= 1 ? 0 : i / (float) (w - 1);
			int c = t < 0.5f ? karistir(c1, c2, t * 2) : karistir(c2, c3, (t - 0.5f) * 2);
			int k = kose && (i == 0 || i == w - 1) ? 1 : 0;
			g.fill(x + i, y + k, x + i + 1, y + h - k, c);
		}
	}

	private static void ikon(Ciz g, String[] s, int x, int y, int renk) {
		for (int j = 0; j < s.length; j++) {
			for (int i = 0; i < s[j].length(); i++) {
				if (s[j].charAt(i) == 'o') g.fill(x + i, y + j, x + i + 1, y + j + 1, renk);
			}
		}
	}

	private static int karistir(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int aa = a >>> 24, ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
		int ba = b >>> 24, br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
		return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
	}

	private static int alfa(int renk, float a) {
		return ((int) (255 * Math.max(0, Math.min(1, a))) & 0xFF) << 24 | (renk & 0xFFFFFF);
	}
}
