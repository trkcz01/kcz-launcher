package com.kcz.client.tekrar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.kcz.client.KczClient;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Tus;

import net.minecraft.client.gui.screens.Screen;

/**
 * Tekrarlar: kayıtlı tekrarların listesi (İzle / Sil / Klasör) ve kayıt ayarları
 * (F7 elle kayıt, sürekli kayıt: son 2 / 5 / 10 dakika). Ana menüde sol üstte ve F9 Kayıt menüsünde.
 */
public final class TekrarlarEkrani extends TekrarPaneli {
	private record Kayit(Path yol, long boyut, long tarih, TekrarDosyasi.Icerik ozet) {
	}

	/** Dosya özeti önbelleği (yol → boyut, değişme zamanı, özet) */
	private record Onbellek(long boyut, FileTime degisme, TekrarDosyasi.Icerik ozet) {
	}

	private static final Map<Path, Onbellek> ONBELLEK = new ConcurrentHashMap<>();
	private volatile List<Kayit> liste = null;
	private int kaydir = 0;
	private String silinecek = null, izlenecek = null;
	private long silZamani = 0, izleZamani = 0;
	private String hata = null;

	public TekrarlarEkrani(Screen onceki) {
		super(Tekrar.t("Tekrarlar"), onceki);
		yenile();
	}

	@Override
	protected int genislik() {
		return 480;
	}

	@Override
	protected int yukseklik() {
		return 250;
	}

	private void yenile() {
		liste = null;
		Thread t = new Thread(() -> {
			List<Kayit> l = new ArrayList<>();
			Path k = Kaydedici.klasor();
			if (Files.isDirectory(k)) {
				try (Stream<Path> s = Files.list(k)) {
					for (Path p : s.filter(p -> p.getFileName().toString().endsWith(TekrarDosyasi.UZANTI)).toList()) {
						try {
							long boyut = Files.size(p);
							FileTime fz = Files.getLastModifiedTime(p);
							Onbellek o = ONBELLEK.get(p);
							if (o == null || o.boyut() != boyut || !o.degisme().equals(fz)) {
								o = new Onbellek(boyut, fz, TekrarDosyasi.ozet(p));
								ONBELLEK.put(p, o);
							}
							long tarih = o.ozet().bilgi().has("tarih") ? o.ozet().bilgi().get("tarih").getAsLong() : fz.toMillis();
							l.add(new Kayit(p, boyut, tarih, o.ozet()));
						} catch (IOException ignored) {
						}
					}
				} catch (IOException e) {
					KczClient.LOG.warn("Tekrar klasörü okunamadı: {}", e.toString());
				}
			}
			l.sort(Comparator.comparingLong(Kayit::tarih).reversed());
			liste = l;
		}, "KCZ Tekrar listesi");
		t.setDaemon(true);
		t.start();
	}

	@Override
	protected boolean tiklandi(String id, Fare e) {
		var mc = this.minecraft;
		hata = null;
		switch (id) {
			case "kayit" -> {
				Tekrar.kayitTusu(mc);
				return true;
			}
			case "halka" -> {
				Tekrar.halkaAyarla(!Tekrar.ayar().tekrarHalka);
				return true;
			}
			case "simdiKaydet" -> {
				String ad = Tekrar.klipIleKaydet(mc);
				if (ad == null) hata = Tekrar.t("Sürekli kayıt çalışmıyor");
				else new Thread(() -> {
					try {
						Thread.sleep(1500);
					} catch (InterruptedException ignored) {
					}
					mc.execute(this::yenile);
				}).start();
				return true;
			}
			case "klasor" -> {
				try {
					Files.createDirectories(Kaydedici.klasor());
				} catch (IOException ignored) {
				}
				TekrarSurum.klasorAc(Kaydedici.klasor());
				return true;
			}
			case "yenile" -> {
				yenile();
				return true;
			}
			default -> {
			}
		}
		if (id.startsWith("dakika:")) {
			Tekrar.ayar().tekrarDakika = Integer.parseInt(id.substring(7));
			com.kcz.client.Ayar.kaydet();
			return true;
		}
		if (id.startsWith("izle:")) {
			String ad = id.substring(5);
			if (mc.level != null && Oynatici.aktif() == null && !(ad.equals(izlenecek) && System.currentTimeMillis() - izleZamani < 4000)) {
				// Dünyadan çıkılacak: bir kere daha tıklayınca
				izlenecek = ad;
				izleZamani = System.currentTimeMillis();
				hata = Tekrar.t("İzlemek için dünyadan çıkılacak · tekrar tıkla");
				return true;
			}
			izlenecek = null;
			Path p = Kaydedici.klasor().resolve(ad);
			String h = Oynatici.ac(p);
			if (h != null) {
				hata = Tekrar.t(h);
				if (mc.gui.screen() != this) mc.gui.setScreen(this);
			}
			return true;
		}
		if (id.startsWith("sil:")) {
			String ad = id.substring(4);
			if (ad.equals(silinecek) && System.currentTimeMillis() - silZamani < 4000) {
				try {
					Files.deleteIfExists(Kaydedici.klasor().resolve(ad));
				} catch (IOException ex) {
					hata = Tekrar.t("Silinemedi: ") + ex.getMessage();
				}
				silinecek = null;
				yenile();
			} else {
				silinecek = ad;
				silZamani = System.currentTimeMillis();
			}
			return true;
		}
		return false;
	}

	@Override
	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		Alan l = alan("liste");
		if (l != null && l.icinde(x, y)) {
			kaydir = Math.max(0, kaydir - (int) Math.signum(dikey));
			return true;
		}
		return super.tekerlek(x, y, yatay, dikey);
	}

	@Override
	protected boolean tusBas(Tus t) {
		if (t.eslesir(Tekrar.KAYIT)) {
			Tekrar.kayitTusu(this.minecraft);
			return true;
		}
		return super.tusBas(t);
	}

	@Override
	protected void icerik(Ciz g, int mx, int my, long simdi) {
		int lx = px + 10, ly = py + (BASLIK - 16) / 2;
		g.text(this.font, Tekrar.t("Tekrarlar"), lx, ly, YAZI, false);
		String durum;
		int renk;
		if (Kaydedici.kayitta()) {
			durum = Tekrar.t("Kaydediyor") + " · " + Izleyici.sureYazi(Kaydedici.elleSure()) + " · " + Izleyici.boyutYazi(Kaydedici.elleBoyut());
			renk = KIRMIZI;
		} else if (Kaydedici.halkada()) {
			durum = Tekrar.t("Sürekli kayıt açık · son {n} dk tutuluyor").replace("{n}", String.valueOf(Kaydedici.geriDakika()));
			renk = YESIL;
		} else {
			durum = Tekrar.t("3D tekrar: kaydet, sonra ikinci kişi gibi izle");
			renk = SOLUK;
		}
		kutu(g, lx, ly + 11, 4, 4, renk);
		kucukYazi(g, sigdir(durum, (int) ((pw - 140) / 0.75f)), lx + 7, ly + 10, SOLUK);

		int ic = 10;
		int solX = px + ic, solW = (int) ((pw - ic * 3) * 0.42f);
		int sagX = solX + solW + ic, sagW = px + pw - ic - sagX;
		int y = py + BASLIK + 8;
		solSutun(g, solX, y, solW, mx, my);
		g.fill(sagX - ic / 2, y, sagX - ic / 2 + 1, py + ph - 8, cizgi);
		sagSutun(g, sagX, y, sagW, py + ph - 8 - y, mx, my, simdi);
	}

	private void solSutun(Ciz g, int x, int y, int w, int mx, int my) {
		boolean dunyada = this.minecraft.level != null && Oynatici.aktif() == null;
		// Elle kayıt
		bolum(g, Tekrar.t("KAYIT"), x, y);
		String tus = Tekrar.KAYIT.getTranslatedKeyMessage().getString();
		String tusY = Tekrar.t("Tuş: ") + tus;
		kucukYazi(g, tusY, x + w - this.font.width(tusY) * 0.75f, y + 1, COK_SOLUK);
		y += 11;
		String k = Kaydedici.kayitta() ? Tekrar.t("Kaydı bitir") + " (" + tus + ")" : Tekrar.t("Kaydı başlat") + " (" + tus + ")";
		dugme(g, "kayit", dunyada ? k : Tekrar.t("Kayıt için dünyaya gir"), x, y, w, 18, mx, my, dunyada, Kaydedici.kayitta());
		y += 18 + 10;

		// Sürekli kayıt
		bolum(g, Tekrar.t("SÜREKLİ KAYIT"), x, y);
		y += 11;
		boolean acik = Tekrar.ayar().tekrarHalka;
		String ad = Tekrar.t("Son dakikaları hep tut");
		Alan a = ekle("halka", x, y - 1, w, 13);
		boolean ust = a.icinde(mx, my);
		g.text(this.font, sigdir(ad, w - 30), x, y + 2, acik || ust ? YAZI : SOLUK, false);
		anahtar(g, "halka", x + w - 22, y + 1, 22, 11, acik, ust);
		y += 16;
		String[] dk = { "2", "5", "10" };
		String[] dkY = { "2 " + Tekrar.t("dk"), "5 " + Tekrar.t("dk"), "10 " + Tekrar.t("dk") };
		secim(g, "dakika", dk, dkY, String.valueOf(Kaydedici.geriDakika()), x, y, w, 16, mx, my);
		y += 16 + 5;
		String f8 = KczClient.KLIP.getTranslatedKeyMessage().getString();
		String not = Tekrar.t("Açıkken {tus} (klip) son dakikaları tekrar olarak da kaydeder. Bilgisayarda sadece seçtiğin kadarı tutulur, eskisi kendiliğinden silinir.")
				.replace("{tus}", f8);
		List<String> sat = sar(not, (int) (w / 0.75f), 4);
		for (int i = 0; i < sat.size(); i++) kucukYazi(g, sat.get(i), x, y + i * 8, COK_SOLUK);
		y += sat.size() * 8 + 5;
		boolean halkada = Kaydedici.halkada();
		dugme(g, "simdiKaydet", Tekrar.t("Son {n} dk'yı şimdi kaydet").replace("{n}", String.valueOf(Kaydedici.geriDakika())), x, y, w, 18, mx, my,
				halkada && Oynatici.aktif() == null, false);
		y += 18 + 10;

		// İzleme ipucu
		bolum(g, Tekrar.t("İZLERKEN"), x, y);
		y += 10;
		String ip = Tekrar.t("Sol tık: birini seç · 1-5: kamera · K: durdur · ←/→: sar · ↑/↓: hız · Esc: menü");
		List<String> ips = sar(ip, (int) (w / 0.75f), 5);
		int alt = py + ph - 8;
		for (int i = 0; i < ips.size() && y + i * 8 + 7 < alt; i++) kucukYazi(g, ips.get(i), x, y + i * 8, COK_SOLUK);
	}

	private void sagSutun(Ciz g, int x, int y, int w, int h, int mx, int my, long simdi) {
		bolum(g, Tekrar.t("KAYITLI TEKRARLAR"), x, y);
		int ly = y + 11, altH = 18, lh = h - 11 - altH - 5;
		kutu(g, x, ly, w, lh, cizgi);
		kutu(g, x + 1, ly + 1, w - 2, lh - 2, com.kcz.client.Ayar.ac(zemin, 0.02f));
		ekle("liste", x, ly, w, lh);
		List<Kayit> l = liste;
		if (l == null) {
			String m = Tekrar.t("Yükleniyor…");
			g.text(this.font, m, x + (w - this.font.width(m)) / 2, ly + lh / 2 - 4, SOLUK, false);
		} else if (l.isEmpty()) {
			String m1 = Tekrar.t("Henüz tekrar yok");
			String m2 = Tekrar.t("Dünyadayken {tus} ile kaydı başlat, bitirince burada görünür")
					.replace("{tus}", Tekrar.KAYIT.getTranslatedKeyMessage().getString());
			List<String> s = sar(m2, (int) ((w - 16) / 0.75f), 3);
			int cy = ly + lh / 2 - 6 - s.size() * 4;
			g.text(this.font, m1, x + (w - this.font.width(m1)) / 2, cy, SOLUK, false);
			for (int i = 0; i < s.size(); i++) kucukYazi(g, s.get(i), x + (w - this.font.width(s.get(i)) * 0.75f) / 2f, cy + 12 + i * 8, COK_SOLUK);
		} else {
			int sh = 28, sigan = Math.max(1, (lh - 4) / sh);
			kaydir = Math.max(0, Math.min(kaydir, l.size() - sigan));
			g.enableScissor(x + 1, ly + 1, x + w - 1, ly + lh - 1);
			for (int i = kaydir; i < l.size() && i < kaydir + sigan; i++) satir(g, l.get(i), x + 3, ly + 3 + (i - kaydir) * sh, w - 6, sh - 2, mx, my, simdi);
			g.disableScissor();
			if (l.size() > sigan) {
				String s = (kaydir + 1) + "-" + Math.min(l.size(), kaydir + sigan) + " / " + l.size();
				kucukYazi(g, s, x + w - this.font.width(s) * 0.75f - 3, y + 1, COK_SOLUK);
			}
		}
		int by = ly + lh + 5;
		String klasor = Tekrar.t("Klasör");
		int kw = this.font.width(klasor) + 14;
		if (hata != null) {
			kucukYazi(g, sigdir(hata, (int) ((w - kw - 8) / 0.75f)), x, by + 6, SARI);
		} else {
			String yer = Tekrar.t("Her dosya kendi bilgisayarında kalır");
			kucukYazi(g, sigdir(yer, (int) ((w - kw - 8) / 0.75f)), x, by + 6, COK_SOLUK);
		}
		dugme(g, "klasor", klasor, x + w - kw, by, kw, altH, mx, my, true, false);
	}

	private void satir(Ciz g, Kayit k, int x, int y, int w, int h, int mx, int my, long simdi) {
		boolean ust = mx >= x && mx < x + w && my >= y && my < y + h;
		kutu(g, x, y, w, h, ust ? kartUstu : kart);
		String ad = k.yol().getFileName().toString();
		String izle = Tekrar.t("İzle");
		boolean silOnay = ad.equals(silinecek) && simdi - silZamani < 4000;
		String sil = silOnay ? Tekrar.t("Emin misin?") : Tekrar.t("Sil");
		int iw = cipGen(izle) + 6, sw = cipGen(sil);
		int sx = x + w - 4 - sw, ix = sx - 3 - iw, cy = y + (h - 12) / 2;
		cip(g, "izle:" + ad, izle, ix, cy, iw, 12, mx, my, false);
		cip(g, "sil:" + ad, sil, sx, cy, sw, 12, mx, my, silOnay);
		int metinW = ix - 6 - (x + 6);
		g.text(this.font, sigdir(zamanYazi(k.tarih()) + "  ·  " + Izleyici.sureYazi(k.ozet().son() - k.ozet().baslangic()), metinW), x + 6, y + 4, YAZI,
				false);
		String alt = aciklama(k.ozet().bilgi(), k.yol()) + " · " + Izleyici.boyutYazi(k.boyut());
		kucukYazi(g, sigdir(alt, (int) (metinW / 0.75f)), x + 6, y + 15, COK_SOLUK);
	}

	/** "OxeS · TRkcz · minecraft:overworld" gibi */
	static String aciklama(JsonObject b, Path yol) {
		List<String> p = new ArrayList<>();
		if (b.has("sunucu") && !b.get("sunucu").getAsString().isEmpty()) p.add(b.get("sunucu").getAsString());
		if (b.has("oyuncu")) p.add(b.get("oyuncu").getAsString());
		if (b.has("surum")) p.add(b.get("surum").getAsString());
		if (p.isEmpty()) p.add(yol.getFileName().toString());
		return String.join(" · ", p);
	}

	private static String zamanYazi(long ms) {
		LocalDateTime z = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
		String saat = String.format("%02d:%02d", z.getHour(), z.getMinute());
		LocalDate bugun = LocalDate.now();
		if (z.toLocalDate().equals(bugun)) return Tekrar.t("bugün") + " " + saat;
		if (z.toLocalDate().equals(bugun.minusDays(1))) return Tekrar.t("dün") + " " + saat;
		return String.format("%02d.%02d.%d %s", z.getDayOfMonth(), z.getMonthValue(), z.getYear(), saat);
	}
}
