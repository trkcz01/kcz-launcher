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
		if (mc.gui.hud.isHidden() || mc.gui.screen() instanceof TekrarMenusu || mc.gui.screen() instanceof IzlemeEkrani) return;
		bildirimCiz(g, f, w, CUBUK_Y + CUBUK_H + 18);
		UstCubuk.ciz(g, mc, o, CUBUK_X, CUBUK_Y, w - CUBUK_X * 2, -1, -1, -1f, null);
		String ipucu = "Alt " + Tekrar.t("fare") + "  ·  " + Tekrar.DURAKLAT.getTranslatedKeyMessage().getString() + " " + Tekrar.t("durdur") + "  ·  ←/→ "
				+ Tekrar.t("5 sn") + "  ·  ↑/↓ " + Tekrar.t("hız") + "  ·  " + Tekrar.t("sol tık: seç") + "  ·  1-5 " + Tekrar.t("kamera") + "  ·  Esc "
				+ Tekrar.t("menü") + "  ·  " + Tekrar.YOL_NOKTA.getTranslatedKeyMessage().getString() + " " + Tekrar.t("yol noktası") + "  ·  "
				+ Tekrar.YOL_OYNAT.getTranslatedKeyMessage().getString() + " " + Tekrar.t("yolu oynat") + "  ·  F1 " + Tekrar.t("gizle");
		kucuk(g, f, ipucu, CUBUK_X + 2, CUBUK_Y + CUBUK_H + 3, 0xB09CA3AF, (int) ((w - CUBUK_X * 2 - 4) / 0.75f));
	}

	/** Üst çubuğun yeri (izlerken hep görünür; Alt basılıyken tıklanır) */
	static final int CUBUK_X = 6, CUBUK_Y = 4, CUBUK_H = 20;

	static void bildirimCiz(Ciz g, Font f, int w, int y) {
		String b = Tekrar.bildirim();
		if (b == null) return;
		int a = (int) (Tekrar.bildirimSaydam() * 255);
		if (a <= 8) return;
		int bw = f.width(b) + 16;
		kutu(g, (w - bw) / 2, y, bw, 18, (a * 3 / 4) << 24 | 0x101014);
		g.text(f, b, (w - f.width(b)) / 2, y + 5, a << 24 | 0xF1F5F9, false);
	}

	/**
	 * Üst çubuk (Replay Mod gibi): oynat düğmesi, süre, zaman çizelgesi (işaretlerle), kamera, hız. HUD'da sadece
	 * gösterir; IzlemeEkrani'nda fare üstündeyken vurgulanır ve tıklanan yerleri {@link Alanlar}'a yazar.
	 */
	static final class UstCubuk {
		private UstCubuk() {
		}

		/** Tıklanabilir yerler: id → {x, y, w, h} */
		static final class Alanlar {
			final java.util.Map<String, int[]> m = new java.util.LinkedHashMap<>();

			void ekle(String id, int x, int y, int w, int h) {
				m.put(id, new int[] { x, y, w, h });
			}

			String bul(double mx, double my) {
				String s = null;
				for (var e : m.entrySet()) {
					int[] a = e.getValue();
					if (mx >= a[0] && mx < a[0] + a[2] && my >= a[1] && my < a[1] + a[3]) s = e.getKey();
				}
				return s;
			}

			int[] al(String id) {
				return m.get(id);
			}
		}

		static final String[] HIZ_ID = { "0.25", "0.5", "1", "2", "4", "8" };
		static final String[] HIZ_YAZI = { "¼", "½", "1", "2", "4", "8" };

		/**
		 * @param mx, my fare (HUD'da -1)
		 * @param surukle sürüklenen zaman oranı (0-1, yoksa -1)
		 */
		static void ciz(Ciz g, Minecraft mc, Oynatici o, int x, int y, int w, int mx, int my, float surukle, Alanlar al) {
			Font f = mc.font;
			int h = CUBUK_H;
			boolean etk = al != null;
			kutu(g, x, y, w, h, etk ? 0xD0101014 : 0xA8101014);
			// Oynat / durdur
			int bx = x + 3, by = y + 3, bs = h - 6;
			boolean bUst = etk && icinde(mx, my, bx, by, bs, bs);
			if (etk) al.ekle("oynat", bx, by, bs, bs);
			kutu(g, bx, by, bs, bs, bUst ? karistir(0xFF2A2A30, vurgu(), 0.6f) : 0x40FFFFFF);
			int ix = bx + (bs - 7) / 2 + 1, iy = by + (bs - 9) / 2;
			if (o.durdu()) ucgen(g, ix, iy, 9, YAZI);
			else {
				g.fill(ix - 1, iy, ix + 2, iy + 9, YAZI);
				g.fill(ix + 4, iy, ix + 7, iy + 9, YAZI);
			}
			// Süre
			float oran = surukle >= 0 ? surukle : o.sure() == 0 ? 0 : o.gecen() / (float) o.sure();
			String sure = sureYazi((long) (oran * o.sure())) + " / " + sureYazi(o.sure());
			int tx = bx + bs + 6;
			g.text(f, sure, tx, y + (h - 8) / 2, YAZI, false);
			// Sağ: hız şeridi
			int hw = 13, hizW = hw * HIZ_ID.length + 2, hx = x + w - 3 - hizW, hy = y + 3, hh = h - 6;
			kutu(g, hx, hy, hizW, hh, 0x30FFFFFF);
			for (int i = 0; i < HIZ_ID.length; i++) {
				int sx = hx + 1 + i * hw;
				boolean secili = Math.abs(Float.parseFloat(HIZ_ID[i]) - o.hiz()) < 0.01f;
				boolean ust = etk && icinde(mx, my, sx, hy, hw, hh);
				if (etk) al.ekle("hiz:" + HIZ_ID[i], sx, hy, hw, hh);
				if (secili) kutu(g, sx, hy + 1, hw, hh - 2, karistir(0xFF2A2A30, vurgu(), 0.55f));
				else if (ust) kutu(g, sx, hy + 1, hw, hh - 2, 0x30FFFFFF);
				String s = HIZ_YAZI[i];
				g.text(f, s, sx + (hw - f.width(s)) / 2 + 1, y + (h - 8) / 2, secili || ust ? YAZI : SOLUK, false);
			}
			String xx = "x";
			g.text(f, xx, hx - f.width(xx) - 3, y + (h - 8) / 2, COK_SOLUK, false);
			// Kamera (ve serbestken uçuş hızı)
			Entity hd = Kamera.hedef();
			String kam = Tekrar.t(Kamera.mod().ad) + (hd != null ? " · " + hd.getName().getString() : "");
			if (Kamera.mod() == Kamera.Mod.SERBEST && mc.player != null) {
				float u = mc.player.getAbilities().getFlyingSpeed() / 0.05f;
				kam += " · " + Tekrar.t("uçuş") + " " + String.format(java.util.Locale.ROOT, "%.1fx", u);
			}
			int kamMaks = Math.max(40, w / 4);
			if (f.width(kam) > kamMaks) {
				while (kam.length() > 1 && f.width(kam + "...") > kamMaks) kam = kam.substring(0, kam.length() - 1);
				kam += "...";
			}
			int kx = hx - f.width(xx) - 3 - 8 - f.width(kam);
			boolean kUst = etk && icinde(mx, my, kx - 3, y + 2, f.width(kam) + 6, h - 4);
			if (etk) al.ekle("kamera", kx - 3, y + 2, f.width(kam) + 6, h - 4);
			if (kUst) kutu(g, kx - 3, y + 2, f.width(kam) + 6, h - 4, 0x30FFFFFF);
			g.text(f, kam, kx, y + (h - 8) / 2, kUst ? YAZI : SOLUK, false);
			// Kamera yolu düğmesi (nokta varsa): oynat / durdur
			var yol = KameraYolu.noktalar();
			if (!yol.isEmpty()) {
				String ys = (KameraYolu.oynuyor() ? "■ " : "▶ ") + Tekrar.t("Yol") + " " + yol.size();
				int yw = f.width(ys) + 8, yx = kx - 8 - yw;
				boolean yUst = etk && icinde(mx, my, yx, y + 3, yw, h - 6);
				if (etk) al.ekle("yolOynat", yx, y + 3, yw, h - 6);
				kutu(g, yx, y + 3, yw, h - 6, KameraYolu.oynuyor() ? 0xC00E7490 : yUst ? 0x6022D3EE : 0x3022D3EE);
				g.text(f, ys, yx + 4, y + (h - 8) / 2, YOL, false);
				kx = yx;
			}
			// Zaman çizelgesi
			int cx = tx + f.width(sure) + 10, cw = kx - 10 - cx;
			if (cw > 30) {
				int cy = y + h / 2 - 2;
				boolean zUst = etk && (icinde(mx, my, cx - 2, y, cw + 4, h) || surukle >= 0);
				if (etk) al.ekle("zaman", cx, y, cw, h);
				cizelge(g, o, cx, cy, cw, zUst ? 5 : 4, oran);
				// Kamera yolu: noktalar (camgöbeği) ve aralarındaki çizgi; tıkla: oraya git, sağ tık: sil
				if (!yol.isEmpty()) {
					long s = Math.max(1, o.sure());
					int alt = cy + (zUst ? 5 : 4) + 2;
					int ilk = cx + (int) (cw * (yol.get(0).zaman() / (double) s)), son = cx + (int) (cw * (yol.get(yol.size() - 1).zaman() / (double) s));
					g.fill(ilk, alt + 1, son + 1, alt + 2, 0x8022D3EE);
					for (int i = 0; i < yol.size(); i++) {
						boolean suruklenen = etk && i == IzlemeEkrani.yolSurukle;
						long nz = suruklenen ? IzlemeEkrani.yolSurukleZaman : yol.get(i).zaman();
						int nx = cx + (int) (cw * (nz / (double) s));
						boolean nUst = etk && icinde(mx, my, nx - 2, alt - 1, 5, 6);
						if (i == KameraYolu.seciliNokta) g.fill(nx - 2, alt - 1, nx + 3, alt + 4, 0xFFFFFFFF);
						g.fill(nx - 1, alt, nx + 2, alt + 3, nUst || suruklenen ? YAZI : YOL);
						if (etk) al.ekle("yol:" + i, nx - 2, alt - 1, 5, 6);
					}
				}
				if (zUst && surukle < 0 && mx >= cx && mx <= cx + cw) {
					// Fare nereyi gösteriyor: küçük süre balonu
					String ip = sureYazi((long) ((mx - cx) / (double) cw * o.sure()));
					int iw = f.width(ip) + 6;
					kutu(g, mx - iw / 2, y + h + 2, iw, 11, 0xE0101014);
					g.text(f, ip, mx - iw / 2 + 3, y + h + 4, YAZI, false);
				}
			}
		}

		static boolean icinde(double mx, double my, int x, int y, int w, int h) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	static int karistir(int a, int b, float t) {
		return TekrarPaneli.karistir(a, b, t);
	}

	static final int ISARET = 0xFFFACC15, YOL = 0xFF22D3EE;

	/** Olay işaretinin rengi: ölüm kırmızı, hasar turuncu, F7 işareti sarı */
	static int olayRengi(String tur) {
		return "olum".equals(tur) ? KIRMIZI : "hasar".equals(tur) ? 0xFFF59E0B : "isaret".equals(tur) ? ISARET : 0xFF60A5FA;
	}

	/** Zaman çizelgesi: dolu kısım, olay işaretleri, konum (oran: gösterilen yer 0-1) */
	static void cizelge(Ciz g, Oynatici o, int x, int y, int w, int hh, float oran) {
		long s = Math.max(1, o.sure());
		g.fill(x, y, x + w, y + hh, 0x40FFFFFF);
		int dolu = (int) (w * Math.max(0, Math.min(1, oran)));
		g.fill(x, y, x + dolu, y + hh, vurgu());
		for (Oynatici.Olay ol : o.olaylar) {
			int ox = x + (int) (w * ((ol.zaman() - o.bas) / (double) s));
			int renk = olayRengi(ol.tur());
			if ("isaret".equals(ol.tur())) {
				// F7 işareti: üstte küçük sarı elmas
				g.fill(ox, y - 4, ox + 1, y + hh + 2, renk);
				g.fill(ox - 1, y - 3, ox + 2, y - 2, renk);
				g.fill(ox - 2, y - 2, ox + 3, y - 1, renk);
				g.fill(ox - 1, y - 1, ox + 2, y, renk);
			} else {
				g.fill(ox, y - 2, ox + 1, y + hh + 2, renk);
			}
		}
		g.fill(x + dolu - 1, y - 2, x + dolu + 2, y + hh + 2, YAZI);
	}

	private static void kayitGostergesi(Ciz g, Minecraft mc) {
		if (!Kaydedici.kayitta()) return;
		Font f = mc.font;
		long ms = Kaydedici.elleSure();
		if (Kaydedici.otomatikte()) {
			// Otomatik kayıt: göze batmayan küçük nokta (F7 = işaret)
			String m = Tekrar.t("OTO");
			int w = g.guiWidth();
			int bw = (int) (f.width(m) * 0.75f) + 14;
			int x = w - bw - 4, y = 4;
			kutu(g, x, y, bw, 10, 0x60101014);
			g.fill(x + 4, y + 3, x + 7, y + 6, (System.currentTimeMillis() / 900) % 2 == 0 ? 0xC0EF4444 : 0x807F1D1D);
			kucuk(g, f, m, x + 10, y + 2, 0xB09CA3AF, 200);
			return;
		}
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
