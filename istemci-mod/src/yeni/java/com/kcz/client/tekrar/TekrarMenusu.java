package com.kcz.client.tekrar;

import java.util.List;

import com.kcz.client.KczClient;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Tus;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.Entity;

/** İzlerken Esc: zaman çizelgesi (tıkla / sürükle → git), oynat, hız, kamera, videoya alma, çık */
final class TekrarMenusu extends TekrarPaneli {
	private boolean surukluyor;
	private float surukleOran = -1f;

	TekrarMenusu() {
		super(Tekrar.t("Tekrar"), null);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected int genislik() {
		return 400;
	}

	@Override
	protected int yukseklik() {
		return 196;
	}

	@Override
	protected float arkaKarartma() {
		return 0.15f;
	}

	@Override
	protected boolean tiklandi(String id, Fare e) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return false;
		switch (id) {
			case "oynat" -> o.durdurDevam();
			case "bastan" -> o.git(0);
			case "geri" -> o.sar(-5_000);
			case "ileri" -> o.sar(5_000);
			case "geri30" -> o.sar(-30_000);
			case "ileri30" -> o.sar(30_000);
			case "kendin" -> {
				Entity k = Kamera.kaydeden(this.minecraft);
				if (k != null) {
					Kamera.hedefYap(k);
					Kamera.sec(Kamera.mod() == Kamera.Mod.SERBEST ? Kamera.Mod.ARKA : Kamera.mod());
				} else Tekrar.bildir(Tekrar.t("Kaydeden şu an görünmüyor"));
			}
			case "cik" -> o.kapat(new TitleScreen());
			case "liste" -> o.kapat(new TekrarlarEkrani(new TitleScreen()));
			case "zaman" -> {
				surukluyor = true;
				surukleOran = oran(e.x());
				return true;
			}
			default -> {
				if (id.startsWith("hiz:")) o.hizAyarla(Float.parseFloat(id.substring(4)));
				else if (id.startsWith("kamera:")) Kamera.sec(Kamera.Mod.valueOf(id.substring(7)));
				else return false;
			}
		}
		return true;
	}

	private float oran(double mx) {
		Alan z = alan("zaman");
		if (z == null) return 0f;
		return (float) Math.max(0, Math.min(1, (mx - z.x()) / Math.max(1, z.w())));
	}

	@Override
	protected boolean surukle(Fare e, double dx, double dy) {
		if (surukluyor) {
			surukleOran = oran(e.x());
			return true;
		}
		return super.surukle(e, dx, dy);
	}

	@Override
	protected boolean birak(Fare e) {
		if (surukluyor) {
			surukluyor = false;
			Oynatici o = Oynatici.aktif();
			if (o != null) o.git((long) (surukleOran * o.sure()));
			surukleOran = -1f;
			return true;
		}
		return super.birak(e);
	}

	@Override
	protected boolean tusBas(Tus t) {
		Oynatici o = Oynatici.aktif();
		if (o != null) {
			if (t.eslesir(Tekrar.DURAKLAT) || t.key() == InputConstants.KEY_SPACE) {
				o.durdurDevam();
				return true;
			}
			if (t.eslesir(Tekrar.GERI)) {
				o.sar(t.hasShiftDown() ? -30_000 : -5_000);
				return true;
			}
			if (t.eslesir(Tekrar.ILERI)) {
				o.sar(t.hasShiftDown() ? 30_000 : 5_000);
				return true;
			}
		}
		return super.tusBas(t);
	}

	@Override
	public void tick() {
		super.tick();
		if (Oynatici.aktif() == null) onClose();
	}

	@Override
	protected void icerik(Ciz g, int mx, int my, long simdi) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return;
		// Başlık: ad, sunucu, tarih
		int lx = px + 10, ly = py + (BASLIK - 16) / 2;
		g.text(this.font, Tekrar.t("Tekrar"), lx, ly, YAZI, false);
		String alt = TekrarlarEkrani.aciklama(o.bilgi, o.dosya);
		kucukYazi(g, sigdir(alt, (int) ((pw - 120) / 0.75f)), lx, ly + 10, SOLUK);

		int x = px + 10, w = pw - 20, y = py + BASLIK + 8;
		// Zaman çizelgesi
		float gosterilen = surukleOran >= 0 ? surukleOran : o.sure() == 0 ? 0 : o.gecen() / (float) o.sure();
		String sol = Izleyici.sureYazi((long) (gosterilen * o.sure())), sag = Izleyici.sureYazi(o.sure());
		g.text(this.font, sol, x, y + 4, YAZI, false);
		g.text(this.font, sag, x + w - this.font.width(sag), y + 4, SOLUK, false);
		int zx = x + this.font.width("00:00:00") + 4, zw = w - 2 * (this.font.width("00:00:00") + 4);
		Alan z = ekle("zaman", zx, y, zw, 16);
		boolean zUst = z.icinde(mx, my) || surukluyor;
		g.fill(zx, y + 6, zx + zw, y + 10, alfa(0xFFFFFF, 0.18f));
		g.fill(zx, y + 6, zx + (int) (zw * gosterilen), y + 10, vurgu);
		for (Oynatici.Olay ol : o.olaylar) {
			int ox = zx + (int) (zw * ((ol.zaman() - o.bas) / (double) Math.max(1, o.sure())));
			int renk = "olum".equals(ol.tur()) ? KIRMIZI : "hasar".equals(ol.tur()) ? 0xFFF59E0B : 0xFF60A5FA;
			g.fill(ox, y + 3, ox + 1, y + 13, renk);
		}
		int tx = zx + (int) (zw * gosterilen);
		kutu(g, tx - 3, y + 3, 7, 10, zUst ? 0xFFFFFFFF : 0xFFE5E7EB);
		if (zUst && !surukluyor) {
			String ip = Izleyici.sureYazi((long) (oran(mx) * o.sure()));
			int iw = this.font.width(ip) + 6;
			kutu(g, mx - iw / 2, y - 12, iw, 11, 0xE0101014);
			g.text(this.font, ip, mx - iw / 2 + 3, y - 10, YAZI, false);
		}
		y += 22;

		// Oynatma düğmeleri + hız
		int bh = 18;
		String oy = o.bitti() ? Tekrar.t("Baştan oynat") : o.durdu() ? Tekrar.t("Oynat") : Tekrar.t("Durdur");
		int ow = Math.max(70, this.font.width(oy) + 16);
		dugme(g, "oynat", oy, x, y, ow, bh, mx, my, true, true);
		int bx = x + ow + 4;
		for (String[] d : new String[][] { { "geri30", "-30" }, { "geri", "-5" }, { "ileri", "+5" }, { "ileri30", "+30" } }) {
			dugme(g, d[0], d[1], bx, y, 26, bh, mx, my, true, false);
			bx += 30;
		}
		String[] hiz = { "0.25", "0.5", "1", "2", "4", "8" };
		String[] hizY = { "¼x", "½x", "1x", "2x", "4x", "8x" };
		String hs = String.valueOf(o.hiz());
		for (String h : hiz) if (Math.abs(Float.parseFloat(h) - o.hiz()) < 0.01f) hs = h;
		int hx = bx + 6;
		secim(g, "hiz", hiz, hizY, hs, hx, y, x + w - hx, bh, mx, my);
		y += bh + 10;

		// Kamera: başlıkta seçili kişi ve "Kaydedeni seç", altta 5 mod
		bolum(g, Tekrar.t("KAMERA"), x, y);
		String kd = Tekrar.t("Kaydedeni seç");
		int kw = cipGen(kd);
		cip(g, "kendin", kd, x + w - kw, y - 2, kw, 11, mx, my, false);
		Entity h = Kamera.hedef();
		String hy = h != null ? Tekrar.t("Seçili: ") + h.getName().getString() : Tekrar.t("Oyunda sol tıkla birini seç");
		int hyMaks = (int) ((w - kw - 70) / 0.75f);
		String hys = sigdir(hy, hyMaks);
		kucukYazi(g, hys, x + w - kw - 6 - this.font.width(hys) * 0.75f, y + 1, h != null ? SOLUK : COK_SOLUK);
		y += 11;
		Kamera.Mod[] modlar = Kamera.Mod.values();
		String[] mid = new String[modlar.length], may = new String[modlar.length];
		for (int i = 0; i < modlar.length; i++) {
			mid[i] = modlar[i].name();
			may[i] = (i + 1) + " " + Tekrar.t(modlar[i].ad);
		}
		secim(g, "kamera", mid, may, Kamera.mod().name(), x, y, w, bh, mx, my);
		y += bh + 10;

		// Videoya alma
		bolum(g, Tekrar.t("VİDEO"), x, y);
		y += 10;
		String tus = KczClient.KLIP.getTranslatedKeyMessage().getString();
		String m = Tekrar.t("Kamerayı ayarla, F1 ile yazıları gizle ve oynat: {tus} son saniyeleri video olarak kaydeder (Kayıt menüsündeki süre kadar)")
				.replace("{tus}", tus);
		List<String> sat = sar(m, (int) (w / 0.75f), 2);
		for (int i = 0; i < sat.size(); i++) kucukYazi(g, sat.get(i), x, y + i * 8, SOLUK);
		y += sat.size() * 8 + 8;

		// Alt
		int alt0 = py + ph - 8 - bh;
		String cik = Tekrar.t("Tekrardan çık"), liste = Tekrar.t("Tekrarlar");
		int cw = this.font.width(cik) + 20, lw = this.font.width(liste) + 20;
		dugme(g, "liste", liste, x, alt0, lw, bh, mx, my, true, false);
		dugme(g, "cik", cik, x + w - cw, alt0, cw, bh, mx, my, true, false);
		String ip = Tekrar.t("Esc ile oyuna dön");
		kucukYazi(g, ip, x + (w - this.font.width(ip) * 0.75f) / 2f, alt0 + 6, COK_SOLUK);
	}
}
