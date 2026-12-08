package com.kcz.client;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonPrimitive;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * KCZ Kayıt menüsü (F9; tuşu bu menüden değiştirilir). Solda geçmiş kaydı ayarları (kaydet/menü tuşu,
 * geriye ne kadar, kalite, FPS, boyut, oyun sesi, mikrofon, arkadaşların sesi), sağda son klipler.
 * Ayarlar launcher'daki klip kaydı ayarlarıdır: köprüyle gider (Klip.ayarla), launcher'da da aynı anda değişir.
 * Sesli sohbet menüsüyle (SesEkrani) aynı görünüm.
 */
public class KayitEkrani extends KczEkranTabani {
	private final Screen onceki;
	private final long acilis = System.currentTimeMillis();
	private long sonKare = 0;

	private record Alan(String id, int x, int y, int w, int h) {
		boolean icinde(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Alan> alanlar = new ArrayList<>();
	private String surukleyen = null;
	/** Tuşu değiştirilen: "klip" ya da "menu" (null: yok) */
	private String tusBekleyen = null;
	private int kaydir = 0;
	private final Map<String, Float> anim = new HashMap<>();
	private long sonKaydet = 0;

	private static final int BASLIK = 34;
	private int px, py, pw, ph;
	private int zemin, vurgu, kart, kartUstu, cizgi;
	private static final int YAZI = 0xFFF1F5F9, SOLUK = 0xFF9CA3AF, COK_SOLUK = 0xFF6B7280;
	private static final int YESIL = 0xFF4ADE80, KIRMIZI = 0xFFF87171, SARI = 0xFFFBBF24;

	public KayitEkrani(Screen onceki) {
		super(Component.literal(Dil.t("Kayıt")));
		this.onceki = onceki;
	}

	@Override
	public void onClose() {
		Uyum.ekranAc(this.onceki);
	}

	/** Ayarlar değiştirilebilir mi (launcher bağlı, bilgisayar Düşük seviyede değil) */
	private static boolean etkin() {
		return Klip.bagli() && !Klip.kilitli();
	}

	/* ---------- Girdi ---------- */

	private Alan bul(double x, double y) {
		for (int i = alanlar.size() - 1; i >= 0; i--) {
			if (alanlar.get(i).icinde(x, y)) return alanlar.get(i);
		}
		return null;
	}

	private Alan alan(String id) {
		for (Alan a : alanlar) {
			if (a.id().equals(id)) return a;
		}
		return null;
	}

	@Override
	protected boolean tikla(Fare e, boolean cift) {
		if (tusBekleyen != null) {
			int b = e.button();
			// Sol ve sağ tık olmaz (saldırma / koyma bozulur): vazgeçer. Orta tuş ve yan tuşlar olur.
			if (b == InputConstants.MOUSE_BUTTON_LEFT || b == InputConstants.MOUSE_BUTTON_RIGHT) tusAta(null);
			else tusAta(InputConstants.Type.MOUSE.getOrCreate(b));
			return true;
		}
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.tikla(e, cift);
		Alan al = bul(e.x(), e.y());
		if (al == null) return super.tikla(e, cift);
		String id = al.id();
		var mc = this.minecraft;
		boolean sag = e.x() >= al.x() + al.w() / 2.0;
		// Her zaman çalışanlar
		switch (id) {
			case "kapat" -> {
				onClose();
				return true;
			}
			case "tus:klip" -> {
				tusBekleyen = "klip";
				return ses();
			}
			case "tus:menu" -> {
				tusBekleyen = "menu";
				return ses();
			}
			case "klasorAc" -> {
				Klip.istek(mc, "klip_klasor", null);
				return ses();
			}
			case "tekrarlar" -> {
				Screen s = com.kcz.client.surum.TekrarKopru.ekran(this);
				if (s != null) Uyum.ekranAc(s);
				return ses();
			}
			default -> {
			}
		}
		if (id.startsWith("goster:")) {
			if (Klip.istek(mc, "klip_goster", id.substring(7))) Arkadaslar.bildir(mc, "KCZ", Dil.t("Klip launcher'da açılıyor…"));
			return ses();
		}
		if (id.startsWith("klasor:")) {
			Klip.istek(mc, "klip_klasor", id.substring(7));
			return ses();
		}
		if (id.equals("simdi")) {
			long simdi = System.currentTimeMillis();
			if (simdi - sonKaydet > 1500 && Klip.dogru("calisiyor")) {
				sonKaydet = simdi;
				if (Klip.istek(mc, "klip", null)) Arkadaslar.bildir(mc, "KCZ", Dil.t("Klip kaydediliyor…"));
			}
			return ses();
		}
		if (!etkin()) return true;
		switch (id) {
			case "ana" -> Klip.ayarla(mc, "acik", "klip", !Klip.dogru("acik"));
			case "oyunSes" -> Klip.ayarla(mc, "oyunSes", "klipSes", !Klip.dogru("oyunSes"));
			case "mikAcik" -> Klip.ayarla(mc, "mikAcik", "klipMik", !Klip.dogru("mikAcik"));
			case "arkadas" -> Klip.ayarla(mc, "arkadas", "klipArkadas", !Klip.dogru("arkadas"));
			case "mikCihaz" -> Klip.ayarla(mc, "mikCihaz", "klipMikCihaz", cihazAdim(Klip.yazi("mikCihaz"), sag));
			default -> {
				if (id.startsWith("sure:")) Klip.ayarla(mc, "sure", "klipSure", Integer.parseInt(id.substring(5)));
				else if (id.startsWith("kalite:")) Klip.ayarla(mc, "kalite", "klipKalite", id.substring(7));
				else if (id.startsWith("fps:")) Klip.ayarla(mc, "fps", "klipFps", Integer.parseInt(id.substring(4)));
				else if (id.startsWith("boyut:")) Klip.ayarla(mc, "boyutAyar", "klipBoyut", id.substring(6));
				else if (id.startsWith("surgu:")) {
					surukleyen = id;
					surguAyarla(al, e.x());
					return true;
				} else return super.tikla(e, cift);
			}
		}
		return ses();
	}

	private boolean ses() {
		this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
				.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.35f));
		return true;
	}

	@Override
	protected boolean surukle(Fare e, double dx, double dy) {
		if (surukleyen != null) {
			Alan al = alan(surukleyen);
			if (al != null) surguAyarla(al, e.x());
			return true;
		}
		return super.surukle(e, dx, dy);
	}

	@Override
	protected boolean birak(Fare e) {
		if (surukleyen != null) {
			surguGonder(surukleyen);
			surukleyen = null;
			return true;
		}
		return super.birak(e);
	}

	@Override
	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		Alan al = bul(x, y);
		if (al != null && al.id().startsWith("surgu:") && etkin()) {
			String k = kopruAdi(al.id());
			float v = (float) Klip.sayi(k, 1) / 2f;
			surguDegeri(al.id(), Math.max(0f, Math.min(1f, v + (float) Math.signum(dikey) * 0.025f)));
			surguGonder(al.id());
			return true;
		}
		Alan liste = alan("liste");
		if (liste != null && liste.icinde(x, y)) {
			kaydir = Math.max(0, kaydir - (int) Math.signum(dikey));
			return true;
		}
		return super.tekerlek(x, y, yatay, dikey);
	}

	@Override
	protected boolean tusBas(Tus t) {
		if (tusBekleyen != null) {
			tusAta(t.key() == InputConstants.KEY_ESCAPE ? null : t.girdi());
			return true;
		}
		if (t.eslesir(KczClient.KAYIT_MENU)) {
			onClose();
			return true;
		}
		if (t.eslesir(KczClient.KLIP)) {
			// Menü açıkken de F8 kaydeder
			KczClient.klipKaydet(this.minecraft);
			return true;
		}
		return super.tusBas(t);
	}

	/** Kaydet ya da menü tuşunu değiştir (oyunun Kontroller ayarına da kaydedilir) */
	private void tusAta(InputConstants.Key tus) {
		String hangi = tusBekleyen;
		tusBekleyen = null;
		if (tus == null || hangi == null) return;
		KeyMapping k = "menu".equals(hangi) ? KczClient.KAYIT_MENU : KczClient.KLIP;
		k.setKey(tus);
		KeyMapping.resetMapping();
		this.minecraft.options.save();
	}

	private static String kopruAdi(String surguId) {
		return surguId.equals("surgu:mik") ? "mikSeviye" : "oyunSeviye";
	}

	private void surguAyarla(Alan al, double mx) {
		float v = (float) ((mx - al.x()) / Math.max(1, al.w()));
		surguDegeri(al.id(), Math.max(0f, Math.min(1f, v)));
	}

	/** Sürüklerken sadece menüde değişir */
	private void surguDegeri(String id, float v) {
		Klip.yerel(kopruAdi(id), new JsonPrimitive(miknatis(v * 2f)));
	}

	/** Bırakınca launcher'a gider */
	private void surguGonder(String id) {
		String k = kopruAdi(id);
		Klip.ayarla(this.minecraft, k, k.equals("mikSeviye") ? "klipMikSes" : "klipOyunSes", (float) Klip.sayi(k, 1));
	}

	private static float miknatis(float x) {
		if (Math.abs(x - 1f) < 0.06f) return 1f;
		return Math.max(0f, Math.min(2f, Math.round(x * 20f) / 20f));
	}

	/** Mikrofon seçimi: "" (varsayılan) + launcher'ın listesi, ileri/geri döner */
	private static String cihazAdim(String simdi, boolean ileri) {
		List<String> idler = new ArrayList<>();
		idler.add("");
		for (Klip.Mikrofon m : Klip.mikler()) idler.add(m.id());
		int i = Math.max(0, idler.indexOf(simdi));
		return idler.get((i + (ileri ? 1 : idler.size() - 1)) % idler.size());
	}

	private static String cihazAdi(String id) {
		if (id == null || id.isEmpty()) return Dil.t("Varsayılan mikrofon");
		for (Klip.Mikrofon m : Klip.mikler()) {
			if (m.id().equals(id)) return m.ad();
		}
		return Dil.t("Seçili mikrofon takılı değil");
	}

	/* ---------- Çizim ---------- */

	@Override
	protected void ciz(Ciz g, int mx, int my, float delta) {
		super.ciz(g, mx, my, delta);
		alanlar.clear();
		Ayar a = Ayar.get();
		long simdi = System.currentTimeMillis();
		float dt = sonKare == 0 ? 0 : Math.min(0.1f, (simdi - sonKare) / 1000f);
		sonKare = simdi;
		zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		kart = Ayar.ac(zemin, 0.05f);
		kartUstu = Ayar.ac(zemin, 0.10f);
		cizgi = Ayar.ac(zemin, 0.07f);

		pw = Math.min(480, this.width - 12);
		ph = Math.min(248, this.height - 10);
		px = (this.width - pw) / 2;
		py = Math.max(5, (this.height - ph) / 2);

		float acil = Math.min(1, (simdi - acilis) / 160f);
		g.fill(0, 0, this.width, this.height, alfa(0, 0.42f * acil));
		for (int i = 3; i >= 1; i--) kutu(g, px - i, py - i + 2, pw + i * 2, ph + i * 2, alfa(0, 0.10f));
		kutu(g, px - 1, py - 1, pw + 2, ph + 2, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.18f));
		kutu(g, px, py, pw, ph, zemin);
		g.fillGradient(px + 1, py + 1, px + pw - 1, py + BASLIK, karistir(zemin, vurgu, 0.16f), zemin);
		g.fill(px + 1, py + BASLIK, px + pw - 1, py + BASLIK + 1, cizgi);

		baslik(g, mx, my, dt, simdi);

		int ic = 10;
		int solX = px + ic, solW = (int) ((pw - ic * 3) * 0.54f);
		int sagX = solX + solW + ic, sagW = px + pw - ic - sagX;
		int govdeY = py + BASLIK + 8;
		solSutun(g, solX, govdeY, solW, mx, my, dt, simdi);
		g.fill(sagX - ic / 2, govdeY, sagX - ic / 2 + 1, py + ph - 8, cizgi);
		sagSutun(g, sagX, govdeY, sagW, py + ph - 8 - govdeY, mx, my);
	}

	private void baslik(Ciz g, int mx, int my, float dt, long simdi) {
		int lx = px + 10, ly = py + (BASLIK - 18) / 2;
		kutu(g, lx, ly, 18, 18, vurgu);
		// Kayıt simgesi: içi dolu daire (kayıttayken yanıp söner)
		boolean kayitta = Klip.bagli() && Klip.dogru("calisiyor");
		int nokta = kayitta ? alfa(0xEF4444, 0.75f + 0.25f * (float) Math.sin(simdi / 260.0)) : Ayar.ustYazi(vurgu);
		daire(g, lx + 9, ly + 9, 5, nokta);
		g.text(this.font, Dil.t("Kayıt"), lx + 26, ly + 1, YAZI, false);
		String[] d = durum();
		int renk = (int) Long.parseLong(d[1], 16);
		kutu(g, lx + 26, ly + 12, 4, 4, renk);
		kucukYazi(g, sigdir(d[0], (int) ((pw - 190) / 0.75f)), lx + 33, ly + 12, SOLUK);

		String kapat = Dil.t("kapat");
		int escW = this.font.width(Dil.t("Esc")) + 8;
		int ex = (int) (px + pw - 10 - this.font.width(kapat) * 0.75f - 5 - escW), ey = py + (BASLIK - 14) / 2;
		Alan k = ekle("kapat", ex, ey, (int) (escW + 5 + this.font.width(kapat) * 0.75f), 14);
		boolean kUst = k.icinde(mx, my);
		kutu(g, ex, ey, escW, 14, Ayar.ac(zemin, kUst ? 0.24f : 0.16f));
		kutu(g, ex + 1, ey + 1, escW - 2, 11, Ayar.ac(zemin, 0.07f));
		g.text(this.font, Dil.t("Esc"), ex + 4, ey + 3, kUst ? YAZI : SOLUK, false);
		kucukYazi(g, kapat, ex + escW + 5, ey + 4, COK_SOLUK);

		// Geçmiş kaydı ana anahtarı
		boolean acik = Klip.dogru("acik") && !Klip.kilitli();
		String yazi = Dil.t("Geçmiş kaydı");
		int sw = 24, sh = 12;
		int sx = ex - 14 - sw, sy = py + (BASLIK - sh) / 2;
		int yw = this.font.width(yazi);
		Alan ana = ekle("ana", sx - yw - 6, sy - 2, yw + 6 + sw, sh + 4);
		boolean ust = ana.icinde(mx, my) && etkin();
		g.text(this.font, yazi, sx - yw - 6, sy + 2, acik || ust ? YAZI : SOLUK, false);
		anahtarCiz(g, "ana", sx, sy, sw, sh, acik, ust, dt, etkin());
	}

	/** {yazı, renk(hex)} */
	private String[] durum() {
		if (!Arkadaslar.bagli()) return new String[] { Dil.t("Launcher bağlı değil · KCZ Launcher açık olmalı"), "FFFBBF24" };
		if (!Klip.bagli()) return new String[] { Dil.t("Launcher'ı güncelle · bu sürüm Kayıt menüsünü bilmiyor"), "FFFBBF24" };
		if (!Klip.dogru("destek")) return new String[] { Dil.t("Klip kaydı şimdilik sadece Windows'ta var"), "FF6B7280" };
		if ("dusuk".equals(Klip.seviye())) return new String[] { Dil.t("Bu bilgisayar Düşük seviyede · geçmiş kaydı kapalı"), "FF6B7280" };
		if (Klip.dogru("indiriliyor"))
			return new String[] { Dil.t("Kayıt aracı indiriliyor… %{n}").replace("{n}", String.valueOf((int) Klip.sayi("yuzde", 0))), "FFFBBF24" };
		if (!Klip.dogru("acik")) return new String[] { Dil.t("Kapalı · açınca son anlar hep tutulur"), "FF6B7280" };
		if (Klip.dogru("calisiyor")) {
			String kod = Klip.yazi("kodlayici");
			String boyut = Klip.yazi("boyut");
			String m = Dil.t("Kaydediyor") + (kod.isEmpty() ? "" : " · " + Dil.t(kod)) + (boyut.isEmpty() ? "" : " · " + boyut);
			return new String[] { m, "FFEF4444" };
		}
		String h = Klip.yazi("hata");
		if (!h.isEmpty()) return new String[] { h, "FFFBBF24" };
		return new String[] { Dil.t("Başlıyor…"), "FFFBBF24" };
	}

	private void solSutun(Ciz g, int x, int y, int w, int mx, int my, float dt, long simdi) {
		boolean e = etkin();
		// --- Geçmiş ---
		int sure = (int) Klip.sayi("sure", 30);
		bolum(g, Dil.t("GEÇMİŞ"), Dil.t("{tus} ile son {n} sn kaydedilir").replace("{tus}", KczClient.KLIP.getTranslatedKeyMessage().getString())
				.replace("{n}", String.valueOf(sure)), SOLUK, x, y, w);
		y += 11;
		int yarim = (w - 6) / 2;
		tusSatiri(g, "tus:klip", Dil.t("Kaydet"), KczClient.KLIP, x, y, yarim, mx, my, simdi);
		tusSatiri(g, "tus:menu", Dil.t("Menü"), KczClient.KAYIT_MENU, x + yarim + 6, y, w - yarim - 6, mx, my, simdi);
		y += 14 + 5;
		boolean yuksek = "yuksek".equals(Klip.seviye());
		String[] sureler = yuksek ? new String[] { "15", "30", "60", "120" } : new String[] { "15", "30", "60" };
		String[] sureYazi = new String[sureler.length];
		for (int i = 0; i < sureler.length; i++) sureYazi[i] = sureler[i] + Dil.t(" sn");
		secimSatiri(g, "sure", Dil.t("Geriye"), sureler, sureYazi, String.valueOf(sure), x, y, w, mx, my, dt, e);
		y += 16 + 7;

		// --- Görüntü ---
		bolum(g, Dil.t("GÖRÜNTÜ"), "", SOLUK, x, y, w);
		y += 11;
		secimSatiri(g, "kalite", Dil.t("Kalite"), new String[] { "kucuk", "normal", "yuksek" },
				new String[] { Dil.t("Küçük"), Dil.t("Normal"), Dil.t("Yüksek") }, Klip.yazi("kalite"), x, y, w, mx, my, dt, e);
		y += 16 + 4;
		// Boyut seçenekleri sığsın (Ekran / 1080p / 720p), kalan yer FPS'in
		int blw = this.font.width(Dil.t("Boyut")) + 6;
		int bw = blw + 4 + 3 * (Math.max(this.font.width(Dil.t("Ekran")), this.font.width("1080p")) + 8);
		int fw = Math.max(this.font.width(Dil.t("FPS")) + 6 + 4 + 2 * 20, w - 8 - bw);
		// Dar ekranda "p" düşer (1080 / 720)
		boolean dar = ((w - fw - 8) - blw - 4) / 3 - 2 < this.font.width("1080p");
		secimSatiri(g, "fps", Dil.t("FPS"), new String[] { "30", "60" }, new String[] { "30", "60" }, String.valueOf((int) Klip.sayi("fps", 60)),
				x, y, fw, mx, my, dt, e);
		secimSatiri(g, "boyut", Dil.t("Boyut"), new String[] { "ekran", "1080", "720" },
				new String[] { Dil.t("Ekran"), dar ? "1080" : "1080p", dar ? "720" : "720p" }, Klip.yazi("boyutAyar"), x + fw + 8, y, w - fw - 8, mx, my,
				dt, e);
		y += 16 + 7;

		// --- Ses ---
		bolum(g, Dil.t("SES"), "", SOLUK, x, y, w);
		y += 11;
		sesSatiri(g, "oyunSes", "surgu:oyun", Ses.HOPARLOR, Dil.t("Oyun sesi"), Klip.dogru("oyunSes"), (float) Klip.sayi("oyunSeviye", 1), x, y, w, mx, my,
				dt, e);
		y += 12 + 4;
		boolean mik = Klip.dogru("mikAcik");
		sesSatiri(g, "mikAcik", "surgu:mik", Ses.MIK, Dil.t("Mikrofon"), mik, (float) Klip.sayi("mikSeviye", 1), x, y, w, mx, my, dt, e);
		y += 12 + 4;
		if (mik) {
			cihazSatiri(g, "mikCihaz", Ses.MIK, cihazAdi(Klip.yazi("mikCihaz")), x, y, w, 14, mx, my, e);
			y += 14 + 4;
		}
		kucukAnahtar(g, "arkadas", Dil.t("Arkadaşların sesi (KCZ sesli sohbet)"), Klip.dogru("arkadas"), x, y, w, mx, my, dt, e);
	}

	private void sagSutun(Ciz g, int x, int y, int w, int h, int mx, int my) {
		List<Klip.Bilgi> l = Klip.sonKlipler();
		bolum(g, Dil.t("SON KLİPLER"), "", SOLUK, x, y, w);
		int ly = y + 11;
		int altH = 18;
		int lh = h - 11 - altH - 5;
		kutu(g, x, ly, w, lh, cizgi);
		kutu(g, x + 1, ly + 1, w - 2, lh - 2, Ayar.ac(zemin, 0.02f));
		ekle("liste", x, ly, w, lh);
		if (l.isEmpty()) {
			String m1 = Dil.t("Henüz klip yok");
			String key = KczClient.KLIP.getTranslatedKeyMessage().getString();
			String m2 = Dil.t("Bir şey olunca {tus} tuşuna bas: son anlar kaydedilir").replace("{tus}", key);
			List<String> satirlar = sar(m2, (int) ((w - 16) / 0.75f));
			int cy = ly + lh / 2 - 6 - satirlar.size() * 4;
			g.centeredText(this.font, m1, x + w / 2, cy, SOLUK);
			for (int i = 0; i < satirlar.size(); i++) {
				float sw = this.font.width(satirlar.get(i)) * 0.75f;
				kucukYazi(g, satirlar.get(i), x + (w - sw) / 2f, cy + 12 + i * 8, COK_SOLUK);
			}
		} else {
			int sh = 26, sigan = Math.max(1, (lh - 4) / sh);
			kaydir = Math.max(0, Math.min(kaydir, l.size() - sigan));
			g.enableScissor(x + 1, ly + 1, x + w - 1, ly + lh - 1);
			for (int i = kaydir; i < l.size() && i < kaydir + sigan; i++) {
				klipSatiri(g, l.get(i), x + 3, ly + 3 + (i - kaydir) * sh, w - 6, sh - 2, mx, my);
			}
			g.disableScissor();
		}
		// Alt düğmeler: şimdi kaydet + klasör
		int by = ly + lh + 5;
		String klasor = Dil.t("Klasör");
		int kw = this.font.width(klasor) + 14;
		boolean kayitta = Klip.bagli() && Klip.dogru("calisiyor");
		int sure = (int) Klip.sayi("sure", 30);
		// 3D tekrarlar (launcher'da "Oyun kaydı" açıksa)
		int tw = 0;
		if (com.kcz.client.surum.TekrarKopru.acik()) {
			String tekrar = Dil.t("Tekrarlar");
			tw = this.font.width(tekrar) + 14;
			dugme(g, "tekrarlar", tekrar, x + w - kw - 4 - tw, by, tw, altH, mx, my, true, false);
			tw += 4;
		}
		dugme(g, "simdi", Dil.t("Son {n} sn'yi kaydet").replace("{n}", String.valueOf(sure)), x, by, w - kw - 4 - tw, altH, mx, my, kayitta, true);
		dugme(g, "klasorAc", klasor, x + w - kw, by, kw, altH, mx, my, Klip.bagli(), false);
	}

	private void klipSatiri(Ciz g, Klip.Bilgi k, int x, int y, int w, int h, int mx, int my) {
		boolean ust = mx >= x && mx < x + w && my >= y && my < y + h;
		kutu(g, x, y, w, h, ust ? kartUstu : kart);
		// Oynat simgesi
		kutu(g, x + 4, y + 5, 14, 14, Ayar.ac(zemin, 0.12f));
		ucgen(g, x + 9, y + 8, 7, ust ? 0xFFFFFFFF : 0xFFD1D5DB);
		// Sağda: Düzenle (launcher) ve Klasör
		String duz = Dil.t("Düzenle"), kl = Dil.t("Klasör");
		float dw = this.font.width(duz) * 0.75f + 8, kw = this.font.width(kl) * 0.75f + 8;
		int kx = (int) (x + w - 4 - kw), dx = (int) (kx - 3 - dw), cy = y + (h - 11) / 2;
		cip(g, "goster:" + k.ad(), duz, dx, cy, (int) dw, 11, mx, my);
		cip(g, "klasor:" + k.ad(), kl, kx, cy, (int) kw, 11, mx, my);
		int metinW = dx - 6 - (x + 22);
		g.text(this.font, sigdir(zamanYazi(k.zaman()), metinW), x + 22, y + 3, YAZI, false);
		kucukYazi(g, sigdir(sureYazi(k.sure()) + " · " + boyutYazi(k.boyut()), (int) (metinW / 0.75f)), x + 22, y + 14, COK_SOLUK);
	}

	/* ---------- Parçalar ---------- */

	private Alan ekle(String id, int x, int y, int w, int h) {
		Alan a = new Alan(id, x, y, w, h);
		alanlar.add(a);
		return a;
	}

	private float animle(String ad, float hedef, float dt) {
		float m = anim.getOrDefault(ad, hedef);
		m += (hedef - m) * Math.min(1, dt * 16);
		anim.put(ad, m);
		return m;
	}

	private void bolum(Ciz g, String ad, String sag, int sagRenk, int x, int y, int w) {
		kucukYazi(g, ad, x, y + 1, COK_SOLUK);
		if (sag != null && !sag.isEmpty()) {
			String s = sigdir(sag, (int) ((w - this.font.width(ad) * 0.75f - 10) / 0.75f));
			kucukYazi(g, s, x + w - this.font.width(s) * 0.75f, y + 1, sagRenk);
		}
	}

	/** "Kaydet [F8]" gibi: etiket + tuş kapağı (tıklayınca yeni tuş beklenir) */
	private void tusSatiri(Ciz g, String id, String ad, KeyMapping tus, int x, int y, int w, int mx, int my, long simdi) {
		boolean bekliyor = id.equals("tus:" + tusBekleyen);
		g.text(this.font, ad, x, y + 3, YAZI, false);
		String t = bekliyor ? Dil.t("Bir tuşa bas") : tus.getTranslatedKeyMessage().getString();
		int lw = this.font.width(ad) + 6;
		int tw = Math.min(w - lw, this.font.width(t) + 14);
		t = sigdir(t, tw - 10);
		Alan ta = ekle(id, x + w - tw, y, tw, 14);
		boolean ust = ta.icinde(mx, my);
		int z = bekliyor ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.35f + 0.25f * (float) Math.sin(simdi / 180.0))
				: ust ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.3f) : Ayar.ac(zemin, 0.14f);
		kutu(g, ta.x(), ta.y(), ta.w(), ta.h(), z);
		g.fill(ta.x() + 1, ta.y() + ta.h() - 2, ta.x() + ta.w() - 1, ta.y() + ta.h() - 1, alfa(0, 0.35f));
		g.text(this.font, t, ta.x() + (ta.w() - this.font.width(t)) / 2, y + 3, ust || bekliyor ? YAZI : vurgu, false);
	}

	/** Etiket + kayan seçim (15/30/60 sn, Küçük/Normal/Yüksek…) */
	private void secimSatiri(Ciz g, String id, String ad, String[] degerler, String[] yazilar, String secili, int x, int y, int w, int mx, int my,
			float dt, boolean e) {
		int sh = 16;
		int lw = this.font.width(ad) + 6;
		g.text(this.font, ad, x, y + 4, e ? YAZI : SOLUK, false);
		int sx = x + lw, swd = w - lw;
		kutu(g, sx, y, swd, sh, cizgi);
		kutu(g, sx + 1, y + 1, swd - 2, sh - 2, Ayar.ac(zemin, 0.02f));
		int n = degerler.length;
		int idx = -1;
		for (int i = 0; i < n; i++) if (degerler[i].equals(secili)) idx = i;
		float dw = (swd - 4) / (float) n;
		if (idx >= 0) {
			float m = animle("sec:" + id, idx, dt);
			kutu(g, sx + 2 + (int) (dw * m), y + 2, (int) dw, sh - 4, e ? karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.38f) : Ayar.ac(zemin, 0.10f));
		}
		for (int i = 0; i < n; i++) {
			int bx = sx + 2 + (int) (dw * i);
			Alan al = ekle(id + ":" + degerler[i], bx, y, (int) dw, sh);
			boolean ust = e && al.icinde(mx, my);
			String t = sigdir(yazilar[i], (int) dw - 2);
			g.text(this.font, t, bx + ((int) dw - this.font.width(t)) / 2, y + 4, i == idx || ust ? YAZI : SOLUK, false);
		}
	}

	/** Anahtar + simge + ad + ses sürgüsü + yüzde */
	private void sesSatiri(Ciz g, String id, String surguId, int ikon, String ad, boolean acik, float seviye, int x, int y, int w, int mx, int my,
			float dt, boolean e) {
		Alan al = ekle(id, x, y - 1, this.font.width(ad) + 38, 13);
		boolean ust = e && al.icinde(mx, my);
		anahtarCiz(g, id, x, y + 1, 18, 10, acik, ust, dt, e);
		g.text(this.font, Ses.simge(ikon, acik ? 0xFFFFFF : 0x9CA3AF), x + 22, y + 2, 0xFFFFFFFF, false);
		g.text(this.font, ad, x + 37, y + 2, acik || ust ? YAZI : SOLUK, false);
		String yuzde = yuzde(seviye);
		int dw = this.font.width("%200") + 2;
		g.text(this.font, yuzde, x + w - this.font.width(yuzde), y + 2, seviye == 1f ? SOLUK : vurgu, false);
		int sx = x + 37 + Math.max(this.font.width(Dil.t("Oyun sesi")), this.font.width(Dil.t("Mikrofon"))) + 10;
		surguCiz(g, surguId, sx, y + 3, w - (sx - x) - dw - 6, seviye / 2f, mx, my, e && acik);
	}

	private void surguCiz(Ciz g, String id, int x, int y, int w, float v, int mx, int my, boolean etkin) {
		Alan al = ekle(id, x - 3, y - 3, w + 6, 12);
		boolean ust = (al.icinde(mx, my) || id.equals(surukleyen)) && etkin;
		kutu(g, x, y + 2, w, 3, Ayar.ac(zemin, 0.16f));
		int dolu = (int) (w * Math.max(0, Math.min(1, v)));
		if (dolu > 0) g.fill(x, y + 2, x + dolu, y + 5, etkin ? vurgu : COK_SOLUK);
		g.fill(x + w / 2, y + 1, x + w / 2 + 1, y + 6, alfa(0xFFFFFF, 0.25f));
		kutu(g, x + dolu - 2, y, 5, 7, ust ? 0xFFFFFFFF : etkin ? 0xFFE5E7EB : 0xFF9CA3AF);
	}

	private void cihazSatiri(Ciz g, String id, int ikon, String ad, int x, int y, int w, int h, int mx, int my, boolean e) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = e && al.icinde(mx, my);
		kutu(g, x, y, w, h, ust ? karistir(Ayar.ac(zemin, 0.12f), vurgu, 0.4f) : cizgi);
		kutu(g, x + 1, y + 1, w - 2, h - 2, ust ? kartUstu : kart);
		g.text(this.font, Ses.simge(ikon, ust ? 0xFFFFFF : 0x9CA3AF), x + 3, y + (h - 8) / 2 + 1, 0xFFFFFFFF, false);
		int ox = x + 18;
		g.text(this.font, "‹", ox, y + (h - 8) / 2, ust ? YAZI : COK_SOLUK, false);
		g.text(this.font, "›", x + w - 9, y + (h - 8) / 2, ust ? YAZI : COK_SOLUK, false);
		g.text(this.font, sigdir(ad, w - 18 - 30), ox + 10, y + (h - 8) / 2, ust ? YAZI : 0xFFD1D5DB, false);
	}

	private void anahtarCiz(Ciz g, String id, int x, int y, int w, int h, boolean acik, boolean ust, float dt, boolean e) {
		float m = animle("a:" + id, acik ? 1f : 0f, dt);
		int zeminR = karistir(ust ? 0xFF4A505A : 0xFF3A3F48, e ? vurgu : 0xFF6B7280, m);
		kutu(g, x, y, w, h, e ? zeminR : alfa(zeminR, 0.5f));
		int d = h - 2;
		kutu(g, x + 1 + (int) ((w - d - 2) * m), y + 1, d, d, karistir(0xFFD1D5DB, Ayar.ustYazi(vurgu), m));
	}

	private void kucukAnahtar(Ciz g, String id, String yazi, boolean acik, int x, int y, int w, int mx, int my, float dt, boolean e) {
		Alan al = ekle(id, x, y, w, 12);
		boolean ust = e && al.icinde(mx, my);
		kucukYazi(g, sigdir(yazi, (int) ((w - 22) / 0.75f)), x, y + 3, acik || ust ? YAZI : SOLUK);
		anahtarCiz(g, id, x + w - 18, y + 1, 18, 10, acik, ust, dt, e);
	}

	private void dugme(Ciz g, String id, String yazi, int x, int y, int w, int h, int mx, int my, boolean etkin, boolean birincil) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = etkin && al.icinde(mx, my);
		int z = birincil && etkin ? karistir(Ayar.ac(zemin, 0.10f), vurgu, ust ? 0.75f : 0.55f) : ust ? kartUstu : Ayar.ac(zemin, 0.12f);
		kutu(g, x, y, w, h, z);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, alfa(0, 0.3f));
		String t = sigdir(yazi, w - 8);
		int renk = !etkin ? COK_SOLUK : birincil ? Ayar.ustYazi(vurgu) : ust ? YAZI : SOLUK;
		g.text(this.font, t, x + (w - this.font.width(t)) / 2, y + (h - 8) / 2, renk, false);
	}

	private void cip(Ciz g, String id, String yazi, int x, int y, int w, int h, int mx, int my) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = al.icinde(mx, my);
		kutu(g, x, y, w, h, ust ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.45f) : Ayar.ac(zemin, 0.13f));
		kucukYazi(g, yazi, x + 4, y + 3, ust ? YAZI : SOLUK);
	}

	/* ---------- Biçimler ---------- */

	private static String zamanYazi(long ms) {
		LocalDateTime z = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), ZoneId.systemDefault());
		String saat = String.format("%02d:%02d", z.getHour(), z.getMinute());
		LocalDate bugun = LocalDate.now();
		if (z.toLocalDate().equals(bugun)) return saat;
		if (z.toLocalDate().equals(bugun.minusDays(1))) return Dil.t("dün") + " " + saat;
		return String.format("%02d.%02d %s", z.getDayOfMonth(), z.getMonthValue(), saat);
	}

	private static String sureYazi(double sn) {
		int s = (int) Math.round(Math.max(0, sn));
		return s / 60 + ":" + String.format("%02d", s % 60);
	}

	private static String boyutYazi(long b) {
		double mb = b / 1048576.0;
		return mb >= 1024 ? String.format("%.1f GB", mb / 1024) : Math.max(1, Math.round(mb)) + " MB";
	}

	private static String yuzde(float v) {
		int n = Math.round(v * 100);
		return "tr".equals(Ayar.get().dil) || "az".equals(Ayar.get().dil) ? "%" + n : n + "%";
	}

	/** Kelimelerden satırlara böl (en çok 3 satır) */
	private List<String> sar(String m, int maks) {
		List<String> l = new ArrayList<>();
		String satir = "";
		for (String k : m.split(" ")) {
			String aday = satir.isEmpty() ? k : satir + " " + k;
			if (this.font.width(aday) <= maks || satir.isEmpty()) satir = aday;
			else {
				l.add(satir);
				satir = k;
			}
		}
		if (!satir.isEmpty()) l.add(satir);
		while (l.size() > 3) l.remove(l.size() - 1);
		for (int i = 0; i < l.size(); i++) l.set(i, sigdir(l.get(i), maks));
		return l;
	}

	private String sigdir(String m, int maks) {
		if (m == null) return "";
		if (this.font.width(m) <= maks) return m;
		while (m.length() > 1 && this.font.width(m + "...") > maks) m = m.substring(0, m.length() - 1);
		return m.stripTrailing() + "...";
	}

	private void kucukYazi(Ciz g, String m, float x, float y, int renk) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(this.font, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	private static void kutu(Ciz g, int x, int y, int w, int h, int renk) {
		if (w < 3 || h < 3) {
			g.fill(x, y, x + w, y + h, renk);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, renk);
		g.fill(x, y + 1, x + 1, y + h - 1, renk);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, renk);
	}

	/** Piksel daire (yatay şeritlerle) */
	private static void daire(Ciz g, int cx, int cy, int r, int renk) {
		for (int dy = -r; dy <= r; dy++) {
			int dx = (int) Math.round(Math.sqrt(r * r - dy * dy + 0.5));
			g.fill(cx - dx, cy + dy, cx + dx, cy + dy + 1, renk);
		}
	}

	/** Sağa bakan oynat üçgeni */
	private static void ucgen(Ciz g, int x, int y, int h, int renk) {
		for (int i = 0; i < h; i++) {
			int uz = Math.min(i, h - 1 - i) + 1;
			g.fill(x, y + i, x + uz, y + i + 1, renk);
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
