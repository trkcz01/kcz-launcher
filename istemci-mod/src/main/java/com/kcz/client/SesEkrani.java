package com.kcz.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;

/**
 * KCZ sesli sohbet ayarları (V tuşu ya da KCZ Menü > Eklentiler > KCZ sesli sohbet ⋮).
 * Solda mikrofon (bas-konuş / sesle aç, canlı seviye ve eşik, ses, cihaz) ve hoparlör; sağda yakındaki
 * KÇZ oyuncuları (durum, kişi başı ses, susturma). Ayarlar kcz-ses.json ile hemen launcher'a gider.
 */
public class SesEkrani extends KczEkranTabani {
	private final Screen onceki;
	private final long acilis = System.currentTimeMillis();
	private long sonKare = 0;

	/** Tıklanabilir bölge (her karede çizimle birlikte yeniden kurulur) */
	private record Alan(String id, int x, int y, int w, int h) {
		boolean icinde(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	/** Sağdaki listenin bir satırı */
	private record Kisi(String uuid, String ad, double mesafe, Ses.Kisi ses) {
	}

	private final List<Alan> alanlar = new ArrayList<>();
	private String surukleyen = null;
	private boolean tusBekleniyor = false;
	private int kaydir = 0;
	private float gorunenMik = 0f, tepeMik = 0f;
	private long tepeZaman = 0;
	private final Map<String, Float> anim = new HashMap<>();

	private static final int BASLIK = 34;
	private int px, py, pw, ph;
	// Renkler (her karede temadan)
	private int zemin, vurgu, kart, kartUstu, cizgi;
	private static final int YAZI = 0xFFF1F5F9, SOLUK = 0xFF9CA3AF, COK_SOLUK = 0xFF6B7280;
	private static final int YESIL = 0xFF4ADE80, KIRMIZI = 0xFFF87171, SARI = 0xFFFBBF24;

	public SesEkrani(Screen onceki) {
		super(Component.literal(Dil.t("Sesli sohbet")));
		this.onceki = onceki;
	}

	@Override
	public void onClose() {
		Ayar.kaydet();
		Ses.deneme = false;
		Uyum.ekranAc(this.onceki);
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
		if (tusBekleniyor) {
			int b = e.button();
			// Sol ve sağ tık olmaz (saldırma / koyma bozulur): vazgeçer. Orta tuş ve yan tuşlar olur.
			if (b == InputConstants.MOUSE_BUTTON_LEFT || b == InputConstants.MOUSE_BUTTON_RIGHT) tusAta(null);
			else tusAta(InputConstants.Type.MOUSE.getOrCreate(b));
			return true;
		}
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.tikla(e, cift);
		Alan al = bul(e.x(), e.y());
		if (al == null) return super.tikla(e, cift);
		Ayar a = Ayar.get();
		String id = al.id();
		boolean sag = e.x() >= al.x() + al.w() / 2.0;
		switch (id) {
			case "kapat" -> {
				onClose();
				return true;
			}
			case "ana" -> a.yakinSes = !a.yakinSes;
			case "mod:bas" -> a.sesMod = "bas";
			case "mod:ses" -> a.sesMod = "ses";
			case "tus" -> tusBekleniyor = true;
			case "giris" -> a.girisCihaz = cihazAdim(Ses.girisler(), a.girisCihaz, sag);
			case "cikis" -> a.cikisCihaz = cihazAdim(Ses.cikislar(), a.cikisCihaz, sag);
			case "mikKapali" -> a.mikKapali = !a.mikKapali;
			case "sagir" -> a.sagir = !a.sagir;
			case "deneme" -> Ses.deneme = !Ses.deneme;
			case "arkadas" -> a.sesSadeceArkadas = !a.sesSadeceArkadas;
			case "simge" -> a.sesSimge = !a.sesSimge;
			default -> {
				if (id.startsWith("sustur:")) {
					String u = id.substring(7);
					if (!a.kisiSustur.remove(u)) a.kisiSustur.add(u);
				} else if (id.equals("esik") || id.startsWith("surgu:") || id.startsWith("kisi:")) {
					surukleyen = id;
					surguAyarla(al, e.x());
					return true;
				} else {
					return super.tikla(e, cift);
				}
			}
		}
		Ayar.kaydet();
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
			surukleyen = null;
			Ayar.kaydet();
			return true;
		}
		return super.birak(e);
	}

	@Override
	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		Alan al = bul(x, y);
		if (al != null && (al.id().equals("esik") || al.id().startsWith("surgu:") || al.id().startsWith("kisi:"))) {
			// Tekerlek: %5 adım (eşikte 1 dB)
			float adim = al.id().equals("esik") ? 1f / 60f : 0.025f;
			surguDegeri(al.id(), Math.max(0f, Math.min(1f, surguOku(al.id()) + (float) Math.signum(dikey) * adim)));
			Ayar.kaydet();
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
		if (tusBekleniyor) {
			tusAta(t.key() == InputConstants.KEY_ESCAPE ? null : t.girdi());
			return true;
		}
		if (t.eslesir(KczClient.SES_MENU)) {
			onClose();
			return true;
		}
		return super.tusBas(t);
	}

	/** Bas-konuş tuşunu değiştir (oyunun Kontroller ayarına da kaydedilir) */
	private void tusAta(InputConstants.Key tus) {
		tusBekleniyor = false;
		if (tus != null) {
			KczClient.KONUS.setKey(tus);
			KeyMapping.resetMapping();
			this.minecraft.options.save();
		}
	}

	private void surguAyarla(Alan al, double mx) {
		float v = (float) ((mx - al.x()) / Math.max(1, al.w()));
		surguDegeri(al.id(), Math.max(0f, Math.min(1f, v)));
	}

	/** Sürgünün 0..1 değeri */
	private float surguOku(String id) {
		Ayar a = Ayar.get();
		if (id.equals("esik")) return a.sesEsik;
		if (id.equals("surgu:mik")) return a.mikKazanc / 2f;
		if (id.equals("surgu:genel")) return a.genelSes / 2f;
		if (id.startsWith("kisi:")) return a.kisiSes.getOrDefault(id.substring(5), 1f) / 2f;
		return 0f;
	}

	private void surguDegeri(String id, float v) {
		Ayar a = Ayar.get();
		if (id.equals("esik")) a.sesEsik = Math.max(0.05f, Math.min(0.95f, v));
		else if (id.equals("surgu:mik")) a.mikKazanc = miknatis(v * 2f);
		else if (id.equals("surgu:genel")) a.genelSes = miknatis(v * 2f);
		else if (id.startsWith("kisi:")) {
			float k = miknatis(v * 2f);
			if (k == 1f) a.kisiSes.remove(id.substring(5));
			else a.kisiSes.put(id.substring(5), k);
		}
	}

	/** %100'e yakınsa oraya yapışır, yoksa %5 adımlar */
	private static float miknatis(float x) {
		if (Math.abs(x - 1f) < 0.06f) return 1f;
		return Math.max(0f, Math.min(2f, Math.round(x * 20f) / 20f));
	}

	/** Cihaz seçimi: "" (varsayılan) + launcher'ın listesi, ileri/geri döner */
	private static String cihazAdim(List<Ses.Cihaz> l, String simdi, boolean ileri) {
		List<String> idler = new ArrayList<>();
		idler.add("");
		for (Ses.Cihaz c : l) {
			if (!c.id().isEmpty() && !c.id().equals("default")) idler.add(c.id());
		}
		int i = Math.max(0, idler.indexOf(simdi));
		return idler.get((i + (ileri ? 1 : idler.size() - 1)) % idler.size());
	}

	private static String cihazAdi(List<Ses.Cihaz> l, String id, boolean giris) {
		if (id == null || id.isEmpty()) return giris ? Dil.t("Varsayılan mikrofon") : Dil.t("Varsayılan hoparlör");
		for (Ses.Cihaz c : l) {
			if (c.id().equals(id)) return c.ad();
		}
		return l.isEmpty() ? Dil.t("Seçili cihaz") : Dil.t("Seçili cihaz takılı değil");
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

		// Mikrofon seviyesi: yumuşak yükselir/düşer, tepe çizgisi 0.8 sn bekler
		float hedefMik = Ses.mikVar() ? Ses.mik() : 0f;
		gorunenMik += (hedefMik - gorunenMik) * Math.min(1f, dt * (hedefMik > gorunenMik ? 24f : 10f));
		if (gorunenMik >= tepeMik) {
			tepeMik = gorunenMik;
			tepeZaman = simdi;
		} else if (simdi - tepeZaman > 800) {
			tepeMik = Math.max(gorunenMik, tepeMik - dt * 0.5f);
		}

		pw = Math.min(472, this.width - 12);
		ph = Math.min(236, this.height - 10);
		px = (this.width - pw) / 2;
		py = Math.max(5, (this.height - ph) / 2);

		float acil = Math.min(1, (simdi - acilis) / 160f);
		g.fill(0, 0, this.width, this.height, alfa(0, 0.42f * acil));
		for (int i = 3; i >= 1; i--) kutu(g, px - i, py - i + 2, pw + i * 2, ph + i * 2, alfa(0, 0.10f));
		kutu(g, px - 1, py - 1, pw + 2, ph + 2, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.18f));
		kutu(g, px, py, pw, ph, zemin);
		g.fillGradient(px + 1, py + 1, px + pw - 1, py + BASLIK, karistir(zemin, vurgu, 0.16f), zemin);
		g.fill(px + 1, py + BASLIK, px + pw - 1, py + BASLIK + 1, cizgi);

		baslik(g, a, mx, my, dt);

		int ic = 10;
		int solX = px + ic, solW = (int) ((pw - ic * 3) * 0.53f);
		int sagX = solX + solW + ic, sagW = px + pw - ic - sagX;
		int govdeY = py + BASLIK + 8;
		solSutun(g, a, solX, govdeY, solW, mx, my, dt, simdi);
		// Sütunlar arası ince çizgi
		g.fill(sagX - ic / 2, govdeY, sagX - ic / 2 + 1, py + ph - 8, cizgi);
		liste(g, a, sagX, govdeY, sagW, py + ph - 8 - govdeY, mx, my);
	}

	private void baslik(Ciz g, Ayar a, int mx, int my, float dt) {
		int lx = px + 10, ly = py + (BASLIK - 18) / 2;
		kutu(g, lx, ly, 18, 18, vurgu);
		g.text(this.font, Ses.simge(Ses.MIK, Ayar.ustYazi(vurgu)), lx + 4, ly + 5, 0xFFFFFFFF, false);
		g.text(this.font, Dil.t("Sesli sohbet"), lx + 26, ly + 1, YAZI, false);
		// Durum: renkli nokta + kısa açıklama
		String[] d = durum(a);
		int renk = (int) Long.parseLong(d[1], 16);
		kutu(g, lx + 26, ly + 12, 4, 4, renk);
		kucukYazi(g, d[0], lx + 33, ly + 12, SOLUK);

		// Sağda Esc ve ana anahtar
		String kapat = Dil.t("kapat");
		int escW = this.font.width(Dil.t("Esc")) + 8;
		int ex = (int) (px + pw - 10 - this.font.width(kapat) * 0.75f - 5 - escW), ey = py + (BASLIK - 14) / 2;
		Alan k = ekle("kapat", ex, ey, (int) (escW + 5 + this.font.width(kapat) * 0.75f), 14);
		boolean kUst = k.icinde(mx, my);
		kutu(g, ex, ey, escW, 14, Ayar.ac(zemin, kUst ? 0.24f : 0.16f));
		kutu(g, ex + 1, ey + 1, escW - 2, 11, Ayar.ac(zemin, 0.07f));
		g.text(this.font, Dil.t("Esc"), ex + 4, ey + 3, kUst ? YAZI : SOLUK, false);
		kucukYazi(g, kapat, ex + escW + 5, ey + 4, COK_SOLUK);

		String yazi = a.yakinSes ? Dil.t("Açık") : Dil.t("Kapalı");
		int sw = 24, sh = 12;
		int sx = ex - 14 - sw, sy = py + (BASLIK - sh) / 2;
		int yw = this.font.width(yazi);
		Alan ana = ekle("ana", sx - yw - 6, sy - 2, yw + 6 + sw, sh + 4);
		boolean ust = ana.icinde(mx, my);
		g.text(this.font, yazi, sx - yw - 6, sy + 2, a.yakinSes ? YAZI : ust ? YAZI : SOLUK, false);
		anahtarCiz(g, "ana", sx, sy, sw, sh, a.yakinSes, ust, dt);
	}

	/** {yazı, renk(hex)} */
	private String[] durum(Ayar a) {
		var mc = this.minecraft;
		if (!a.yakinSes) return new String[] { Dil.t("Kapalı · açınca yakındaki KÇZ oyuncuları seni duyar"), "FF6B7280" };
		if (!Ses.taze()) return new String[] { Dil.t("Launcher bağlı değil · KCZ Launcher açık olmalı"), "FFFBBF24" };
		if (Arkadaslar.sunucu(mc) == null) return new String[] { Dil.t("Bir sunucuya girince bağlanır"), "FF9CA3AF" };
		if (!Ses.hata().isEmpty()) return new String[] { Ses.hata(), "FFFBBF24" };
		if (!Ses.odada()) return new String[] { Dil.t("Bağlanıyor…"), "FFFBBF24" };
		int n = Ses.bagli();
		return new String[] { n > 0 ? Dil.t("Bağlı · {n} kişiyle konuşuyorsun").replace("{n}", String.valueOf(n)) : Dil.t("Bağlı · yakında kimse yok"), "FF4ADE80" };
	}

	private void solSutun(Ciz g, Ayar a, int x, int y, int w, int mx, int my, float dt, long simdi) {
		boolean sesle = "ses".equals(a.sesMod);
		// --- Mikrofon ---
		String mikDurum;
		int mikRenk;
		if (!Ses.taze()) {
			mikDurum = Dil.t("Launcher bağlı değil");
			mikRenk = SARI;
		} else if (!Ses.mikVar()) {
			mikDurum = Ses.hata().isEmpty() ? Dil.t("Mikrofon açılıyor…") : Ses.hata();
			mikRenk = SARI;
		} else if (a.mikKapali || a.sagir) {
			mikDurum = Dil.t("Kapalı");
			mikRenk = KIRMIZI;
		} else if (Ses.gidiyor()) {
			mikDurum = "● " + Dil.t("Ses gidiyor");
			mikRenk = YESIL;
		} else {
			mikDurum = "";
			mikRenk = SOLUK;
		}
		bolum(g, Dil.t("MİKROFON"), mikDurum, mikRenk, x, y, w);
		y += 11;

		// Bas-konuş / Sesle aç (kayan seçim)
		int sh = 16, yarim = w / 2;
		kutu(g, x, y, w, sh, cizgi);
		kutu(g, x + 1, y + 1, w - 2, sh - 2, Ayar.ac(zemin, 0.02f));
		float m = animle("mod", sesle ? 1f : 0f, dt);
		int hx = x + 2 + (int) ((yarim - 2) * m);
		kutu(g, hx, y + 2, yarim - 2, sh - 4, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.38f));
		Alan b1 = ekle("mod:bas", x, y, yarim, sh), b2 = ekle("mod:ses", x + yarim, y, w - yarim, sh);
		String t1 = Dil.t("Bas-konuş"), t2 = Dil.t("Sesle aç");
		g.text(this.font, t1, x + (yarim - this.font.width(t1)) / 2, y + 4, !sesle || b1.icinde(mx, my) ? YAZI : SOLUK, false);
		g.text(this.font, t2, x + yarim + (w - yarim - this.font.width(t2)) / 2, y + 4, sesle || b2.icinde(mx, my) ? YAZI : SOLUK, false);
		y += sh + 5;

		// Tuş ya da hassasiyet
		if (!sesle) {
			g.text(this.font, Dil.t("Konuşma tuşu"), x, y + 3, YAZI, false);
			String t = tusBekleniyor ? Dil.t("Bir tuşa bas · Esc: vazgeç") : KczClient.KONUS.getTranslatedKeyMessage().getString();
			int tw = this.font.width(t) + 14;
			Alan ta = ekle("tus", x + w - tw, y, tw, 14);
			boolean ust = ta.icinde(mx, my);
			int z = tusBekleniyor ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.35f + 0.25f * (float) Math.sin(simdi / 180.0))
					: ust ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.3f) : Ayar.ac(zemin, 0.14f);
			kutu(g, ta.x(), ta.y(), ta.w(), ta.h(), z);
			// Tuş kapağı görünümü: altta koyu çizgi
			g.fill(ta.x() + 1, ta.y() + ta.h() - 2, ta.x() + ta.w() - 1, ta.y() + ta.h() - 1, alfa(0, 0.35f));
			g.text(this.font, t, ta.x() + 7, y + 3, ust || tusBekleniyor ? YAZI : vurgu, false);
		} else {
			g.text(this.font, Dil.t("Hassasiyet"), x, y + 3, YAZI, false);
			String db = Math.round(a.sesEsik * 60f - 60f) + " dB";
			String ipucu = Dil.t("çizginin sağı gider");
			float iw = this.font.width(ipucu) * 0.75f;
			kucukYazi(g, ipucu, x + w - this.font.width(db) - 6 - iw, y + 4, COK_SOLUK);
			g.text(this.font, db, x + w - this.font.width(db), y + 3, vurgu, false);
		}
		y += 14 + 3;

		// Canlı seviye (sesle açılmada eşik çizgisiyle)
		olcer(g, a, x, y, w, 8, sesle, mx, my);
		y += 8 + 6;

		surguSatiri(g, "surgu:mik", Dil.t("Mikrofon sesi"), a.mikKazanc, x, y, w, mx, my, true);
		y += 12 + 4;
		cihazSatiri(g, "giris", Ses.MIK, cihazAdi(Ses.girisler(), a.girisCihaz, true), x, y, w, 14, mx, my);
		y += 14 + 7;

		// --- Hoparlör ---
		bolum(g, Dil.t("HOPARLÖR"), a.sagir ? Dil.t("Kimseyi duymuyorsun") : "", KIRMIZI, x, y, w);
		y += 11;
		surguSatiri(g, "surgu:genel", Dil.t("Herkesin sesi"), a.genelSes, x, y, w, mx, my, true);
		y += 12 + 4;
		cihazSatiri(g, "cikis", Ses.HOPARLOR, cihazAdi(Ses.cikislar(), a.cikisCihaz, false), x, y, w, 14, mx, my);
		y += 14 + 7;

		// Hızlı düğmeler
		int cw = (w - 8) / 3;
		cip(g, "mikKapali", Ses.KAPALI, Dil.t("Sessize al"), a.mikKapali, KIRMIZI, x, y, cw, 16, mx, my, simdi);
		cip(g, "sagir", Ses.SAGIR, Dil.t("Sağırlaştır"), a.sagir, KIRMIZI, x + cw + 4, y, cw, 16, mx, my, simdi);
		cip(g, "deneme", Ses.MIK, Dil.t("Kendini dinle"), Ses.deneme, vurgu, x + (cw + 4) * 2, y, w - (cw + 4) * 2, 16, mx, my, simdi);
		y += 16 + 5;

		// İki küçük anahtar
		int yw = (w - 10) / 2;
		kucukAnahtar(g, "arkadas", Dil.t("Sadece arkadaşlar"), a.sesSadeceArkadas, x, y, yw, mx, my, dt);
		kucukAnahtar(g, "simge", Dil.t("Başlarda simge"), a.sesSimge, x + yw + 10, y, w - yw - 10, mx, my, dt);
	}

	private void liste(Ciz g, Ayar a, int x, int y, int w, int h, int mx, int my) {
		var mc = this.minecraft;
		List<Kisi> l = new ArrayList<>();
		if (mc.player != null && mc.level != null) {
			for (AbstractClientPlayer p : mc.level.players()) {
				if (p == mc.player) continue;
				double m = mc.player.distanceTo(p);
				if (m > Ses.MESAFE + 16) continue;
				String ad = p.getName().getString();
				Ses.Kisi k = Ses.kisi(p.getUUID());
				if (k == null && !KczOyunculari.kczMi(ad)) continue;
				l.add(new Kisi(Ses.temiz(p.getUUID()), ad, m, k));
			}
		}
		if (Ses.testSimge && l.isEmpty()) {
			// Oyun testi: her durumdan bir örnek satır
			l.add(new Kisi("t1", "Ayse", 4.2, new Ses.Kisi("t1", "Ayse", true, true, true)));
			l.add(new Kisi("t2", "Mehmet", 9.8, new Ses.Kisi("t2", "Mehmet", true, true, false)));
			l.add(new Kisi("t3", "Kerem", 15.1, null));
			l.add(new Kisi("t4", "Zeynep", 21.6, new Ses.Kisi("t4", "Zeynep", false, false, false)));
			l.add(new Kisi("t5", "Emre", 44.0, new Ses.Kisi("t5", "Emre", true, false, false)));
		}
		l.sort(Comparator.comparingDouble(Kisi::mesafe));

		bolum(g, Dil.t("YAKINDAKİLER"), l.isEmpty() ? "" : l.size() + Dil.t(" kişi"), SOLUK, x, y, w);
		int ly = y + 11, lh = h - 11;
		kutu(g, x, ly, w, lh, cizgi);
		kutu(g, x + 1, ly + 1, w - 2, lh - 2, Ayar.ac(zemin, 0.02f));
		ekle("liste", x, ly, w, lh);
		if (l.isEmpty()) {
			String m1, m2;
			if (!a.yakinSes) {
				m1 = Dil.t("Sesli sohbet kapalı");
				m2 = Dil.t("Açınca yakınındaki KÇZ oyuncuları burada görünür");
			} else if (Arkadaslar.sunucu(mc) == null) {
				m1 = Dil.t("Sunucuda değilsin");
				m2 = Dil.t("Yakınındaki KÇZ oyuncuları burada görünür");
			} else {
				m1 = Dil.t("Yakında KÇZ kullanan yok");
				m2 = Dil.t("48 blok içindekiler burada görünür");
			}
			int cy = ly + lh / 2 - 12;
			g.text(this.font, Ses.simge(Ses.MIK, COK_SOLUK), x + w / 2 - 5, cy - 2, 0xFFFFFFFF, false);
			g.centeredText(this.font, m1, x + w / 2, cy + 10, SOLUK);
			float m2w = this.font.width(sigdir(m2, (int) ((w - 12) / 0.75f))) * 0.75f;
			kucukYazi(g, sigdir(m2, (int) ((w - 12) / 0.75f)), x + (w - m2w) / 2f, cy + 22, COK_SOLUK);
			return;
		}
		int sh = 24, sigan = Math.max(1, (lh - 4) / sh);
		kaydir = Math.max(0, Math.min(kaydir, l.size() - sigan));
		g.enableScissor(x + 1, ly + 1, x + w - 1, ly + lh - 1);
		for (int i = kaydir; i < l.size() && i < kaydir + sigan; i++) {
			satir(g, a, l.get(i), x + 3, ly + 3 + (i - kaydir) * sh, w - 6 - (l.size() > sigan ? 4 : 0), sh - 2, mx, my);
		}
		g.disableScissor();
		if (l.size() > sigan) {
			// Kaydırma çubuğu
			int cy0 = ly + 3, ch = lh - 6;
			int th = Math.max(10, ch * sigan / l.size());
			int ty = cy0 + (ch - th) * kaydir / Math.max(1, l.size() - sigan);
			g.fill(x + w - 5, cy0, x + w - 3, cy0 + ch, alfa(0xFFFFFF, 0.05f));
			g.fill(x + w - 5, ty, x + w - 3, ty + th, alfa(vurgu, 0.7f));
		}
	}

	private void satir(Ciz g, Ayar a, Kisi s, int x, int y, int w, int h, int mx, int my) {
		boolean sus = a.kisiSustur.contains(s.uuid());
		Ses.Kisi k = s.ses();
		int ikon, altRenk;
		String alt;
		if (!Ses.odada() && !Ses.testSimge) {
			ikon = -1;
			alt = a.yakinSes ? Dil.t("Bağlanınca görünür") : Dil.t("Senin sesli sohbetin kapalı");
			altRenk = COK_SOLUK;
		} else if (sus) {
			ikon = Ses.SUSTURDUN;
			alt = Dil.t("Susturdun");
			altRenk = KIRMIZI;
		} else if (k == null) {
			ikon = Ses.KAPALI;
			alt = Dil.t("Sesli sohbeti kapalı");
			altRenk = COK_SOLUK;
		} else if (k.konus()) {
			ikon = Ses.KONUSUYOR;
			alt = Dil.t("Konuşuyor");
			altRenk = YESIL;
		} else if (Ses.sadeceArkadas() && !k.arkadas()) {
			ikon = Ses.KILIT;
			alt = Dil.t("Arkadaşın değil");
			altRenk = SARI;
		} else if (k.bagli()) {
			ikon = Ses.MIK;
			alt = Dil.t("Bağlı");
			altRenk = 0xFF86EFAC;
		} else {
			ikon = Ses.MIK;
			alt = s.mesafe() > 40 ? Dil.t("Biraz uzakta") : Dil.t("Bağlanıyor…");
			altRenk = SOLUK;
		}
		boolean ust = mx >= x && mx < x + w && my >= y && my < y + h;
		kutu(g, x, y, w, h, ust ? kartUstu : kart);
		if (k != null && k.konus() && !sus) kutu(g, x, y + 3, 2, h - 6, YESIL);
		// Simge kutusu
		kutu(g, x + 4, y + 4, 14, 14, Ayar.ac(zemin, 0.12f));
		if (ikon >= 0) g.text(this.font, Ses.simge(ikon), x + 4 + 1, y + 7, 0xFFFFFFFF, false);
		else g.text(this.font, Ses.simge(Ses.MIK, COK_SOLUK), x + 5, y + 7, 0xFFFFFFFF, false);

		// Sağda: susturma düğmesi ve ses sürgüsü
		int bw = 14;
		int bx = x + w - bw - 4, by = y + (h - bw) / 2;
		Alan su = ekle("sustur:" + s.uuid(), bx, by, bw, bw);
		boolean sUst = su.icinde(mx, my);
		kutu(g, bx, by, bw, bw, sus ? alfa(KIRMIZI, sUst ? 0.5f : 0.32f) : sUst ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.3f) : Ayar.ac(zemin, 0.12f));
		g.text(this.font, sus ? Ses.simge(Ses.SUSTURDUN) : Ses.simge(Ses.HOPARLOR, sUst ? 0xFFFFFF : 0x9CA3AF), bx + 1, by + 3, 0xFFFFFFFF, false);

		int sw = Math.min(56, Math.max(30, w / 4));
		int sx = bx - 6 - sw;
		float deger = a.kisiSes.getOrDefault(s.uuid(), 1f);
		String yuzde = yuzde(deger);
		kucukYazi(g, yuzde, sx + sw - this.font.width(yuzde) * 0.75f, y + 3, deger == 1f ? COK_SOLUK : vurgu);
		surguCiz(g, "kisi:" + s.uuid(), sx, y + 12, sw, deger / 2f, mx, my, !sus && (k != null || !Ses.odada()));

		// İsim ve yanında küçük mesafe; altında durum
		int adW = sx - 6 - (x + 22);
		String mesafe = Math.round(s.mesafe()) + Dil.t(" blok");
		float mw = this.font.width(mesafe) * 0.75f;
		String ad = sigdir(s.ad(), (int) (adW - mw - 4));
		g.text(this.font, ad, x + 22, y + 3, sus ? SOLUK : YAZI, false);
		kucukYazi(g, mesafe, x + 22 + this.font.width(ad) + 4, y + 4, COK_SOLUK);
		kucukYazi(g, sigdir(alt, (int) (adW / 0.75f)), x + 22, y + 13, altRenk);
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

	/** Küçük büyük harfli bölüm başlığı, sağında durum yazısı */
	private void bolum(Ciz g, String ad, String sag, int sagRenk, int x, int y, int w) {
		kucukYazi(g, ad, x, y + 1, COK_SOLUK);
		if (sag != null && !sag.isEmpty()) {
			String s = sigdir(sag, (int) ((w - this.font.width(ad) * 0.75f - 10) / 0.75f));
			kucukYazi(g, s, x + w - this.font.width(s) * 0.75f, y + 1, sagRenk);
		}
	}

	private void anahtarCiz(Ciz g, String id, int x, int y, int w, int h, boolean acik, boolean ust, float dt) {
		float m = animle("a:" + id, acik ? 1f : 0f, dt);
		kutu(g, x, y, w, h, karistir(ust ? 0xFF4A505A : 0xFF3A3F48, vurgu, m));
		int d = h - 2;
		kutu(g, x + 1 + (int) ((w - d - 2) * m), y + 1, d, d, karistir(0xFFD1D5DB, Ayar.ustYazi(vurgu), m));
	}

	private void kucukAnahtar(Ciz g, String id, String yazi, boolean acik, int x, int y, int w, int mx, int my, float dt) {
		Alan al = ekle(id, x, y, w, 12);
		boolean ust = al.icinde(mx, my);
		kucukYazi(g, sigdir(yazi, (int) ((w - 22) / 0.75f)), x, y + 3, acik || ust ? YAZI : SOLUK);
		anahtarCiz(g, id, x + w - 18, y + 1, 18, 10, acik, ust, dt);
	}

	private void surguSatiri(Ciz g, String id, String ad, float deger, int x, int y, int w, int mx, int my, boolean etkin) {
		int etiketW = Math.max(this.font.width(Dil.t("Mikrofon sesi")), this.font.width(Dil.t("Herkesin sesi"))) + 8;
		g.text(this.font, ad, x, y + 2, YAZI, false);
		String y2 = yuzde(deger);
		int dw = this.font.width("%200") + 2;
		g.text(this.font, y2, x + w - this.font.width(y2), y + 2, deger == 1f ? SOLUK : vurgu, false);
		surguCiz(g, id, x + etiketW, y + 3, w - etiketW - dw - 6, deger / 2f, mx, my, etkin);
	}

	/** Sürgü: ince çubuk, dolu kısım vurgu rengi, ortada (%100) küçük çentik */
	private void surguCiz(Ciz g, String id, int x, int y, int w, float v, int mx, int my, boolean etkin) {
		Alan al = ekle(id, x - 3, y - 3, w + 6, 12);
		boolean ust = al.icinde(mx, my) || id.equals(surukleyen);
		int iz = Ayar.ac(zemin, 0.16f);
		kutu(g, x, y + 2, w, 3, iz);
		int dolu = (int) (w * Math.max(0, Math.min(1, v)));
		int renk = etkin ? vurgu : COK_SOLUK;
		if (dolu > 0) g.fill(x, y + 2, x + dolu, y + 5, renk);
		g.fill(x + w / 2, y + 1, x + w / 2 + 1, y + 6, alfa(0xFFFFFF, 0.25f));
		int kx = x + dolu - 2;
		kutu(g, kx, y, 5, 7, ust ? 0xFFFFFFFF : etkin ? 0xFFE5E7EB : 0xFF9CA3AF);
	}

	private void cihazSatiri(Ciz g, String id, int ikon, String ad, int x, int y, int w, int h, int mx, int my) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = al.icinde(mx, my);
		kutu(g, x, y, w, h, ust ? karistir(Ayar.ac(zemin, 0.12f), vurgu, 0.4f) : cizgi);
		kutu(g, x + 1, y + 1, w - 2, h - 2, ust ? kartUstu : kart);
		g.text(this.font, Ses.simge(ikon, ust ? 0xFFFFFF : 0x9CA3AF), x + 3, y + (h - 8) / 2 + 1, 0xFFFFFFFF, false);
		int ox = x + 18;
		g.text(this.font, "‹", ox, y + (h - 8) / 2, ust ? YAZI : COK_SOLUK, false);
		g.text(this.font, "›", x + w - 9, y + (h - 8) / 2, ust ? YAZI : COK_SOLUK, false);
		String s = sigdir(ad, w - 18 - 30);
		g.text(this.font, s, ox + 10, y + (h - 8) / 2, ust ? YAZI : 0xFFD1D5DB, false);
	}

	private void cip(Ciz g, String id, int ikon, String yazi, boolean aktif, int renk, int x, int y, int w, int h, int mx, int my, long simdi) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = al.icinde(mx, my);
		float nabiz = aktif && id.equals("deneme") ? 0.12f * (float) Math.sin(simdi / 220.0) : 0f;
		kutu(g, x, y, w, h, aktif ? renk : ust ? karistir(Ayar.ac(zemin, 0.12f), vurgu, 0.45f) : cizgi);
		kutu(g, x + 1, y + 1, w - 2, h - 2, aktif ? karistir(kart, renk, 0.28f + nabiz) : ust ? kartUstu : kart);
		g.text(this.font, Ses.simge(ikon), x + 2, y + (h - 8) / 2 + 1, 0xFFFFFFFF, false);
		kucukYazi(g, sigdir(yazi, (int) ((w - 17) / 0.75f)), x + 14, y + (h - 6) / 2f, aktif || ust ? YAZI : SOLUK);
	}

	/** Mikrofon seviyesi (LED şeridi gibi), sesle açılmada eşik çizgisi ve sürüklenebilir tutamak */
	private void olcer(Ciz g, Ayar a, int x, int y, int w, int h, boolean esik, int mx, int my) {
		if (esik) ekle("esik", x - 3, y - 4, w + 6, h + 8);
		kutu(g, x, y, w, h, 0xFF14161B);
		boolean gidiyor = Ses.gidiyor();
		int ic = w - 4;
		for (int i = 0; i + 2 <= ic; i += 3) {
			float t = (i + 1f) / ic;
			int renk = t < 0.62f ? YESIL : t < 0.85f ? SARI : KIRMIZI;
			boolean dolu = t <= gorunenMik;
			float al;
			if (!dolu) al = 0.10f;
			else if (esik) al = t < a.sesEsik ? 0.35f : 1f;
			else al = gidiyor ? 1f : 0.55f;
			g.fill(x + 2 + i, y + 2, x + 2 + i + 2, y + h - 2, alfa(renk, al));
		}
		// Tepe çizgisi
		if (tepeMik > 0.02f) {
			int tx = x + 2 + (int) (ic * Math.min(1f, tepeMik));
			g.fill(tx, y + 1, tx + 1, y + h - 1, alfa(0xFFFFFF, 0.55f));
		}
		if (esik) {
			int tx = x + 2 + (int) (ic * a.sesEsik);
			boolean ust = "esik".equals(surukleyen) || (mx >= tx - 4 && mx <= tx + 4 && my >= y - 4 && my < y + h + 4);
			g.fill(tx, y - 2, tx + 1, y + h + 2, 0xFFFFFFFF);
			kutu(g, tx - 2, y - 4, 5, 3, ust ? 0xFFFFFFFF : 0xFFE5E7EB);
			kutu(g, tx - 2, y + h + 1, 5, 3, ust ? 0xFFFFFFFF : 0xFFE5E7EB);
		}
	}

	private static String yuzde(float v) {
		int n = Math.round(v * 100);
		return "tr".equals(Ayar.get().dil) || "az".equals(Ayar.get().dil) ? "%" + n : n + "%";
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

	/** Köşeleri 1 piksel kırpılmış dikdörtgen */
	private static void kutu(Ciz g, int x, int y, int w, int h, int renk) {
		if (w < 3 || h < 3) {
			g.fill(x, y, x + w, y + h, renk);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, renk);
		g.fill(x, y + 1, x + 1, y + h - 1, renk);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, renk);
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
