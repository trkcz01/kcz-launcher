package com.kcz.client.tekrar;

import java.nio.file.Files;
import java.nio.file.Path;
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
		return 430;
	}

	@Override
	protected int yukseklik() {
		return 282;
	}

	private long temizleZamani = 0, sahneSilZamani = 0;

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
			case "yolEkle" -> KameraYolu.ekle(this.minecraft);
			case "yolOynat" -> {
				onClose();
				KameraYolu.oynatDurdur(this.minecraft);
			}
			case "yolTemizle" -> {
				if (System.currentTimeMillis() - temizleZamani < 4000) {
					KameraYolu.temizle();
					temizleZamani = 0;
				} else temizleZamani = System.currentTimeMillis();
			}
			case "sahneGeri" -> KameraYolu.sahneDegistir(-1);
			case "sahneIleri" -> KameraYolu.sahneDegistir(1);
			case "sahneYeni" -> KameraYolu.yeniSahne();
			case "sahneSil" -> {
				if (System.currentTimeMillis() - sahneSilZamani < 4000) {
					KameraYolu.sahneSil();
					sahneSilZamani = 0;
				} else sahneSilZamani = System.currentTimeMillis();
			}
			case "yolTasi" -> KameraYolu.konumaTasi(this.minecraft);
			case "yolGecis" -> KameraYolu.gecisDegistir();
			case "yolTakip" -> KameraYolu.takipDegistir();
			case "yolCizgi" -> KameraYolu.cizgi = !KameraYolu.cizgi;
			case "videoBoyut" -> TekrarVideo.boyut = (TekrarVideo.boyut + 1) % TekrarVideo.BOYUT_AD.length;
			case "videoKalite" -> TekrarVideo.kalite = (TekrarVideo.kalite + 1) % TekrarVideo.KALITE_AD.length;
			case "video" -> {
				String h = TekrarVideo.baslat(this.minecraft);
				if (h != null) Tekrar.bildir(Tekrar.t(h));
			}
			case "videoKlasor" -> {
				Path k = Kaydedici.klasor().resolve("videolar");
				try {
					Files.createDirectories(k);
				} catch (java.io.IOException ignored) {
				}
				TekrarSurum.klasorAc(k);
			}
			case "editor" -> {
				String h = TekrarVideo.editordeAc(TekrarVideo.sonVideo);
				Tekrar.bildir(h != null ? Tekrar.t(h) : Tekrar.t("KCZ Editör'de açılıyor…"));
			}
			case "cik" -> o.kapat(new TitleScreen());
			case "liste" -> o.kapat(new TekrarlarEkrani(new TitleScreen()));
			case "zaman" -> {
				surukluyor = true;
				surukleOran = oran(e.x());
				return true;
			}
			default -> {
				if (id.startsWith("fps:")) TekrarVideo.fps = Integer.parseInt(id.substring(4));
				else if (id.startsWith("hiz:")) o.hizAyarla(Float.parseFloat(id.substring(4)));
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
		// Küçük ekranda (GUI ölçeği büyük) aralar daralır, açıklama tek satır olur
		boolean dar = ph < yukseklik() - 4;
		int ara = dar ? 6 : 10;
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
			int renk = Izleyici.olayRengi(ol.tur());
			g.fill(ox, y + 3, ox + 1, y + 13, renk);
			if ("isaret".equals(ol.tur())) g.fill(ox - 1, y + 1, ox + 2, y + 3, renk);
		}
		for (KameraYolu.Nokta n : KameraYolu.noktalar()) {
			int nx = zx + (int) (zw * (n.zaman() / (double) Math.max(1, o.sure())));
			g.fill(nx - 1, y + 12, nx + 2, y + 15, Izleyici.YOL);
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
		y += bh + ara;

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
		y += bh + ara;

		// Kamera yolu (sinema modu): başlıkta sahne seçimi
		bolum(g, Tekrar.t("KAMERA YOLU"), x, y);
		{
			boolean sahneSilOnay = System.currentTimeMillis() - sahneSilZamani < 4000;
			String ss = sahneSilOnay ? Tekrar.t("Emin misin?") : Tekrar.t("Sahneyi sil"), yeni = "+ " + Tekrar.t("Yeni sahne");
			String ad = KameraYolu.sahne().ad + " (" + (KameraYolu.sahneSirasi() + 1) + "/" + KameraYolu.sahneSayisi() + ")";
			int sw = cipGen(ss), yw = cipGen(yeni), aw = cipGen(ad), ok = cipGen("▶");
			int cx = x + w - sw;
			cip(g, "sahneSil", ss, cx, y - 2, sw, 11, mx, my, sahneSilOnay);
			cx -= yw + 3;
			cip(g, "sahneYeni", yeni, cx, y - 2, yw, 11, mx, my, false);
			cx -= ok + 3;
			cip(g, "sahneIleri", "▶", cx, y - 2, ok, 11, mx, my, false);
			cx -= aw + 1;
			kutu(g, cx, y - 2, aw, 11, alfa(0xFFFFFF, 0.06f));
			kucukYazi(g, ad, cx + 5, y + 1, Izleyici.YOL);
			cx -= ok + 1;
			cip(g, "sahneGeri", "◀", cx, y - 2, ok, 11, mx, my, false);
		}
		y += 11;
		var yol = KameraYolu.noktalar();
		String ny = Tekrar.YOL_NOKTA.getTranslatedKeyMessage().getString(), oy2 = Tekrar.YOL_OYNAT.getTranslatedKeyMessage().getString();
		String ek = Tekrar.t("Nokta ekle") + " (" + ny + ")", oyn = (KameraYolu.oynuyor() ? Tekrar.t("Durdur") : Tekrar.t("Yolu oynat")) + " (" + oy2 + ")";
		boolean temizOnay = System.currentTimeMillis() - temizleZamani < 4000;
		String tm = temizOnay ? Tekrar.t("Emin misin?") : Tekrar.t("Temizle");
		int ew = this.font.width(ek) + 14, ow2 = this.font.width(oyn) + 14, tw = this.font.width(tm) + 14;
		int dx = x + w - tw;
		dugme(g, "yolTemizle", tm, dx, y, tw, 16, mx, my, !yol.isEmpty(), false);
		dx -= ow2 + 4;
		dugme(g, "yolOynat", oyn, dx, y, ow2, 16, mx, my, yol.size() >= 2, true);
		dx -= ew + 4;
		dugme(g, "yolEkle", ek, dx, y, ew, 16, mx, my, true, false);
		String yd = yol.isEmpty() ? Tekrar.t("Nokta yok: kamerayı ayarla, {tus} ile ekle").replace("{tus}", ny)
				: yol.size() + " " + Tekrar.t("nokta") + " · " + Izleyici.sureYazi(yol.get(0).zaman()) + " → " + Izleyici.sureYazi(yol.get(yol.size() - 1).zaman());
		kucukYazi(g, sigdir(yd, (int) ((dx - 6 - x) / 0.75f)), x, y + 5, yol.isEmpty() ? COK_SOLUK : Izleyici.YOL);
		y += 16 + 4;
		{
			// Yol ayarları: seçili noktayı taşı, geçiş, takip, dünyada çizgi
			var sh = KameraYolu.sahne();
			String[][] c = { { "yolTasi", Tekrar.t("Seçili noktayı buraya taşı") }, { "yolGecis", Tekrar.t("Geçiş: ") + (sh.duz ? Tekrar.t("Düz") : Tekrar.t("Yumuşak")) },
					{ "yolTakip", sh.takip != Integer.MIN_VALUE ? Tekrar.t("Bakış: ") + sh.takipAdi : Tekrar.t("Bakış: noktalardaki gibi") },
					{ "yolCizgi", Tekrar.t("Dünyada çizgi: ") + (KameraYolu.cizgi ? Tekrar.t("açık") : Tekrar.t("kapalı")) } };
			int cx = x;
			for (String[] s : c) {
				int cw2 = cipGen(s[1]);
				if (cx + cw2 > x + w) break;
				cip(g, s[0], s[1], cx, y, cw2, 12, mx, my, false);
				cx += cw2 + 4;
			}
		}
		y += 12 + ara - 1;

		// Videoya çevirme (kamera yolu, kare kare)
		bolum(g, Tekrar.t("VİDEO"), x, y);
		y += 11;
		secim(g, "fps", new String[] { "30", "60" }, new String[] { "30 fps", "60 fps" }, String.valueOf(TekrarVideo.fps), x, y, 92, 16, mx, my);
		String vc = Tekrar.t("Videoya çevir");
		int vw = this.font.width(vc) + 16;
		dugme(g, "video", vc, x + 96, y, vw, 16, mx, my, yol.size() >= 2, true);
		Path son = TekrarVideo.sonVideo;
		boolean mp4 = son != null && son.getFileName().toString().endsWith(".mp4") && Files.isRegularFile(son);
		String ed = Tekrar.t("Editörde aç"), kl = Tekrar.t("Klasör");
		int edw = this.font.width(ed) + 14, klw = this.font.width(kl) + 14;
		dugme(g, "videoKlasor", kl, x + w - klw, y, klw, 16, mx, my, true, false);
		dugme(g, "editor", ed, x + w - klw - 4 - edw, y, edw, 16, mx, my, mp4, false);
		y += 16 + 4;
		{
			String b = Tekrar.t("Boyut: ") + Tekrar.t(TekrarVideo.BOYUT_AD[TekrarVideo.boyut]), k = Tekrar.t("Kalite: ") + Tekrar.t(TekrarVideo.KALITE_AD[TekrarVideo.kalite]);
			int bw2 = cipGen(b), kw2 = cipGen(k);
			cip(g, "videoBoyut", b, x, y, bw2, 12, mx, my, false);
			cip(g, "videoKalite", k, x + bw2 + 4, y, kw2, 12, mx, my, false);
		}
		y += 12 + 4;
		String tus = KczClient.KLIP.getTranslatedKeyMessage().getString();
		String m = TekrarVideo.sonDurum != null ? TekrarVideo.sonDurum
				: yol.size() >= 2 ? Tekrar.t("Kamera yolu kare kare, takılmadan videoya çevrilir (ses girmez). Esc: durdur.")
						: Tekrar.t("Önce kamera yolu yap. {tus} ise son saniyeleri ekran kaydı olarak alır.").replace("{tus}", tus);
		List<String> sat = sar(m, (int) (w / 0.75f), dar ? 1 : 2);
		for (int i = 0; i < sat.size(); i++) kucukYazi(g, sat.get(i), x, y + i * 8, TekrarVideo.sonDurum != null ? SOLUK : COK_SOLUK);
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
