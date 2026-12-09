package com.kcz.client.tekrar;

import java.io.IOException;
import java.io.InputStream;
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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.kcz.client.Ayar;
import com.kcz.client.KczClient;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Doku;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.screens.Screen;

/**
 * Tekrarlar: kayıtlı tekrarların listesi (küçük resim, ★ işaret sayısı, sıralama, İzle / Ad / Sil / Klasör) ve
 * kayıt biçimi: Otomatik (dünyaya girince kendiliğinden, GB sınırıyla), Elle (F7), Son X dk (sürekli).
 * Ana menüde sol üstte ve F9 Kayıt menüsünde.
 */
public final class TekrarlarEkrani extends TekrarPaneli {
	private record Kayit(Path yol, long boyut, long tarih, TekrarDosyasi.Icerik ozet, boolean yolVar) {
		String ad() {
			String a = yol.getFileName().toString();
			return a.endsWith(TekrarDosyasi.UZANTI) ? a.substring(0, a.length() - TekrarDosyasi.UZANTI.length()) : a;
		}

		boolean oto() {
			return yol.getFileName().toString().startsWith(Kaydedici.OTO_ONEK);
		}

		/** Adı kendiliğinden verilmiş mi (Tekrar-tarih / Oto-tarih): öyleyse başlıkta tarih yazılır */
		boolean hazirAd() {
			String a = ad();
			return a.matches("(Tekrar|Oto)-\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}(-\\d+)?");
		}

		long sure() {
			return ozet.son() - ozet.baslangic();
		}

		int isaret() {
			return ozet.bilgi().has("_isaret") ? ozet.bilgi().get("_isaret").getAsInt() : 0;
		}
	}

	/** Dosya özeti önbelleği (yol → boyut, değişme zamanı, özet) */
	private record Onbellek(long boyut, FileTime degisme, TekrarDosyasi.Icerik ozet) {
	}

	private static final Map<Path, Onbellek> ONBELLEK = new ConcurrentHashMap<>();
	/** Sıralama: 0 tarih, 1 süre, 2 boyut, 3 ad */
	private static int sira = 0;
	private static final String[] SIRA_AD = { "Tarih", "Süre", "Boyut", "Ad" };

	private volatile List<Kayit> liste = null;
	private volatile long otoToplam = 0;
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
		return 500;
	}

	@Override
	protected int yukseklik() {
		return 270;
	}

	/** Ad değiştirme ekranından dönünce */
	void yenidenYukle() {
		yenile();
	}

	private void yenile() {
		liste = null;
		KAPAK_YOK.clear();
		Thread t = new Thread(() -> {
			List<Kayit> l = new ArrayList<>();
			long oto = 0;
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
							Kayit ky = new Kayit(p, boyut, tarih, o.ozet(), Files.exists(KameraYolu.dosyasi(p)));
							if (ky.oto()) oto += boyut;
							l.add(ky);
						} catch (IOException ignored) {
						}
					}
				} catch (IOException e) {
					KczClient.LOG.warn("Tekrar klasörü okunamadı: {}", e.toString());
				}
			}
			sirala(l);
			otoToplam = oto;
			liste = l;
		}, "KCZ Tekrar listesi");
		t.setDaemon(true);
		t.start();
	}

	private static void sirala(List<Kayit> l) {
		Comparator<Kayit> c = switch (sira) {
			case 1 -> Comparator.comparingLong(Kayit::sure).reversed();
			case 2 -> Comparator.comparingLong(Kayit::boyut).reversed();
			case 3 -> Comparator.comparing((Kayit k) -> k.ad().toLowerCase(java.util.Locale.ROOT));
			default -> Comparator.comparingLong(Kayit::tarih).reversed();
		};
		l.sort(c);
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
			case "simdiKaydet" -> {
				String ad = Tekrar.klipIleKaydet(mc);
				if (ad == null) hata = Tekrar.t("Sürekli kayıt çalışmıyor");
				else sonraYenile(1500);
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
			case "yukle" -> {
				dosyaYukle();
				return true;
			}
			case "sirala" -> {
				sira = (sira + 1) % SIRA_AD.length;
				List<Kayit> l = liste;
				if (l != null) {
					List<Kayit> y = new ArrayList<>(l);
					sirala(y);
					liste = y;
				}
				kaydir = 0;
				return true;
			}
			default -> {
			}
		}
		if (id.startsWith("mod:")) {
			Tekrar.modAyarla(id.substring(4));
			sonraYenile(800);
			return true;
		}
		if (id.startsWith("dakika:")) {
			Tekrar.ayar().tekrarDakika = Integer.parseInt(id.substring(7));
			Ayar.kaydet();
			return true;
		}
		if (id.startsWith("sinir:")) {
			Tekrar.ayar().tekrarSinirGb = Integer.parseInt(id.substring(6));
			Ayar.kaydet();
			TekrarDosyasi.arkaPlanda(() -> {
				Kaydedici.sinirTemizle();
				mc.execute(this::yenile);
			});
			return true;
		}
		if (id.startsWith("izle:")) {
			String ad = id.substring(5);
			if (mc.level != null && Oynatici.aktif() == null && !(ad.equals(izlenecek) && System.currentTimeMillis() - izleZamani < 4000)) {
				// Dünyadan çıkılacak: bir kere daha tıklayınca
				izlenecek = ad;
				izleZamani = System.currentTimeMillis();
				hata = Kaydedici.kayitta() ? Tekrar.t("Kayıt sürüyor: izlemek için dünyadan çıkılacak (kayıt kaydedilir) · tekrar tıkla")
						: Tekrar.t("İzlemek için dünyadan çıkılacak · tekrar tıkla");
				return true;
			}
			izlenecek = null;
			// Otomatik kayıt dünyadan çıkınca kendiliğinden kaydedilir; elle kayıt da öyle
			if (Kaydedici.kayitta()) Kaydedici.baglantiKoptu(null);
			Path p = Kaydedici.klasor().resolve(ad);
			String h = Oynatici.ac(p);
			if (h != null) {
				hata = Tekrar.t(h);
				if (mc.gui.screen() != this) mc.gui.setScreen(this);
			}
			return true;
		}
		if (id.startsWith("ad:")) {
			Uyum.ekranAc(new TekrarAdEkrani(this, Kaydedici.klasor().resolve(id.substring(3))));
			return true;
		}
		if (id.startsWith("sil:")) {
			String ad = id.substring(4);
			if (ad.equals(silinecek) && System.currentTimeMillis() - silZamani < 4000) {
				Path p = Kaydedici.klasor().resolve(ad);
				try {
					Files.deleteIfExists(p);
					Files.deleteIfExists(Kaydedici.kapakYolu(p));
					KameraYolu.dosyaTasi(p, null);
					kapakBirak(p);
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

	private void sonraYenile(long ms) {
		var mc = this.minecraft;
		Thread t = new Thread(() -> {
			try {
				Thread.sleep(ms);
			} catch (InterruptedException ignored) {
			}
			mc.execute(this::yenile);
		});
		t.setDaemon(true);
		t.start();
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
	public void tick() {
		super.tick();
		kapaklariKaydet();
	}

	@Override
	protected void icerik(Ciz g, int mx, int my, long simdi) {
		int lx = px + 10, ly = py + (BASLIK - 16) / 2;
		g.text(this.font, Tekrar.t("Tekrarlar"), lx, ly, YAZI, false);
		String durum;
		int renk;
		if (Kaydedici.otomatikte()) {
			durum = Tekrar.t("Otomatik kayıt") + " · " + Izleyici.sureYazi(Kaydedici.elleSure()) + " · " + Tekrar.t("F7: işaret koy");
			renk = KIRMIZI;
		} else if (Kaydedici.kayitta()) {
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
		int solX = px + ic, solW = (int) ((pw - ic * 3) * 0.40f);
		int sagX = solX + solW + ic, sagW = px + pw - ic - sagX;
		int y = py + BASLIK + 8;
		solSutun(g, solX, y, solW, mx, my);
		g.fill(sagX - ic / 2, y, sagX - ic / 2 + 1, py + ph - 8, cizgi);
		sagSutun(g, sagX, y, sagW, py + ph - 8 - y, mx, my, simdi);
	}

	private int notYaz(Ciz g, String m, int x, int y, int w, int satir, int renk) {
		List<String> sat = sar(m, (int) (w / 0.75f), satir);
		for (int i = 0; i < sat.size(); i++) kucukYazi(g, sat.get(i), x, y + i * 8, renk);
		return sat.size() * 8;
	}

	private void solSutun(Ciz g, int x, int y, int w, int mx, int my) {
		boolean dunyada = this.minecraft.level != null && Oynatici.aktif() == null;
		String mod = Tekrar.mod();
		String tus = Tekrar.KAYIT.getTranslatedKeyMessage().getString();
		bolum(g, Tekrar.t("KAYIT BİÇİMİ"), x, y);
		y += 11;
		secim(g, "mod", new String[] { "otomatik", "elle", "halka" },
				new String[] { Tekrar.t("Otomatik"), Tekrar.t("Elle"), Tekrar.t("Son {n} dk").replace("{n}", String.valueOf(Kaydedici.geriDakika())) }, mod, x, y,
				w, 16, mx, my);
		y += 16 + 7;

		switch (mod) {
			case "otomatik" -> {
				String d;
				int r;
				if (Kaydedici.otomatikte()) {
					d = Tekrar.t("Kaydediyor") + " · " + Izleyici.sureYazi(Kaydedici.elleSure()) + " · " + Izleyici.boyutYazi(Kaydedici.elleBoyut());
					r = KIRMIZI;
				} else if (Kaydedici.kayitta()) {
					d = Tekrar.t("Elle kayıt sürüyor");
					r = SARI;
				} else {
					d = dunyada ? Tekrar.t("Başlatılıyor…") : Tekrar.t("Dünyaya girince kendiliğinden başlar");
					r = SOLUK;
				}
				kutu(g, x, y + 2, 4, 4, r);
				g.text(this.font, sigdir(d, w - 8), x + 7, y, Kaydedici.otomatikte() ? YAZI : SOLUK, false);
				y += 13;
				y += notYaz(g, Tekrar.t("Her oturum kendiliğinden kaydedilir. {tus}: o ana ★ işaret koy (izlerken sarı görünür).").replace("{tus}", tus), x, y, w,
						3, COK_SOLUK) + 6;
				bolum(g, Tekrar.t("SINIR"), x, y);
				long sinir = Math.max(1, Tekrar.ayar().tekrarSinirGb) * 1024L * 1024L * 1024L;
				String kul = Izleyici.boyutYazi(otoToplam) + " / " + Tekrar.ayar().tekrarSinirGb + " GB";
				kucukYazi(g, kul, x + w - this.font.width(kul) * 0.75f, y + 1, COK_SOLUK);
				y += 11;
				int s = Tekrar.ayar().tekrarSinirGb;
				String sec = s <= 5 ? "5" : s <= 10 ? "10" : s <= 20 ? "20" : "50";
				secim(g, "sinir", new String[] { "5", "10", "20", "50" }, new String[] { "5 GB", "10 GB", "20 GB", "50 GB" }, sec, x, y, w, 16, mx, my);
				y += 16 + 4;
				float dol = Math.min(1f, otoToplam / (float) sinir);
				g.fill(x, y, x + w, y + 3, alfa(0xFFFFFF, 0.12f));
				g.fill(x, y, x + (int) (w * dol), y + 3, dol > 0.9f ? SARI : vurgu);
				y += 7;
				y += notYaz(g, Tekrar.t("Dolunca en eski otomatik kayıt silinir. Adını değiştirdiğin kayıt hiç silinmez."), x, y, w, 2, COK_SOLUK) + 4;
			}
			case "elle" -> {
				String k = Kaydedici.kayitta() ? Tekrar.t("Kaydı bitir") + " (" + tus + ")" : Tekrar.t("Kaydı başlat") + " (" + tus + ")";
				dugme(g, "kayit", dunyada ? k : Tekrar.t("Kayıt için dünyaya gir"), x, y, w, 18, mx, my, dunyada, Kaydedici.kayitta());
				y += 18 + 6;
				y += notYaz(g, Tekrar.t("{tus} ile istediğin an başlat ve bitir. Elle kayıtlar hiç kendiliğinden silinmez.").replace("{tus}", tus), x, y, w, 3,
						COK_SOLUK) + 6;
			}
			default -> {
				String[] dk = { "2", "5", "10" };
				String[] dkY = { "2 " + Tekrar.t("dk"), "5 " + Tekrar.t("dk"), "10 " + Tekrar.t("dk") };
				secim(g, "dakika", dk, dkY, String.valueOf(Kaydedici.geriDakika()), x, y, w, 16, mx, my);
				y += 16 + 5;
				String f8 = KczClient.KLIP.getTranslatedKeyMessage().getString();
				y += notYaz(g, Tekrar.t("Son dakikalar hep tutulur; {tus} (klip) onları tekrar olarak da kaydeder. Eskisi kendiliğinden silinir.")
						.replace("{tus}", f8), x, y, w, 3, COK_SOLUK) + 5;
				dugme(g, "simdiKaydet", Tekrar.t("Son {n} dk'yı şimdi kaydet").replace("{n}", String.valueOf(Kaydedici.geriDakika())), x, y, w, 18, mx, my,
						Kaydedici.halkada() && Oynatici.aktif() == null, false);
				y += 18 + 4;
				String k = Kaydedici.kayitta() ? Tekrar.t("Elle kaydı bitir") : Tekrar.t("Ayrıca elle kayıt");
				dugme(g, "kayit", k + " (" + tus + ")", x, y, w, 16, mx, my, dunyada, Kaydedici.kayitta());
				y += 16 + 6;
			}
		}

		// İzleme ipucu
		int alt = py + ph - 8;
		if (y + 18 > alt) return;
		bolum(g, Tekrar.t("İZLERKEN"), x, y);
		y += 10;
		String ip = Tekrar.t("Alt: fare ve üst çubuk · sol tık: birini seç · 1-5: kamera · K: durdur · ←/→: sar · ↑/↓: hız · Esc: menü");
		List<String> ips = sar(ip, (int) (w / 0.75f), 5);
		for (int i = 0; i < ips.size() && y + i * 8 + 7 < alt; i++) kucukYazi(g, ips.get(i), x, y + i * 8, COK_SOLUK);
	}

	private void sagSutun(Ciz g, int x, int y, int w, int h, int mx, int my, long simdi) {
		bolum(g, Tekrar.t("KAYITLI TEKRARLAR"), x, y);
		String sr = Tekrar.t("Sırala: ") + Tekrar.t(SIRA_AD[sira]);
		int srw = cipGen(sr);
		cip(g, "sirala", sr, x + w - srw, y - 2, srw, 11, mx, my, false);
		int ly = y + 11, altH = 18, lh = h - 11 - altH - 5;
		kutu(g, x, ly, w, lh, cizgi);
		kutu(g, x + 1, ly + 1, w - 2, lh - 2, Ayar.ac(zemin, 0.02f));
		ekle("liste", x, ly, w, lh);
		List<Kayit> l = liste;
		String sayac = null;
		if (l == null) {
			String m = Tekrar.t("Yükleniyor…");
			g.text(this.font, m, x + (w - this.font.width(m)) / 2, ly + lh / 2 - 4, SOLUK, false);
		} else if (l.isEmpty()) {
			String m1 = Tekrar.t("Henüz tekrar yok");
			String m2 = "otomatik".equals(Tekrar.mod()) ? Tekrar.t("Otomatik kayıt açık: dünyaya gir, çıkınca burada görünür")
					: Tekrar.t("Dünyadayken {tus} ile kaydı başlat, bitirince burada görünür").replace("{tus}",
							Tekrar.KAYIT.getTranslatedKeyMessage().getString());
			List<String> s = sar(m2, (int) ((w - 16) / 0.75f), 3);
			int cy = ly + lh / 2 - 6 - s.size() * 4;
			g.text(this.font, m1, x + (w - this.font.width(m1)) / 2, cy, SOLUK, false);
			for (int i = 0; i < s.size(); i++) kucukYazi(g, s.get(i), x + (w - this.font.width(s.get(i)) * 0.75f) / 2f, cy + 12 + i * 8, COK_SOLUK);
		} else {
			int sh = 40, sigan = Math.max(1, (lh - 4) / sh);
			kaydir = Math.max(0, Math.min(kaydir, l.size() - sigan));
			Path kayitta = Kaydedici.elleYol();
			g.enableScissor(x + 1, ly + 1, x + w - 1, ly + lh - 1);
			for (int i = kaydir; i < l.size() && i < kaydir + sigan; i++) {
				Kayit k = l.get(i);
				satir(g, k, k.yol().equals(kayitta), x + 3, ly + 3 + (i - kaydir) * sh, w - 6, sh - 2, mx, my, simdi);
			}
			g.disableScissor();
			if (l.size() > sigan) sayac = (kaydir + 1) + "-" + Math.min(l.size(), kaydir + sigan) + " / " + l.size();
		}
		int by = ly + lh + 5;
		String klasor = Tekrar.t("Klasör"), yukle = Tekrar.t("Yükle");
		int kw = this.font.width(klasor) + 14, yw = this.font.width(yukle) + 14;
		dugme(g, "yukle", yukle, x + w - kw - 4 - yw, by, yw, altH, mx, my, true, false);
		kw += yw + 4;
		int metinW = (int) ((w - kw - 8) / 0.75f);
		if (hata != null) {
			kucukYazi(g, sigdir(hata, metinW), x, by + 6, SARI);
		} else {
			String yer = (sayac != null ? sayac + " · " : "") + Tekrar.t("Her dosya kendi bilgisayarında kalır");
			kucukYazi(g, sigdir(yer, metinW), x, by + 6, COK_SOLUK);
		}
		int klw = this.font.width(klasor) + 14;
		dugme(g, "klasor", klasor, x + w - klw, by, klw, altH, mx, my, true, false);
	}

	/** Yükle: başka yerden (arkadaştan, eski bilgisayardan) .kcztekrar seç, yanındaki kapak ve kamera yoluyla kopyala */
	private void dosyaYukle() {
		var mc = this.minecraft;
		Thread t = new Thread(() -> {
			String sec;
			// Dosya seçici (LWJGL tinyfd) her sürümde oyunla gelmiyor: varsa kullanılır, yoksa klasör açılır
			java.lang.reflect.Method m;
			try {
				m = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs").getMethod("tinyfd_openFileDialog", CharSequence.class, CharSequence.class,
						org.lwjgl.PointerBuffer.class, CharSequence.class, boolean.class);
			} catch (Throwable e) {
				m = null;
			}
			if (m == null) {
				mc.execute(() -> {
					Path k = Kaydedici.klasor();
					try {
						Files.createDirectories(k);
					} catch (IOException ignored) {
					}
					TekrarSurum.klasorAc(k);
					hata = Tekrar.t("Tekrar dosyalarını (.kcztekrar) açılan klasöre kopyala, sonra Yenile");
				});
				return;
			}
			try (org.lwjgl.system.MemoryStack st = org.lwjgl.system.MemoryStack.stackPush()) {
				org.lwjgl.PointerBuffer f = st.mallocPointer(1);
				f.put(st.UTF8("*" + TekrarDosyasi.UZANTI));
				f.flip();
				sec = (String) m.invoke(null, Tekrar.t("Tekrar yükle"), System.getProperty("user.home") + java.io.File.separator, f,
						"KCZ tekrar (*" + TekrarDosyasi.UZANTI + ")", true);
			} catch (Throwable e) {
				KczClient.LOG.warn("KCZ Tekrar: dosya seçilemedi: {}", e.toString());
				sec = null;
			}
			int n = 0, bozuk = 0;
			if (sec != null && !sec.isBlank()) {
				Path k = Kaydedici.klasor();
				for (String s : sec.split("\\|")) {
					try {
						Path p = Path.of(s.trim());
						String ad = p.getFileName().toString();
						if (!Files.isRegularFile(p) || !ad.endsWith(TekrarDosyasi.UZANTI)) continue;
						byte[] bas = new byte[4];
						try (InputStream in = Files.newInputStream(p)) {
							if (in.readNBytes(bas, 0, 4) != 4 || !"KCZT".equals(new String(bas, java.nio.charset.StandardCharsets.US_ASCII))) {
								bozuk++;
								continue;
							}
						}
						// Yüklenen kayıt otomatik sayılmasın (sınırda silinmesin)
						if (ad.startsWith(Kaydedici.OTO_ONEK)) ad = "Tekrar-" + ad.substring(Kaydedici.OTO_ONEK.length());
						String kok = ad.substring(0, ad.length() - TekrarDosyasi.UZANTI.length());
						Files.createDirectories(k);
						Path hedef = k.resolve(ad);
						for (int i = 2; Files.exists(hedef); i++) hedef = k.resolve(kok + "-" + i + TekrarDosyasi.UZANTI);
						if (p.toAbsolutePath().normalize().equals(hedef.toAbsolutePath().normalize())) continue;
						Files.copy(p, hedef);
						Path png = Kaydedici.kapakYolu(p), yol = KameraYolu.dosyasi(p);
						if (Files.isRegularFile(png)) Files.copy(png, Kaydedici.kapakYolu(hedef));
						if (Files.isRegularFile(yol)) Files.copy(yol, KameraYolu.dosyasi(hedef));
						n++;
					} catch (Exception e) {
						KczClient.LOG.warn("KCZ Tekrar: yüklenemedi {}: {}", s, e.toString());
						bozuk++;
					}
				}
			}
			int sayi = n, kotu = bozuk;
			boolean secildi = sec != null && !sec.isBlank();
			mc.execute(() -> {
				if (!secildi) return;
				hata = sayi > 0 ? Tekrar.t("{n} tekrar yüklendi").replace("{n}", String.valueOf(sayi)) + (kotu > 0 ? " · " + kotu + " " + Tekrar.t("dosya okunamadı") : "")
						: Tekrar.t("KCZ tekrar dosyası değil");
				yenile();
			});
		}, "KCZ Tekrar yükle");
		t.setDaemon(true);
		t.start();
	}

	private void satir(Ciz g, Kayit k, boolean kayitta, int x, int y, int w, int h, int mx, int my, long simdi) {
		boolean ust = mx >= x && mx < x + w && my >= y && my < y + h;
		kutu(g, x, y, w, h, ust ? kartUstu : kart);
		String dosya = k.yol().getFileName().toString();
		// Küçük resim (16:9)
		int rh = h - 6, rw = rh * 16 / 9, rx = x + 3, ry = y + 3;
		g.fill(rx, ry, rx + rw, ry + rh, 0xFF0B0B0D);
		Doku d = kapak(k.yol());
		if (d != null) g.doku(d, rx, ry, rx + rw, ry + rh);
		else Izleyici.ucgen(g, rx + rw / 2 - 2, ry + rh / 2 - 4, 9, 0x50FFFFFF);
		// Sağ: İzle · Ad · Sil (kayıttaysa sadece rozet)
		int sagSinir;
		if (kayitta) {
			String r = Tekrar.t("KAYITTA");
			int rw2 = cipGen(r);
			int cx = x + w - 4 - rw2, cy = y + (h - 12) / 2;
			kutu(g, cx, cy, rw2, 12, 0xFF7F1D1D);
			kucukYazi(g, r, cx + 5, cy + 3, YAZI);
			sagSinir = cx;
		} else {
			String izle = Tekrar.t("İzle"), adY = Tekrar.t("Ad");
			boolean silOnay = dosya.equals(silinecek) && simdi - silZamani < 4000;
			String sil = silOnay ? Tekrar.t("Emin misin?") : Tekrar.t("Sil");
			int iw = cipGen(izle) + 6, aw = cipGen(adY), sw = cipGen(sil);
			int sx = x + w - 4 - sw, ax = sx - 3 - aw, ix = ax - 3 - iw, cy = y + (h - 12) / 2;
			cip(g, "izle:" + dosya, izle, ix, cy, iw, 12, mx, my, false);
			cip(g, "ad:" + dosya, adY, ax, cy, aw, 12, mx, my, false);
			cip(g, "sil:" + dosya, sil, sx, cy, sw, 12, mx, my, silOnay);
			sagSinir = ix;
		}
		int tx = rx + rw + 6, metinW = sagSinir - 6 - tx;
		// Başlık: kendi adı ya da tarih
		String baslik = k.hazirAd() ? zamanYazi(k.tarih()) : k.ad();
		g.text(this.font, sigdir(baslik, metinW), tx, y + 4, YAZI, false);
		// Rozetler + süre/boyut
		int bx = tx, by = y + 15;
		if (k.oto()) {
			String o = Tekrar.t("OTO");
			int ow = (int) (this.font.width(o) * 0.75f) + 6;
			kutu(g, bx, by - 1, ow, 9, alfa(0xFFFFFF, 0.10f));
			kucukYazi(g, o, bx + 3, by + 1, SOLUK);
			bx += ow + 4;
		}
		if (k.isaret() > 0) {
			String s = "★ " + k.isaret();
			kucukYazi(g, s, bx, by + 1, Izleyici.ISARET);
			bx += (int) (this.font.width(s) * 0.75f) + 5;
		}
		if (k.yolVar()) {
			String s = Tekrar.t("Yol");
			kucukYazi(g, s, bx, by + 1, Izleyici.YOL);
			bx += (int) (this.font.width(s) * 0.75f) + 5;
		}
		String sb = Izleyici.sureYazi(k.sure()) + " · " + Izleyici.boyutYazi(k.boyut()) + (k.hazirAd() ? "" : " · " + zamanYazi(k.tarih()));
		kucukYazi(g, sigdir(sb, (int) ((tx + metinW - bx) / 0.75f)), bx, by + 1, SOLUK);
		String alt = aciklama(k.ozet().bilgi(), k.yol());
		kucukYazi(g, sigdir(alt, (int) (metinW / 0.75f)), tx, y + 26, COK_SOLUK);
	}

	/* ---------- Küçük resimler (kaydın yanındaki .png) ---------- */
	private static final Map<Path, Doku> KAPAKLAR = new ConcurrentHashMap<>();
	private static final Set<Path> KAPAK_YOK = ConcurrentHashMap.newKeySet();
	private static final Set<Path> KAPAK_YUKLENIYOR = ConcurrentHashMap.newKeySet();
	private static final ConcurrentLinkedQueue<Object[]> KAPAK_HAZIR = new ConcurrentLinkedQueue<>();
	private static final ExecutorService KAPAK_OKUYUCU = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "KCZ Tekrar kapak");
		t.setDaemon(true);
		return t;
	});
	private static int kapakSayac = 0;

	/** Hazırsa küçük resim dokusu, değilse arka planda okumaya başlar (null) */
	private static Doku kapak(Path kayit) {
		Path png = Kaydedici.kapakYolu(kayit);
		Doku d = KAPAKLAR.get(png);
		if (d != null) return d;
		if (KAPAK_YOK.contains(png) || !KAPAK_YUKLENIYOR.add(png)) return null;
		KAPAK_OKUYUCU.execute(() -> {
			if (!Files.exists(png)) {
				KAPAK_YOK.add(png);
				KAPAK_YUKLENIYOR.remove(png);
				return;
			}
			try (InputStream in = Files.newInputStream(png)) {
				KAPAK_HAZIR.add(new Object[] { png, NativeImage.read(in) });
			} catch (Exception e) {
				KAPAK_YOK.add(png);
				KAPAK_YUKLENIYOR.remove(png);
			}
		});
		return null;
	}

	/** Okunan resimleri dokuya çevir (oyun iş parçacığı) */
	private static void kapaklariKaydet() {
		Object[] o;
		while ((o = KAPAK_HAZIR.poll()) != null) {
			Path png = (Path) o[0];
			NativeImage img = (NativeImage) o[1];
			try {
				if (KAPAKLAR.size() > 48) {
					for (Doku d : KAPAKLAR.values()) d.birak();
					KAPAKLAR.clear();
				}
				Doku d = new Doku("tekrar_kapak/" + (kapakSayac++));
				d.yukle(img, "KCZ tekrar kapak");
				KAPAKLAR.put(png, d);
			} catch (Throwable t) {
				KAPAK_YOK.add(png);
				img.close();
			}
			KAPAK_YUKLENIYOR.remove(png);
		}
	}

	/** Silinen / adı değişen kaydın dokusunu bırak */
	static void kapakBirak(Path kayit) {
		Path png = Kaydedici.kapakYolu(kayit);
		Doku d = KAPAKLAR.remove(png);
		if (d != null) d.birak();
		KAPAK_YOK.remove(png);
		ONBELLEK.remove(kayit);
	}

	/** "OxeS · TRkcz · 26.3" gibi */
	static String aciklama(JsonObject b, Path yol) {
		List<String> p = new ArrayList<>();
		if (b.has("sunucu") && !b.get("sunucu").getAsString().isEmpty()) p.add(b.get("sunucu").getAsString());
		if (b.has("oyuncu")) p.add(b.get("oyuncu").getAsString());
		if (b.has("surum")) p.add(b.get("surum").getAsString());
		if (p.isEmpty()) p.add(yol.getFileName().toString());
		return String.join(" · ", p);
	}

	static String zamanYazi(long ms) {
		LocalDateTime z = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
		String saat = String.format("%02d:%02d", z.getHour(), z.getMinute());
		LocalDate bugun = LocalDate.now();
		if (z.toLocalDate().equals(bugun)) return Tekrar.t("bugün") + " " + saat;
		if (z.toLocalDate().equals(bugun.minusDays(1))) return Tekrar.t("dün") + " " + saat;
		return String.format("%02d.%02d.%d %s", z.getDayOfMonth(), z.getMonthValue(), z.getYear(), saat);
	}
}
