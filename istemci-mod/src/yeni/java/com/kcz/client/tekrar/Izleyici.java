package com.kcz.client.tekrar;

import com.kcz.client.Ayar;
import com.kcz.client.surum.Ciz;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.entity.Entity;

/** İzlerken alttaki zaman çubuğu; kayıt sürerken sağ üstte kırmızı gösterge */
final class Izleyici {
	private Izleyici() {
	}

	static final int YAZI = 0xFFF1F5F9, SOLUK = 0xFF9CA3AF, COK_SOLUK = 0xFF6B7280, KIRMIZI = 0xFFEF4444;

	static void ciz(Ciz g) {
		Minecraft mc = Minecraft.getInstance();
		Oynatici o = Oynatici.aktif();
		if (o == null) {
			if (!mc.gui.hud.isHidden()) kayitGostergesi(g, mc);
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		Font f = mc.font;
		// Yükleniyor / sarılıyor: F1 ile gizlense de görünür
		if (o.yukleniyor()) {
			String m = Tekrar.t("Sarılıyor…") + " %" + Math.round(o.sarmaIlerleme() * 100);
			int mw = f.width(m) + 20;
			kutu(g, (w - mw) / 2, h / 2 - 14, mw, 22, 0xC0101014);
			g.text(f, m, (w - f.width(m)) / 2, h / 2 - 10, YAZI, false);
			g.fill((w - mw) / 2 + 4, h / 2 + 3, (w - mw) / 2 + 4 + (int) ((mw - 8) * o.sarmaIlerleme()), h / 2 + 5, vurgu());
			return;
		}
		if (mc.gui.hud.isHidden() || mc.gui.screen() instanceof TekrarMenusu) return;
		String b = Tekrar.bildirim();
		if (b != null) {
			int a = (int) (Tekrar.bildirimSaydam() * 255);
			if (a > 8) {
				int bw = f.width(b) + 16;
				kutu(g, (w - bw) / 2, 8, bw, 18, (a * 3 / 4) << 24 | 0x101014);
				g.text(f, b, (w - f.width(b)) / 2, 13, a << 24 | 0xF1F5F9, false);
			}
		}
		cubuk(g, mc, o, 8, h - 34, w - 16);
	}

	/** Alt çubuk: oynat simgesi, süre, zaman çizelgesi, hız, kamera, ipucu */
	static void cubuk(Ciz g, Minecraft mc, Oynatici o, int x, int y, int w) {
		Font f = mc.font;
		kutu(g, x, y, w, 30, 0xB0101014);
		int ix = x + 6, iy = y + 5;
		if (o.durdu()) {
			ucgen(g, ix + 1, iy, 9, YAZI);
		} else {
			g.fill(ix, iy, ix + 3, iy + 9, YAZI);
			g.fill(ix + 5, iy, ix + 8, iy + 9, YAZI);
		}
		String sure = sureYazi(o.gecen()) + " / " + sureYazi(o.sure());
		g.text(f, sure, ix + 14, iy + 1, YAZI, false);
		// Sağ: hız · kamera · hedef
		Entity hd = Kamera.hedef();
		String sag = hizYazi(o.hiz()) + "  ·  " + Tekrar.t(Kamera.mod().ad) + (hd != null ? "  ·  " + hd.getName().getString() : "");
		g.text(f, sag, x + w - 6 - f.width(sag), iy + 1, SOLUK, false);
		// Zaman çizelgesi
		int cx = ix + 14 + f.width(sure) + 10, cw = x + w - 6 - f.width(sag) - 10 - cx;
		if (cw > 30) cizelge(g, o, cx, iy + 3, cw, 3);
		// İpucu
		String ipucu = Tekrar.DURAKLAT.getTranslatedKeyMessage().getString() + " " + Tekrar.t("durdur") + "  ·  ←/→ " + Tekrar.t("5 sn") + "  ·  ↑/↓ "
				+ Tekrar.t("hız") + "  ·  " + Tekrar.t("sol tık: seç") + "  ·  1-5 " + Tekrar.t("kamera") + "  ·  Esc " + Tekrar.t("menü") + "  ·  F1 "
				+ Tekrar.t("gizle");
		kucuk(g, f, ipucu, x + 6, y + 19, COK_SOLUK, (int) ((w - 12) / 0.75f));
	}

	/** Zaman çizelgesi: dolu kısım, olay işaretleri (kırmızı: hasar/ölüm), konum */
	static void cizelge(Ciz g, Oynatici o, int x, int y, int w, int hh) {
		long s = Math.max(1, o.sure());
		g.fill(x, y, x + w, y + hh, 0x40FFFFFF);
		int dolu = (int) (w * (o.gecen() / (double) s));
		g.fill(x, y, x + dolu, y + hh, vurgu());
		for (Oynatici.Olay ol : o.olaylar) {
			int ox = x + (int) (w * ((ol.zaman() - o.bas) / (double) s));
			int renk = "olum".equals(ol.tur()) ? KIRMIZI : "hasar".equals(ol.tur()) ? 0xFFF59E0B : 0xFF60A5FA;
			g.fill(ox, y - 2, ox + 1, y + hh + 2, renk);
		}
		g.fill(x + dolu - 1, y - 2, x + dolu + 2, y + hh + 2, YAZI);
	}

	private static void kayitGostergesi(Ciz g, Minecraft mc) {
		if (!Kaydedici.kayitta()) return;
		Font f = mc.font;
		long ms = Kaydedici.elleSure();
		String m = Tekrar.t("KAYIT") + " " + sureYazi(ms) + " · " + boyutYazi(Kaydedici.elleBoyut());
		int w = g.guiWidth();
		int bw = f.width(m) + 18;
		int x = w - bw - 4, y = 4;
		kutu(g, x, y, bw, 14, 0x90101014);
		boolean yan = (System.currentTimeMillis() / 600) % 2 == 0;
		g.fill(x + 5, y + 5, x + 9, y + 9, yan ? KIRMIZI : 0xFF7F1D1D);
		g.text(f, m, x + 13, y + 3, YAZI, false);
	}

	static int vurgu() {
		return Ayar.renk(Ayar.get().tema.vurgu, 0xFF, 0xFFA1A1AA);
	}

	static String sureYazi(long ms) {
		long s = Math.max(0, ms / 1000);
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	static String hizYazi(float h) {
		if (h == 0.25f) return "¼x";
		if (h == 0.5f) return "½x";
		return (int) h + "x";
	}

	static String boyutYazi(long b) {
		double mb = b / 1048576.0;
		return mb >= 1024 ? String.format("%.1f GB", mb / 1024) : mb >= 10 ? Math.round(mb) + " MB" : String.format("%.1f MB", mb);
	}

	static void kucuk(Ciz g, Font f, String m, float x, float y, int renk, int maks) {
		if (f.width(m) > maks) {
			while (m.length() > 1 && f.width(m + "...") > maks) m = m.substring(0, m.length() - 1);
			m = m + "...";
		}
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(f, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	static void kutu(Ciz g, int x, int y, int w, int h, int renk) {
		if (w < 3 || h < 3) {
			g.fill(x, y, x + w, y + h, renk);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, renk);
		g.fill(x, y + 1, x + 1, y + h - 1, renk);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, renk);
	}

	static void ucgen(Ciz g, int x, int y, int h, int renk) {
		for (int i = 0; i < h; i++) {
			int uz = Math.min(i, h - 1 - i) + 1;
			g.fill(x, y + i, x + uz, y + i + 1, renk);
		}
	}
}
