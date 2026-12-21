package com.kcz.client;

import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Uyum;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.kcz.client.surum.Ciz;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import com.kcz.client.surum.Doku;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;


/**
 * Komut çarkı (Fortnite'taki ifade çarkı gibi). Ekran açmaz: çark açıkken yürümeye, koşmaya, zıplamaya devam edilir.
 * - G basılı tutulunca HUD'da çark açılır. Fare hareketi kamerayı çevirmez, çarkta yön seçer (MouseHandlerMixin).
 * - G bırakılınca seçili komut gider. Ortaya dönersen seçim kalkar.
 * - G'ye kısa basılırsa çark açık kalır: sol tık ya da 1-8 seçer, G tekrar kapatır.
 * - Sağ tık: o dilimi düzenle. Çark açıkken tıklamalar saldırmaz/koymaz, 1-8 eşya çubuğunu değiştirmez.
 */
public final class CarkEkrani {
	private CarkEkrani() {
	}

	private static final int N = Ayar.CARK_DILIM;
	private static final double DILIM_ACI = 360.0 / N;
	/** Bu süreden kısa basılırsa çark açık kalır (tıklayarak seçilir) */
	private static final long KISA_BASIS_MS = 250;
	/** Şerit türleri: 0..N-1 dilim, MERKEZ ortadaki daire, TASMA+i seçili dilimin dışa taşan kenarı */
	private static final int MERKEZ = 100, TASMA = 200;

	private static boolean acik = false;
	/** Açık olan (ya da son açılan) çark danslar çarkı mı: aynı çizim, sabit 8 dilim, düzenlenmez */
	private static boolean dans = false;
	private static final List<Ayar.CarkDilim> DANSLAR = Danslar.LISTE.stream().map(t -> new Ayar.CarkDilim(t.ad(), t.id(), t.simge())).toList();

	private static List<Ayar.CarkDilim> liste() {
		return dans ? DANSLAR : Ayar.get().cark;
	}

	private static net.minecraft.client.KeyMapping tusu() {
		return dans ? KczClient.HAREKET : KczClient.FOTO;
	}

	/** N'ye basıldı: danslar çarkı */
	static boolean dansAc(Minecraft mc) {
		if (mc.player == null || Uyum.ekran() != null) return false;
		dans = true;
		baslat();
		return true;
	}

	private static void baslat() {
		acik = true;
		basili = true;
		acilis = System.currentTimeMillis();
		secili = -1;
		vx = vy = 0;
	}
	/** G hâlâ basılı mı: bırakılınca seçili dilim gider */
	private static boolean basili = false;
	private static long acilis = 0;
	private static int secili = -1;
	/** Sanal imleç: çarkın ortasına göre, GUI pikseli */
	private static double vx = 0, vy = 0;

	public static boolean acikMi() {
		return acik;
	}

	/** G'ye basıldı: çark açıksa ve oyundaysak çarkı aç */
	public static boolean ac(Minecraft mc) {
		if (!Ayar.get().komutCarki || mc.player == null || Uyum.ekran() != null) return false;
		dans = false;
		baslat();
		return true;
	}

	public static void kapat() {
		acik = false;
		basili = false;
		secili = -1;
	}

	/** Çark açıkken G'ye yeniden basıldı (kısa basışla açık kalmıştı): üstünde durulan dilim varsa gönderir, yoksa kapanır */
	public static void tusBasildi() {
		if (basili) return;
		Minecraft mc = Minecraft.getInstance();
		if (secili >= 0 && !liste().get(secili).bos()) sec(mc, secili);
		else kapat();
	}

	/* ---------- Ölçüler ---------- */

	private static int dis(int w, int h) {
		return Math.max(60, Math.min(112, Math.min(w, h) / 2 - 24));
	}

	private static int ic(int dis) {
		return Math.round(dis * 0.41f);
	}

	/** Sanal imleçten seçilen dilim (ortadaysa -1) */
	private static int dilim(double dx, double dy, int ic) {
		double olu = ic * 0.5;
		if (dx * dx + dy * dy < olu * olu) return -1;
		double aci = Math.toDegrees(Math.atan2(dx, -dy));
		if (aci < 0) aci += 360;
		return (int) ((aci + DILIM_ACI / 2) / DILIM_ACI) % N;
	}

	private static void seciliGuncelle(Minecraft mc) {
		int dis = dis(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
		int yeni = dilim(vx, vy, ic(dis));
		if (yeni != secili) {
			secili = yeni;
			if (yeni >= 0) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.12f));
		}
	}

	/* ---------- Fare ve tuşlar (MouseHandlerMixin ve tick'lerden) ---------- */

	/** Fare hareketi (ham piksel): kamera yerine çarkın imleci. İmleç çarkın kenarında durur, yön hemen değişir. */
	public static void fare(double dx, double dy) {
		Minecraft mc = Minecraft.getInstance();
		double o = 1.0 / Math.max(1, mc.getWindow().getGuiScale());
		vx += dx * o;
		vy += dy * o;
		double r = Math.sqrt(vx * vx + vy * vy);
		int sinir = dis(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
		if (r > sinir) {
			vx = vx / r * sinir;
			vy = vy / r * sinir;
		}
		seciliGuncelle(mc);
	}

	/** Çark açıkken fare tuşu. true: oyun bu tıklamayı görmez (saldırma/koyma olmaz). */
	public static boolean tikla(int tus, int eylem) {
		if (!acik) return false;
		// Çark bir fare tuşuna atandıysa o tuşu oyuna bırak (basılı/bırakıldı durumu doğru kalsın)
		InputConstants.Key k = Uyum.atananTus(tusu());
		if (k.getType() == InputConstants.Type.MOUSE && k.getValue() == tus) return false;
		// Bırakma olaylarını engelleme: çark açılmadan önce basılı tutulan saldırı tuşu takılı kalmasın
		if (eylem == InputConstants.RELEASE) return false;
		Minecraft mc = Minecraft.getInstance();
		// Tuş numaraları sürüme göre farklı (26.2: sol 0 sağ 1, 26.3: sol 1 sağ 3) → sabitlerle karşılaştır
		if (tus == InputConstants.MOUSE_BUTTON_LEFT) {
			if (secili >= 0) sec(mc, secili);
			else kapat();
		} else if (tus == InputConstants.MOUSE_BUTTON_RIGHT) {
			duzenle(mc, secili >= 0 ? secili : 0);
		}
		return true;
	}

	/** Tick başı: çark açıkken 1-8 eşya çubuğunu değil çarkın dilimini seçer (oyun tuşları işlemeden önce) */
	public static void basTick(Minecraft mc) {
		if (!acik) return;
		var tuslar = mc.options.keyHotbarSlots;
		for (int i = 0; i < N && i < tuslar.length; i++) {
			boolean basildi = false;
			while (tuslar[i].consumeClick()) basildi = true;
			if (basildi && acik) sec(mc, i);
		}
	}

	/** Tick sonu: G bırakıldı mı, çark kapanmalı mı */
	public static void tick(Minecraft mc) {
		ipucuTick(mc);
		// Halka dokusunu oyuna girince arka planda hazırla (G'ye basınca beklemeden çizilsin)
		if (mc.player != null && (dans || Ayar.get().komutCarki)) hazirla(mc, plan(mc));
		if (!acik) return;
		if (mc.player == null || Uyum.ekran() != null) {
			kapat();
			return;
		}
		if (basili && !tusu().isDown()) {
			basili = false;
			if (secili >= 0 && !liste().get(secili).bos()) sec(mc, secili);
			else if (System.currentTimeMillis() - acilis >= KISA_BASIS_MS) kapat();
			// kısa basış: açık kalır, tıklayarak ya da 1-8 ile seçilir
		}
	}

	/** Dolu dilim: komutu gönder. Boş dilim: düzenlemeyi aç. */
	private static void sec(Minecraft mc, int s) {
		Ayar.CarkDilim d = liste().get(s);
		if (d.bos()) {
			duzenle(mc, s);
			return;
		}
		kapat();
		if (dans) Danslar.benim(mc, d.komut);
		else calistir(mc, d.komut);
	}

	private static void duzenle(Minecraft mc, int s) {
		if (dans) return;
		kapat();
		Uyum.ekranAc(new CarkDuzenleEkrani(null, s));
	}

	/* ---------- Halka dokusu ---------- */

	// Halka bir kere resim (doku) olarak hazırlanır, her karede tek parça çizilir. Eskiden her kare binlerce şeritti:
	// zayıf bilgisayarlarda çark açılınca FPS düşüyordu. Seçili dilim için 8 küçük doku daha var.
	// Hazırlık arka planda (oyuna girince); hazır olana kadar kaba şeritlerle çizilir.
	private static final Doku HALKA_ID = new Doku("cark/halka");
	private static final Doku[] SECIM_ID = new Doku[N];
	static {
		for (int i = 0; i < N; i++) SECIM_ID[i] = new Doku("cark/secim" + i);
	}

	/** Dokunun ölçüsü (k/dis/ic/orta/tasma) ve renkleri: değişince yeniden hazırlanır */
	private record Plan(String olcu, String anahtar, int k, int dis, int ic, int orta, int tasma, int dolu, int bos, int sec, int merkez, int bosMaske) {
	}

	private record Resimler(Plan p, int r, NativeImage halka, NativeImage[] secim, int[][] kutu) {
	}

	/** Yüklü dokunun planı (null: yok) */
	private static Plan yuklu = null;
	private static int halkaR = 0;
	private static int[][] secimKutu = new int[N][];
	private static volatile String hazirlanan = null;

	private static Plan plan(Minecraft mc) {
		int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
		int k = Math.max(1, Math.min(6, (int) mc.getWindow().getGuiScale()));
		int dis = dis(w, h), ic = ic(dis), orta = ic - 4, tasma = 5;
		Ayar a = Ayar.get();
		int zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		int vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		int dolu = 0xDC000000 | (Ayar.ac(zemin, 0.05f) & 0xFFFFFF);
		int bos = 0x8C000000 | (zemin & 0xFFFFFF);
		int sec = 0xF0000000 | (vurgu & 0xFFFFFF);
		int merkez = 0xEE000000 | (Ayar.renk(a.tema.zemin2, 0xFF, 0xFF0D0D10) & 0xFFFFFF);
		int maske = 0;
		List<Ayar.CarkDilim> l = liste();
		for (int i = 0; i < N && i < l.size(); i++) {
			if (l.get(i).bos()) maske |= 1 << i;
		}
		String olcu = k + "/" + dis + "/" + ic + "/" + orta + "/" + tasma;
		return new Plan(olcu, olcu + "/" + dolu + "/" + bos + "/" + sec + "/" + merkez + "/" + maske, k, dis, ic, orta, tasma, dolu, bos, sec, merkez, maske);
	}

	/** Plan değiştiyse dokuları arka planda hazırla, bitince oyun iş parçacığında yükle */
	private static void hazirla(Minecraft mc, Plan p) {
		if ((yuklu != null && yuklu.anahtar().equals(p.anahtar())) || hazirlanan != null) return;
		hazirlanan = p.anahtar();
		CompletableFuture.supplyAsync(() -> resimler(p)).whenComplete((r, hata) -> mc.execute(() -> {
			hazirlanan = null;
			if (hata != null || r == null) {
				KczClient.LOG.warn("Komut çarkı dokusu hazırlanamadı: {}", String.valueOf(hata));
				return;
			}
			try {
				HALKA_ID.yukle(r.halka(), "KCZ komut çarkı");
				for (int i = 0; i < N; i++) SECIM_ID[i].yukle(r.secim()[i], "KCZ komut çarkı seçim");
				halkaR = r.r();
				secimKutu = r.kutu();
				yuklu = r.p();
			} catch (Throwable t) {
				KczClient.LOG.warn("Komut çarkı dokusu yüklenemedi: {}", t.toString());
				yuklu = null;
			}
		}));
	}

	private static float kirp01(double v) {
		return v <= 0 ? 0f : v >= 1 ? 1f : (float) v;
	}

	/** Rengi kaplama oranıyla (kenar yumuşatma) resme yaz */
	private static void boya(NativeImage img, int x, int y, int argb, float kaplama) {
		int a = Math.round((argb >>> 24) * kaplama);
		if (a <= 0) return;
		int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
		Doku.piksel(img, x, y, a << 24 | b << 16 | g << 8 | r);
	}

	/** Noktanın dilimi ve dilimler arası boşluğa göre kaplaması: {dilim, kaplama} */
	private static double[] acisal(double fx, double fy, double rr, double bosluk) {
		double aci = Math.toDegrees(Math.atan2(fx, -fy));
		if (aci < 0) aci += 360;
		int s = (int) ((aci + DILIM_ACI / 2) / DILIM_ACI) % N;
		double kay = (aci + DILIM_ACI / 2) % DILIM_ACI;
		double kenar = Math.min(kay, DILIM_ACI - kay);
		return new double[] { s, kirp01(rr * Math.sin(Math.toRadians(kenar)) - bosluk + 0.5) };
	}

	/** Arka planda: halka + 8 seçim resmi (ekran pikseli çözünürlüğünde, kenarlar yumuşak) */
	private static Resimler resimler(Plan p) {
		double k = p.k(), ro = p.dis() * k, ri = p.ic() * k, rc = p.orta() * k, rp = (p.dis() + p.tasma()) * k, bosluk = k;
		int r = (int) Math.ceil(ro) + 2, boy = r * 2;
		NativeImage halka = new NativeImage(boy, boy, true);
		for (int y = 0; y < boy; y++) {
			double fy = y - r + 0.5;
			for (int x = 0; x < boy; x++) {
				double fx = x - r + 0.5, rr = Math.sqrt(fx * fx + fy * fy);
				float m = kirp01(rc - rr + 0.5);
				if (m > 0) {
					boya(halka, x, y, p.merkez(), m);
					continue;
				}
				if (rr < ri - 1 || rr > ro + 1) continue;
				double[] d = acisal(fx, fy, rr, bosluk);
				float c = kirp01(rr - ri + 0.5) * kirp01(ro - rr + 0.5) * (float) d[1];
				if (c > 0) boya(halka, x, y, (p.bosMaske() >> (int) d[0] & 1) != 0 ? p.bos() : p.dolu(), c);
			}
		}
		NativeImage[] secim = new NativeImage[N];
		int[][] kutu = new int[N][];
		for (int s = 0; s < N; s++) {
			// Dilimin kutusu: kenar açılarında iç ve dış yarıçap noktaları
			double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
			for (double a = s * DILIM_ACI - DILIM_ACI / 2; a <= s * DILIM_ACI + DILIM_ACI / 2 + 0.01; a += 1) {
				double sn = Math.sin(Math.toRadians(a)), cs = Math.cos(Math.toRadians(a));
				for (double yr : new double[] { ri, rp }) {
					x0 = Math.min(x0, sn * yr);
					x1 = Math.max(x1, sn * yr);
					y0 = Math.min(y0, -cs * yr);
					y1 = Math.max(y1, -cs * yr);
				}
			}
			int kx = (int) Math.floor(x0) - 2, ky = (int) Math.floor(y0) - 2;
			int kw = (int) Math.ceil(x1) + 2 - kx, kh = (int) Math.ceil(y1) + 2 - ky;
			NativeImage img = new NativeImage(kw, kh, true);
			for (int y = 0; y < kh; y++) {
				double fy = ky + y + 0.5;
				for (int x = 0; x < kw; x++) {
					double fx = kx + x + 0.5, rr = Math.sqrt(fx * fx + fy * fy);
					if (rr < ri - 1 || rr > rp + 1) continue;
					double[] d = acisal(fx, fy, rr, bosluk);
					if ((int) d[0] != s) continue;
					float c = kirp01(rr - ri + 0.5) * kirp01(rp - rr + 0.5) * (float) d[1];
					if (c > 0) boya(img, x, y, p.sec(), c);
				}
			}
			secim[s] = img;
			kutu[s] = new int[] { kx, ky, kw, kh };
		}
		return new Resimler(p, r, halka, secim, kutu);
	}

	/* ---------- Çizim (HUD) ---------- */

	// Yedek çizim (doku hazır değilken birkaç kare): yatay şeritler, {y, x1, x2, tür} dörtlüleri. Boyut değişmedikçe yeniden hesaplanmaz.
	private static int[] seritler = new int[0];
	private static String seritAnahtar = "";

	private static int[] seritler(int k, int dis, int ic, int orta, int tasma) {
		String anahtar = k + "/" + dis + "/" + ic + "/" + orta + "/" + tasma;
		if (anahtar.equals(seritAnahtar)) return seritler;
		double ro = dis * k, ri = ic * k, rc = orta * k, rp = (dis + tasma) * k;
		double bosluk = k; // dilimler arasında 2 GUI pikseli boşluk (iki yana birer)
		int r = (int) Math.ceil(rp);
		int[] v = new int[8192];
		int n = 0;
		for (int y = -r; y < r; y++) {
			double fy = y + 0.5;
			double yatay = rp * rp - fy * fy;
			if (yatay <= 0) continue;
			int x1 = (int) Math.ceil(Math.sqrt(yatay)), x0 = -x1;
			int tur = -1, bas = x0;
			for (int x = x0; x <= x1; x++) {
				int t = -1;
				if (x < x1) {
					double fx = x + 0.5, rr = Math.sqrt(fx * fx + fy * fy);
					if (rr < rc) {
						t = MERKEZ;
					} else if (rr >= ri && rr < rp) {
						double aci = Math.toDegrees(Math.atan2(fx, -fy));
						if (aci < 0) aci += 360;
						double kay = (aci + DILIM_ACI / 2) % DILIM_ACI;
						double kenar = Math.min(kay, DILIM_ACI - kay);
						if (rr * Math.sin(Math.toRadians(kenar)) >= bosluk) {
							int s = (int) ((aci + DILIM_ACI / 2) / DILIM_ACI) % N;
							t = rr < ro ? s : TASMA + s;
						}
					}
				}
				if (t != tur) {
					if (tur >= 0) {
						if (n + 4 > v.length) v = Arrays.copyOf(v, v.length * 2);
						v[n++] = y;
						v[n++] = bas;
						v[n++] = x;
						v[n++] = tur;
					}
					tur = t;
					bas = x;
				}
			}
		}
		seritler = Arrays.copyOf(v, n);
		seritAnahtar = anahtar;
		return seritler;
	}

	public static void ciz(Ciz g) {
		if (!acik) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || Uyum.ekran() != null) return;
		Font font = mc.font;
		int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
		int cx = w / 2, cy = h / 2;
		int dis = dis(w, h), ic = ic(dis), orta = ic - 4, tasma = 5;

		Ayar a = Ayar.get();
		List<Ayar.CarkDilim> l = liste();
		int zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		int vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		int dolu = 0xDC000000 | (Ayar.ac(zemin, 0.05f) & 0xFFFFFF);
		int bos = 0x8C000000 | (zemin & 0xFFFFFF);
		int sec = 0xF0000000 | (vurgu & 0xFFFFFF);
		int merkez = 0xEE000000 | (Ayar.renk(a.tema.zemin2, 0xFF, 0xFF0D0D10) & 0xFFFFFF);

		g.fill(0, 0, w, h, 0x30000000);

		// Halka ve orta daire: hazır doku (tek parça) ya da hazırlanırken kaba şeritler
		Plan p = plan(mc);
		hazirla(mc, p);
		int k;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		if (yuklu != null && yuklu.olcu().equals(p.olcu())) {
			k = yuklu.k();
			g.pose().scale(1f / k, 1f / k);
			g.doku(HALKA_ID, -halkaR, -halkaR, halkaR, halkaR);
			if (secili >= 0 && secimKutu[secili] != null) {
				int[] b = secimKutu[secili];
				g.doku(SECIM_ID[secili], b[0], b[1], b[0] + b[2], b[1] + b[3]);
			}
		} else {
			k = 1;
			int[] v = seritler(k, dis, ic, orta, tasma);
			for (int i = 0; i < v.length; i += 4) {
				int t = v[i + 3], renk;
				if (t == MERKEZ) {
					renk = merkez;
				} else if (t >= TASMA) {
					if (t - TASMA != secili) continue;
					renk = sec;
				} else {
					renk = t == secili ? sec : l.get(t).bos() ? bos : dolu;
				}
				g.fill(v[i + 1], v[i], v[i + 2], v[i] + 1, renk);
			}
		}
		// Yön göstergesi: ortadaki dairenin kenarında farenin yönü
		double uz = Math.sqrt(vx * vx + vy * vy);
		if (uz > 3) {
			double rr = (orta - 4) * k;
			int px = (int) Math.round(vx / uz * rr), py = (int) Math.round(vy / uz * rr);
			int b = Math.max(2, Math.round(1.5f * k));
			g.fill(px - b, py - b, px + b, py + b, secili >= 0 ? vurgu : 0xFF6B7280);
		}
		g.pose().popMatrix();

		// Dilimlerin simgesi ve adı
		for (int s = 0; s < N; s++) {
			Ayar.CarkDilim dl = l.get(s);
			double aci = Math.toRadians(s * DILIM_ACI);
			int rm = (ic + dis) / 2 + (s == secili ? 2 : 0);
			int x = cx + (int) Math.round(Math.sin(aci) * rm), y = cy - (int) Math.round(Math.cos(aci) * rm);
			int yazi = s == secili ? Ayar.ustYazi(vurgu) : 0xFFE5E7EB;
			if (dl.bos()) {
				ortala(g, font, "+", x, y - 4, 20, s == secili ? yazi : 0xFF8B8F98, 1.5f);
				continue;
			}
			g.item(simge(dl.simge), x - 8, y - 14);
			ortala(g, font, ad(dl), x, y + 5, 64, yazi, 1f);
		}

		// Ortada seçilen dilim
		String ust, alt;
		if (secili >= 0 && !l.get(secili).bos()) {
			ust = ad(l.get(secili));
			alt = dans ? Dil.t("Yürüyünce biter") : l.get(secili).komut.trim();
		} else if (secili >= 0) {
			ust = Dil.t("Boş dilim");
			alt = Dil.t("Tıkla: ekle");
		} else {
			ust = Dil.t(dans ? "Danslar" : "Komut çarkı");
			alt = Dil.t("Fareyle seç");
		}
		int genis = orta * 2 - 12;
		ortala(g, font, ust, cx, cy - 9, genis, 0xFFF1F5F9, 1f);
		ortala(g, font, alt, cx, cy + 4, genis, 0xFF9CA3AF, 0.75f);

		// Alttaki ipucu
		String ipucu = dans ? Dil.t(basili ? "{tus} bırak: yap" : "Tıkla: yap · 1-8: hızlı seç · {tus}: kapat").replace("{tus}", tus())
				: basili ? Dil.t("{tus} bırak: gönder · sağ tık: düzenle").replace("{tus}", tus())
				: Dil.t("Tıkla: gönder · sağ tık: düzenle · 1-8: hızlı seç · {tus}: kapat").replace("{tus}", tus());
		ortala(g, font, ipucu, cx, cy + dis + tasma + 8, w - 20, 0xFFB4B9C2, 0.75f);
	}

	private static String ad(Ayar.CarkDilim d) {
		return d.ad == null || d.ad.isBlank() ? d.komut.trim() : Dil.t(d.ad.trim());
	}

	private static String tus() {
		return tusu().getTranslatedKeyMessage().getString();
	}

	/** Ortalanmış yazı: sığmazsa biraz küçülür, yine sığmazsa kesilir */
	private static void ortala(Ciz g, Font font, String m, int x, int y, int enCok, int renk, float olcek) {
		float o = olcek;
		int w = font.width(m);
		if (w * o > enCok) o = Math.max(Math.min(0.75f, olcek), enCok / (float) w);
		if (w * o > enCok) {
			m = font.plainSubstrByWidth(m, (int) (enCok / o) - font.width("…")) + "…";
			w = font.width(m);
		}
		g.pose().pushMatrix();
		g.pose().translate(x - w * o / 2f, y);
		g.pose().scale(o, o);
		g.text(font, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	private static final Map<String, ItemStack> SIMGELER = new HashMap<>();

	public static ItemStack simge(String id) {
		return SIMGELER.computeIfAbsent(id == null ? "" : id, k -> {
			return new ItemStack(Uyum.esya(k.isBlank() ? "minecraft:paper" : k));
		});
	}

	/* ---------- Gönderme ---------- */

	private static long sonGonderim = 0;

	/** Komutu ya da mesajı gönder. {x} {y} {z} oyuncunun konumuyla değişir. */
	public static void calistir(Minecraft mc, String komut) {
		if (mc.player == null || komut == null) return;
		String m = komut.trim();
		if (m.isEmpty()) return;
		long simdi = System.currentTimeMillis();
		if (simdi - sonGonderim < 600) return; // yanlışlıkla art arda gitmesin
		sonGonderim = simdi;
		BlockPos p = mc.player.blockPosition();
		m = m.replace("{x}", String.valueOf(p.getX())).replace("{y}", String.valueOf(p.getY())).replace("{z}", String.valueOf(p.getZ()));
		if (m.length() > 256) m = m.substring(0, 256);
		if (m.startsWith("/")) {
			String c = m.substring(1).trim();
			if (!c.isEmpty()) mc.player.connection.sendCommand(c);
		} else {
			mc.player.connection.sendChat(m);
		}
	}

	/* ---------- İlk kullanım ipucu ---------- */

	private static long dunyadaBeri = 0;

	/** Oyuna ilk girişte bir kere: "G'yi basılı tut" */
	private static void ipucuTick(Minecraft mc) {
		Ayar a = Ayar.get();
		if (a.carkIpucu || !a.komutCarki) return;
		if (mc.player == null || Uyum.ekran() != null) {
			dunyadaBeri = 0;
			return;
		}
		long simdi = System.currentTimeMillis();
		if (dunyadaBeri == 0) {
			dunyadaBeri = simdi;
		} else if (simdi - dunyadaBeri > 10_000) {
			a.carkIpucu = true;
			Ayar.kaydet();
			Arkadaslar.bildir(mc, Dil.t("Yeni: komut çarkı"), Dil.t("{tus} tuşunu basılı tut, fareyle seç, bırak.").replace("{tus}", tus()));
		}
	}
}
