package com.kcz.client.tekrar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.kcz.client.Ayar;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Tekrar ekranlarının ortak görünümü (Kayıt menüsüyle aynı: tema renkli panel, düz düğmeler) */
abstract class TekrarPaneli extends KczEkranTabani {
	protected final Screen onceki;
	private final long acilis = System.currentTimeMillis();
	private long sonKare = 0;
	protected float dt;

	protected record Alan(String id, int x, int y, int w, int h) {
		boolean icinde(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	protected final List<Alan> alanlar = new ArrayList<>();
	private final Map<String, Float> anim = new HashMap<>();

	protected static final int BASLIK = 30;
	protected int px, py, pw, ph;
	protected int zemin, vurgu, kart, kartUstu, cizgi;
	protected static final int YAZI = 0xFFF1F5F9, SOLUK = 0xFF9CA3AF, COK_SOLUK = 0xFF6B7280;
	protected static final int YESIL = 0xFF4ADE80, KIRMIZI = 0xFFEF4444, SARI = 0xFFFBBF24;

	protected TekrarPaneli(String baslik, Screen onceki) {
		super(Component.literal(baslik));
		this.onceki = onceki;
	}

	@Override
	public void onClose() {
		Uyum.ekranAc(onceki);
	}

	/** Alan tıklandı (sol tık); true: işlendi */
	protected abstract boolean tiklandi(String id, Fare e);

	/** Panelin içi */
	protected abstract void icerik(Ciz g, int mx, int my, long simdi);

	protected abstract int genislik();

	protected abstract int yukseklik();

	@Override
	protected boolean tikla(Fare e, boolean cift) {
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.tikla(e, cift);
		Alan al = bul(e.x(), e.y());
		if (al == null) return super.tikla(e, cift);
		if (al.id().equals("kapat")) {
			onClose();
			return ses();
		}
		if (tiklandi(al.id(), e)) return ses();
		return super.tikla(e, cift);
	}

	@Override
	protected boolean tusBas(Tus t) {
		return super.tusBas(t);
	}

	protected boolean ses() {
		Tekrar.sesCal(this.minecraft, 1f);
		return true;
	}

	protected Alan bul(double x, double y) {
		for (int i = alanlar.size() - 1; i >= 0; i--) {
			if (alanlar.get(i).icinde(x, y)) return alanlar.get(i);
		}
		return null;
	}

	protected Alan alan(String id) {
		for (Alan a : alanlar) if (a.id().equals(id)) return a;
		return null;
	}

	@Override
	protected void ciz(Ciz g, int mx, int my, float delta) {
		super.ciz(g, mx, my, delta);
		alanlar.clear();
		Ayar a = Ayar.get();
		long simdi = System.currentTimeMillis();
		dt = sonKare == 0 ? 0 : Math.min(0.1f, (simdi - sonKare) / 1000f);
		sonKare = simdi;
		zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		kart = Ayar.ac(zemin, 0.05f);
		kartUstu = Ayar.ac(zemin, 0.10f);
		cizgi = Ayar.ac(zemin, 0.07f);
		pw = Math.min(genislik(), this.width - 12);
		ph = Math.min(yukseklik(), this.height - 10);
		px = (this.width - pw) / 2;
		py = Math.max(5, (this.height - ph) / 2);
		float acil = Math.min(1, (simdi - acilis) / 160f);
		g.fill(0, 0, this.width, this.height, alfa(0, arkaKarartma() * acil));
		for (int i = 3; i >= 1; i--) kutu(g, px - i, py - i + 2, pw + i * 2, ph + i * 2, alfa(0, 0.10f));
		kutu(g, px - 1, py - 1, pw + 2, ph + 2, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.18f));
		kutu(g, px, py, pw, ph, zemin);
		g.fillGradient(px + 1, py + 1, px + pw - 1, py + BASLIK, karistir(zemin, vurgu, 0.16f), zemin);
		g.fill(px + 1, py + BASLIK, px + pw - 1, py + BASLIK + 1, cizgi);
		// Kapat
		String kapat = Tekrar.t("kapat");
		int escW = this.font.width("Esc") + 8;
		int ex = (int) (px + pw - 10 - this.font.width(kapat) * 0.75f - 5 - escW), ey = py + (BASLIK - 14) / 2;
		Alan k = ekle("kapat", ex, ey, (int) (escW + 5 + this.font.width(kapat) * 0.75f), 14);
		boolean kUst = k.icinde(mx, my);
		kutu(g, ex, ey, escW, 14, Ayar.ac(zemin, kUst ? 0.24f : 0.16f));
		kutu(g, ex + 1, ey + 1, escW - 2, 11, Ayar.ac(zemin, 0.07f));
		g.text(this.font, "Esc", ex + 4, ey + 3, kUst ? YAZI : SOLUK, false);
		kucukYazi(g, kapat, ex + escW + 5, ey + 4, COK_SOLUK);
		icerik(g, mx, my, simdi);
	}

	protected float arkaKarartma() {
		return 0.42f;
	}

	/* ---------- Parçalar ---------- */

	protected Alan ekle(String id, int x, int y, int w, int h) {
		Alan a = new Alan(id, x, y, w, h);
		alanlar.add(a);
		return a;
	}

	protected float animle(String ad, float hedef) {
		float m = anim.getOrDefault(ad, hedef);
		m += (hedef - m) * Math.min(1, dt * 16);
		anim.put(ad, m);
		return m;
	}

	protected void bolum(Ciz g, String ad, int x, int y) {
		kucukYazi(g, ad, x, y + 1, COK_SOLUK);
	}

	protected void dugme(Ciz g, String id, String yazi, int x, int y, int w, int h, int mx, int my, boolean etkin, boolean birincil) {
		Alan al = etkin ? ekle(id, x, y, w, h) : new Alan(id, x, y, w, h);
		boolean ust = etkin && al.icinde(mx, my);
		int z = birincil && etkin ? karistir(Ayar.ac(zemin, 0.10f), vurgu, ust ? 0.75f : 0.55f) : ust ? kartUstu : Ayar.ac(zemin, 0.12f);
		kutu(g, x, y, w, h, z);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, alfa(0, 0.3f));
		String t = sigdir(yazi, w - 8);
		int renk = !etkin ? COK_SOLUK : birincil ? Ayar.ustYazi(vurgu) : ust ? YAZI : SOLUK;
		g.text(this.font, t, x + (w - this.font.width(t)) / 2, y + (h - 8) / 2, renk, false);
	}

	/** Seçenek şeridi (Serbest/Gözünden…, ¼x/½x/1x…) */
	protected void secim(Ciz g, String id, String[] degerler, String[] yazilar, String secili, int x, int y, int w, int h, int mx, int my) {
		kutu(g, x, y, w, h, cizgi);
		kutu(g, x + 1, y + 1, w - 2, h - 2, Ayar.ac(zemin, 0.02f));
		int n = degerler.length, idx = -1;
		for (int i = 0; i < n; i++) if (degerler[i].equals(secili)) idx = i;
		float dw = (w - 4) / (float) n;
		if (idx >= 0) {
			float m = animle("sec:" + id, idx);
			kutu(g, x + 2 + (int) (dw * m), y + 2, (int) dw, h - 4, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.38f));
		}
		for (int i = 0; i < n; i++) {
			int bx = x + 2 + (int) (dw * i);
			Alan al = ekle(id + ":" + degerler[i], bx, y, (int) dw, h);
			boolean ust = al.icinde(mx, my);
			String t = sigdir(yazilar[i], (int) dw - 2);
			g.text(this.font, t, bx + ((int) dw - this.font.width(t)) / 2, y + (h - 8) / 2, i == idx || ust ? YAZI : SOLUK, false);
		}
	}

	protected void anahtar(Ciz g, String id, int x, int y, int w, int h, boolean acik, boolean ust) {
		float m = animle("a:" + id, acik ? 1f : 0f);
		int zeminR = karistir(ust ? 0xFF4A505A : 0xFF3A3F48, vurgu, m);
		kutu(g, x, y, w, h, zeminR);
		int d = h - 2;
		kutu(g, x + 1 + (int) ((w - d - 2) * m), y + 1, d, d, karistir(0xFFD1D5DB, Ayar.ustYazi(vurgu), m));
	}

	protected void cip(Ciz g, String id, String yazi, int x, int y, int w, int h, int mx, int my, boolean tehlike) {
		Alan al = ekle(id, x, y, w, h);
		boolean ust = al.icinde(mx, my);
		int z = tehlike ? (ust ? 0xFFB91C1C : 0xFF7F1D1D) : ust ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.45f) : Ayar.ac(zemin, 0.13f);
		kutu(g, x, y, w, h, z);
		kucukYazi(g, yazi, x + (w - this.font.width(yazi) * 0.75f) / 2f, y + (h - 6) / 2f, ust || tehlike ? YAZI : SOLUK);
	}

	protected int cipGen(String yazi) {
		return (int) (this.font.width(yazi) * 0.75f) + 10;
	}

	protected String sigdir(String m, int maks) {
		if (m == null) return "";
		if (this.font.width(m) <= maks) return m;
		while (m.length() > 1 && this.font.width(m + "...") > maks) m = m.substring(0, m.length() - 1);
		return m.stripTrailing() + "...";
	}

	/** Kelimelerden satırlara böl (küçük yazı için maks /0.75) */
	protected List<String> sar(String m, int maks, int satir) {
		List<String> l = new ArrayList<>();
		String s = "";
		for (String k : m.split(" ")) {
			String aday = s.isEmpty() ? k : s + " " + k;
			if (this.font.width(aday) <= maks || s.isEmpty()) s = aday;
			else {
				l.add(s);
				s = k;
			}
		}
		if (!s.isEmpty()) l.add(s);
		while (l.size() > satir) l.remove(l.size() - 1);
		return l;
	}

	protected void kucukYazi(Ciz g, String m, float x, float y, int renk) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(this.font, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	protected static void kutu(Ciz g, int x, int y, int w, int h, int renk) {
		Izleyici.kutu(g, x, y, w, h, renk);
	}

	protected static int karistir(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int aa = a >>> 24, ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
		int ba = b >>> 24, br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
		return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
	}

	protected static int alfa(int renk, float a) {
		return ((int) (255 * Math.max(0, Math.min(1, a))) & 0xFF) << 24 | (renk & 0xFFFFFF);
	}
}
