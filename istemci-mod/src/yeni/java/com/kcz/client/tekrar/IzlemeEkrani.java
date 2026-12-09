package com.kcz.client.tekrar;

import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.network.chat.Component;

/**
 * İzlerken Alt basılı tutulunca açılır (Replay Mod'daki gibi): fare serbest kalır, üstteki çubuk tıklanır —
 * oynat / durdur, zaman çizelgesine tıkla ya da sürükle (zamanda git), hız, kamera. Alt bırakılınca kapanır,
 * kamera fareye geri döner. Arkası saydam, oyun durmaz.
 */
final class IzlemeEkrani extends KczEkranTabani {
	private final Izleyici.UstCubuk.Alanlar alanlar = new Izleyici.UstCubuk.Alanlar();
	private boolean surukluyor;
	private float surukleOran = -1f;
	/** Zaman çubuğunda sürüklenen kamera noktası (-1: yok) ve gösterilen yeni zamanı (Izleyici çizer) */
	static int yolSurukle = -1;
	static long yolSurukleZaman;
	private double yolBasX;
	private boolean yolOynadi;

	IzlemeEkrani() {
		super(Component.literal(Tekrar.t("Tekrar")));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void arkaplan(Ciz g, int mx, int my, float d) {
		// Saydam: dünya görünmeye devam eder
	}

	@Override
	public void tick() {
		super.tick();
		Oynatici o = Oynatici.aktif();
		if (o == null || o.yukleniyor() || !TekrarSurum.alt() && !surukluyor && yolSurukle < 0) kapat();
	}

	private void kapat() {
		yolSurukle = -1;
		if (this.minecraft != null && this.minecraft.gui.screen() == this) this.minecraft.gui.setScreen(null);
	}

	@Override
	protected void ciz(Ciz g, int mx, int my, float d) {
		super.ciz(g, mx, my, d);
		Oynatici o = Oynatici.aktif();
		if (o == null) return;
		alanlar.m.clear();
		int x = Izleyici.CUBUK_X, y = Izleyici.CUBUK_Y, w = this.width - Izleyici.CUBUK_X * 2;
		Izleyici.UstCubuk.ciz(g, this.minecraft, o, x, y, w, mx, my, surukluyor ? surukleOran : -1f, alanlar);
		String ip = Tekrar.t("Alt'ı bırakınca kamera geri gelir") + "  ·  " + Tekrar.t("çubuğa tıkla / sürükle: zamanda git") + "  ·  "
				+ Tekrar.t("tekerlek: hız") + "  ·  " + Tekrar.t("kameraya tıkla: sıradaki") + "  ·  " + Tekrar.t("yol noktası: tıkla git, sürükle taşı, sağ tık sil");
		Izleyici.kucuk(g, this.font, ip, x + 2, y + Izleyici.CUBUK_H + 3, 0xC0D1D5DB, (int) ((w - 4) / 0.75f));
		Izleyici.bildirimCiz(g, this.font, this.width, y + Izleyici.CUBUK_H + 18);
	}

	private float oran(double mx) {
		int[] z = alanlar.al("zaman");
		if (z == null) return 0f;
		return (float) Math.max(0, Math.min(1, (mx - z[0]) / Math.max(1, z[2])));
	}

	@Override
	protected boolean tikla(Fare e, boolean cift) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return super.tikla(e, cift);
		String id = alanlar.bul(e.x(), e.y());
		if (id == null) return super.tikla(e, cift);
		if (id.startsWith("yol:")) {
			int i = Integer.parseInt(id.substring(4));
			var l = KameraYolu.noktalar();
			if (i >= l.size()) return true;
			if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
				KameraYolu.sil(i);
				Tekrar.sesCal(this.minecraft, 1f);
			} else if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
				// Bas: sürüklenirse noktanın zamanı değişir, bırakınca yerinde kaldıysa oraya gidilir
				yolSurukle = i;
				yolSurukleZaman = l.get(i).zaman();
				yolBasX = e.x();
				yolOynadi = false;
				KameraYolu.seciliNokta = i;
			}
			return true;
		}
		if (e.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.tikla(e, cift);
		switch (id) {
			case "yolOynat" -> KameraYolu.oynatDurdur(this.minecraft);
			case "oynat" -> o.durdurDevam();
			case "zaman" -> {
				surukluyor = true;
				surukleOran = oran(e.x());
				return true;
			}
			case "kamera" -> siradakiKamera();
			default -> {
				if (id.startsWith("hiz:")) {
					o.hizAyarla(Float.parseFloat(id.substring(4)));
				} else return super.tikla(e, cift);
			}
		}
		Tekrar.sesCal(this.minecraft, 1f);
		return true;
	}

	/** Sıradaki kamera (seçili kişi yoksa ona bağlı kameralar atlanır) */
	private static void siradakiKamera() {
		Kamera.Mod[] m = Kamera.Mod.values();
		Kamera.Mod simdi = Kamera.mod();
		for (int i = 1; i < m.length; i++) {
			Kamera.Mod aday = m[(simdi.ordinal() + i) % m.length];
			Kamera.sec(aday);
			if (Kamera.mod() == aday) {
				Tekrar.bildir(Tekrar.t("Kamera: ") + Tekrar.t(aday.ad));
				return;
			}
		}
	}

	@Override
	protected boolean surukle(Fare e, double dx, double dy) {
		if (yolSurukle >= 0) {
			Oynatici o = Oynatici.aktif();
			if (Math.abs(e.x() - yolBasX) > 2) yolOynadi = true;
			if (o != null && yolOynadi) yolSurukleZaman = (long) (oran(e.x()) * o.sure());
			return true;
		}
		if (surukluyor) {
			surukleOran = oran(e.x());
			return true;
		}
		return super.surukle(e, dx, dy);
	}

	@Override
	protected boolean birak(Fare e) {
		if (yolSurukle >= 0) {
			int i = yolSurukle;
			yolSurukle = -1;
			Oynatici o = Oynatici.aktif();
			var l = KameraYolu.noktalar();
			if (o == null || i >= l.size()) return true;
			if (yolOynadi) {
				KameraYolu.zamanTasi(i, yolSurukleZaman);
				Tekrar.bildir(Tekrar.t("Nokta taşındı") + " · " + Izleyici.sureYazi(yolSurukleZaman));
			} else {
				KameraYolu.durdur(false);
				o.git(l.get(i).zaman());
				Tekrar.bildir(Tekrar.t("Kamera noktası") + " " + (i + 1) + " · " + Izleyici.sureYazi(l.get(i).zaman()) + " · " + Tekrar.t("sürükle: taşı · sağ tık / Del: sil"));
			}
			Tekrar.sesCal(this.minecraft, 1f);
			return true;
		}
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
	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		Oynatici o = Oynatici.aktif();
		if (o != null && y < Izleyici.CUBUK_Y + Izleyici.CUBUK_H + 4 && dikey != 0) {
			o.hizDegistir(dikey > 0 ? 1 : -1);
			Tekrar.bildir(Tekrar.t("Hız: ") + Izleyici.hizYazi(o.hiz()));
			return true;
		}
		return super.tekerlek(x, y, yatay, dikey);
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
			if (t.key() == InputConstants.KEY_DELETE && KameraYolu.seciliNokta >= 0) {
				KameraYolu.sil(KameraYolu.seciliNokta);
				return true;
			}
			if (t.eslesir(Tekrar.YOL_NOKTA)) {
				KameraYolu.ekle(this.minecraft);
				return true;
			}
			if (t.eslesir(Tekrar.YOL_OYNAT)) {
				KameraYolu.oynatDurdur(this.minecraft);
				return true;
			}
			if (t.eslesir(Tekrar.HIZLAN) || t.eslesir(Tekrar.YAVASLA)) {
				o.hizDegistir(t.eslesir(Tekrar.HIZLAN) ? 1 : -1);
				Tekrar.bildir(Tekrar.t("Hız: ") + Izleyici.hizYazi(o.hiz()));
				return true;
			}
		}
		return super.tusBas(t);
	}
}
