package com.kcz.client.tekrar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.KczClient;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Sinema modu: kamera yolu (Replay Mod'daki gibi). İzlerken N ile o anki kamera konumu ve bakışı bir nokta olarak
 * eklenir (zamanıyla birlikte); M ile yol oynatılır: tekrar ilk noktanın zamanına gider, kamera noktalardan
 * geçer (Yumuşak: Catmull-Rom eğrisi, Düz: doğrusal), son noktada durur. "Takip" açıksa kamera yol boyunca seçilen
 * kişiye bakar. Bir tekrarda birden çok sahne (ayrı yol) olabilir. Hepsi kaydın yanında "ad.kamera.json"da.
 * Yol dururken dünyada parçacıklarla görünür.
 */
public final class KameraYolu {
	private KameraYolu() {
	}

	/** zaman: tekrarın başından ms */
	public record Nokta(long zaman, double x, double y, double z, float yRot, float xRot) {
	}

	/** Bir sahne: kendi noktaları, geçişi ve takip ettiği kişi */
	static final class Sahne {
		String ad;
		boolean duz;
		int takip = Integer.MIN_VALUE;
		String takipAdi = "";
		final List<Nokta> noktalar = new ArrayList<>();

		Sahne(String ad) {
			this.ad = ad;
		}
	}

	private static final List<Sahne> SAHNELER = new ArrayList<>();
	private static int secili = 0;
	/** Zaman çizelgesinde seçili nokta (-1: yok) */
	static int seciliNokta = -1;
	/** Dünyada yol çizgisi (parçacıklar) */
	static boolean cizgi = true;
	private static Path yuklenen;
	private static boolean oynuyor, baslatBekliyor;
	private static int cizgiSayac;

	static {
		SAHNELER.add(new Sahne("Sahne 1"));
	}

	static Sahne sahne() {
		if (SAHNELER.isEmpty()) SAHNELER.add(new Sahne("Sahne 1"));
		secili = Math.max(0, Math.min(secili, SAHNELER.size() - 1));
		return SAHNELER.get(secili);
	}

	static int sahneSirasi() {
		sahne();
		return secili;
	}

	static int sahneSayisi() {
		return Math.max(1, SAHNELER.size());
	}

	public static List<Nokta> noktalar() {
		return sahne().noktalar;
	}

	public static boolean oynuyor() {
		return oynuyor;
	}

	/** Oynuyor ya da tekrar ilk noktaya giderken başlamayı bekliyor */
	static boolean bekliyorYaDaOynuyor() {
		return oynuyor || baslatBekliyor;
	}

	private static String tusAdi() {
		return Tekrar.YOL_OYNAT.getTranslatedKeyMessage().getString();
	}

	static Path dosyasi(Path kayit) {
		String ad = kayit.getFileName().toString();
		if (ad.endsWith(TekrarDosyasi.UZANTI)) ad = ad.substring(0, ad.length() - TekrarDosyasi.UZANTI.length());
		return kayit.resolveSibling(ad + ".kamera.json");
	}

	/* ---------- Dosya ---------- */

	private static void yukle(Path kayit) {
		yuklenen = kayit;
		SAHNELER.clear();
		secili = 0;
		seciliNokta = -1;
		oynuyor = baslatBekliyor = false;
		Path p = dosyasi(kayit);
		try {
			if (Files.exists(p)) {
				JsonObject j = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
				if (j.has("sahneler")) {
					for (JsonElement e : j.getAsJsonArray("sahneler")) {
						JsonObject s = e.getAsJsonObject();
						Sahne sh = new Sahne(s.has("ad") ? s.get("ad").getAsString() : "Sahne " + (SAHNELER.size() + 1));
						sh.duz = s.has("duz") && s.get("duz").getAsBoolean();
						if (s.has("takip")) sh.takip = s.get("takip").getAsInt();
						if (s.has("takipAdi")) sh.takipAdi = s.get("takipAdi").getAsString();
						noktalariOku(s.getAsJsonArray("noktalar"), sh.noktalar);
						SAHNELER.add(sh);
					}
					if (j.has("secili")) secili = j.get("secili").getAsInt();
				} else if (j.has("noktalar")) {
					// 1. sürüm: tek yol
					Sahne sh = new Sahne("Sahne 1");
					noktalariOku(j.getAsJsonArray("noktalar"), sh.noktalar);
					SAHNELER.add(sh);
				}
			}
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ Tekrar: kamera yolu okunamadı: {}", e.toString());
		}
		sahne();
	}

	private static void noktalariOku(JsonArray a, List<Nokta> l) {
		if (a == null) return;
		for (JsonElement e : a) {
			JsonObject n = e.getAsJsonObject();
			l.add(new Nokta(n.get("t").getAsLong(), n.get("x").getAsDouble(), n.get("y").getAsDouble(), n.get("z").getAsDouble(), n.get("yRot").getAsFloat(),
					n.get("xRot").getAsFloat()));
		}
		l.sort(Comparator.comparingLong(Nokta::zaman));
	}

	private static void kaydet() {
		Path kayit = yuklenen;
		if (kayit == null) return;
		Path p = dosyasi(kayit);
		JsonObject j = new JsonObject();
		j.addProperty("surum", 2);
		j.addProperty("secili", secili);
		JsonArray sa = new JsonArray();
		boolean bos = true;
		for (Sahne s : SAHNELER) {
			JsonObject so = new JsonObject();
			so.addProperty("ad", s.ad);
			so.addProperty("duz", s.duz);
			if (s.takip != Integer.MIN_VALUE) {
				so.addProperty("takip", s.takip);
				so.addProperty("takipAdi", s.takipAdi);
			}
			JsonArray a = new JsonArray();
			for (Nokta n : s.noktalar) {
				JsonObject o = new JsonObject();
				o.addProperty("t", n.zaman());
				o.addProperty("x", n.x());
				o.addProperty("y", n.y());
				o.addProperty("z", n.z());
				o.addProperty("yRot", n.yRot());
				o.addProperty("xRot", n.xRot());
				a.add(o);
				bos = false;
			}
			so.add("noktalar", a);
			sa.add(so);
		}
		j.add("sahneler", sa);
		String s = j.toString();
		boolean sil = bos && SAHNELER.size() <= 1;
		TekrarDosyasi.arkaPlanda(() -> {
			try {
				if (sil) Files.deleteIfExists(p);
				else Files.writeString(p, s, StandardCharsets.UTF_8);
			} catch (IOException e) {
				KczClient.LOG.warn("KCZ Tekrar: kamera yolu yazılamadı: {}", e.toString());
			}
		});
	}

	/* ---------- Düzenleme ---------- */

	private static boolean duzenlenebilir() {
		if (oynuyor || baslatBekliyor) {
			Tekrar.bildir(Tekrar.t("Yol oynarken değişmez · {tus} ile durdur").replace("{tus}", tusAdi()));
			return false;
		}
		return true;
	}

	/** Şu anki kamera (konum + bakış) */
	private static Nokta suAnki(Minecraft mc, long t) {
		Camera c = mc.gameRenderer.mainCamera();
		Vec3 k = c.position();
		return new Nokta(t, k.x, k.y, k.z, c.yRot(), c.xRot());
	}

	/** N: şu anki kamera şu anki zamana nokta olarak eklenir (aynı ana yakınsa yerine geçer) */
	static void ekle(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null || mc.player == null || o.yukleniyor() || !duzenlenebilir()) return;
		List<Nokta> l = noktalar();
		long t = o.gecen();
		l.removeIf(n -> Math.abs(n.zaman() - t) < 100);
		Nokta yeni = suAnki(mc, t);
		l.add(yeni);
		l.sort(Comparator.comparingLong(Nokta::zaman));
		seciliNokta = l.indexOf(yeni);
		kaydet();
		Tekrar.bildir(Tekrar.t("Kamera noktası eklendi") + " · " + l.size() + " · " + Izleyici.sureYazi(t)
				+ (l.size() >= 2 ? " · " + tusAdi() + ": " + Tekrar.t("yolu oynat") : ""));
		Tekrar.sesCal(mc, 1.6f);
	}

	/** Seçili noktanın konumunu ve bakışını şu anki kameraya taşı (zamanı aynı kalır) */
	static void konumaTasi(Minecraft mc) {
		List<Nokta> l = noktalar();
		if (seciliNokta < 0 || seciliNokta >= l.size()) {
			Tekrar.bildir(Tekrar.t("Önce zaman çubuğunda bir noktaya tıkla"));
			return;
		}
		if (mc.player == null || !duzenlenebilir()) return;
		l.set(seciliNokta, suAnki(mc, l.get(seciliNokta).zaman()));
		kaydet();
		Tekrar.bildir(Tekrar.t("Nokta şu anki kameraya taşındı") + " · " + (seciliNokta + 1));
	}

	/** Noktanın zamanını değiştir (zaman çubuğunda sürükleyince) */
	static void zamanTasi(int i, long t) {
		List<Nokta> l = noktalar();
		if (i < 0 || i >= l.size() || !duzenlenebilir()) return;
		Nokta n = l.get(i);
		Nokta y = new Nokta(Math.max(0, t), n.x(), n.y(), n.z(), n.yRot(), n.xRot());
		l.set(i, y);
		l.removeIf(x -> x != y && Math.abs(x.zaman() - y.zaman()) < 100);
		l.sort(Comparator.comparingLong(Nokta::zaman));
		seciliNokta = l.indexOf(y);
		kaydet();
	}

	static void sil(int i) {
		List<Nokta> l = noktalar();
		if (i < 0 || i >= l.size() || !duzenlenebilir()) return;
		l.remove(i);
		if (seciliNokta == i) seciliNokta = -1;
		else if (seciliNokta > i) seciliNokta--;
		kaydet();
		Tekrar.bildir(Tekrar.t("Kamera noktası silindi") + " · " + l.size());
	}

	static void temizle() {
		durdur(false);
		noktalar().clear();
		seciliNokta = -1;
		kaydet();
		Tekrar.bildir(Tekrar.t("Kamera yolu temizlendi"));
	}

	/** Yumuşak ↔ Düz geçiş */
	static void gecisDegistir() {
		Sahne s = sahne();
		s.duz = !s.duz;
		kaydet();
		Tekrar.bildir(Tekrar.t("Geçiş: ") + (s.duz ? Tekrar.t("Düz") : Tekrar.t("Yumuşak")));
	}

	/** Takip: seçili kişi varsa kamera yol boyunca ona bakar; tekrar basınca kalkar */
	static void takipDegistir() {
		Sahne s = sahne();
		Entity h = Kamera.hedef();
		if (s.takip != Integer.MIN_VALUE && (h == null || h.getId() == s.takip)) {
			s.takip = Integer.MIN_VALUE;
			s.takipAdi = "";
			Tekrar.bildir(Tekrar.t("Takip kalktı: kamera noktalardaki yöne bakar"));
		} else if (h != null) {
			s.takip = h.getId();
			s.takipAdi = h.getName().getString();
			Tekrar.bildir(Tekrar.t("Yol boyunca bakılacak: ") + s.takipAdi);
		} else {
			Tekrar.bildir(Tekrar.t("Önce oyunda sol tıkla birini seç"));
			return;
		}
		kaydet();
	}

	static void sahneDegistir(int yon) {
		if (!duzenlenebilir()) return;
		int n = sahneSayisi();
		secili = ((sahneSirasi() + yon) % n + n) % n;
		seciliNokta = -1;
		kaydet();
		Tekrar.bildir(sahne().ad + " · " + noktalar().size() + " " + Tekrar.t("nokta"));
	}

	static void yeniSahne() {
		if (!duzenlenebilir()) return;
		int no = 1;
		for (Sahne s : SAHNELER) {
			if (s.ad.startsWith("Sahne ")) {
				try {
					no = Math.max(no, Integer.parseInt(s.ad.substring(6).trim()) + 1);
				} catch (NumberFormatException ignored) {
				}
			}
		}
		SAHNELER.add(new Sahne("Sahne " + no));
		secili = SAHNELER.size() - 1;
		seciliNokta = -1;
		kaydet();
		Tekrar.bildir(Tekrar.t("Yeni sahne") + ": " + sahne().ad);
	}

	static void sahneSil() {
		if (!duzenlenebilir()) return;
		if (SAHNELER.size() <= 1) {
			temizle();
			return;
		}
		String ad = sahne().ad;
		SAHNELER.remove(sahneSirasi());
		secili = Math.max(0, secili - 1);
		seciliNokta = -1;
		kaydet();
		Tekrar.bildir(Tekrar.t("Sahne silindi") + ": " + ad);
	}

	/** Verilen zamana (ms) en yakın noktanın sırası; uzaklık sinirMs'den büyükse -1 */
	static int yakin(long t, long sinirMs) {
		List<Nokta> l = noktalar();
		int en = -1;
		long d = Long.MAX_VALUE;
		for (int i = 0; i < l.size(); i++) {
			long x = Math.abs(l.get(i).zaman() - t);
			if (x < d) {
				d = x;
				en = i;
			}
		}
		return d <= sinirMs ? en : -1;
	}

	/* ---------- Oynatma ---------- */

	/** M: yolu oynat / durdur */
	static void oynatDurdur(Minecraft mc) {
		if (oynuyor || baslatBekliyor) {
			durdur(true);
			Tekrar.bildir(Tekrar.t("Kamera yolu durdu"));
			return;
		}
		oynat(mc);
	}

	static void oynat(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return;
		List<Nokta> l = noktalar();
		if (l.size() < 2) {
			Tekrar.bildir(Tekrar.t("Önce en az 2 kamera noktası ekle ({tus})").replace("{tus}", Tekrar.YOL_NOKTA.getTranslatedKeyMessage().getString()));
			return;
		}
		Kamera.sec(Kamera.Mod.SERBEST);
		long ilk = l.get(0).zaman();
		o.durdur(true);
		// Geri gitmek bağlantıyı yeniden kurar: oynatma, tekrar yerleşince başlar
		o.git(ilk);
		baslatBekliyor = true;
		oynuyor = false;
		Tekrar.bildir(Tekrar.t("Kamera yolu oynuyor") + " · " + tusAdi() + ": " + Tekrar.t("durdur"));
	}

	/** durdurTekrar: tekrarı da duraklat */
	static void durdur(boolean durdurTekrar) {
		boolean vardi = oynuyor || baslatBekliyor;
		oynuyor = baslatBekliyor = false;
		Oynatici o = Oynatici.aktif();
		if (vardi && durdurTekrar && o != null) o.durdur(true);
	}

	/** Her tik (Oynatici.tik'ten sonra) */
	static void tik(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return;
		if (!o.dosya.equals(yuklenen)) yukle(o.dosya);
		List<Nokta> l = noktalar();
		if (baslatBekliyor) {
			if (o.yukleniyor() || mc.player == null) return;
			baslatBekliyor = false;
			if (l.size() < 2) return;
			oynuyor = true;
			o.durdur(false);
		}
		if (!oynuyor) {
			cizgiTik(mc, o, l);
			return;
		}
		if (l.size() < 2 || mc.player == null) {
			oynuyor = false;
			return;
		}
		long t = o.gecen();
		long son = l.get(l.size() - 1).zaman();
		double[] k = konum(Math.min(t, son), 1f);
		// Görünmez kamera yolla birlikte gider (yol bitince serbest kamera oradan devam eder)
		mc.player.snapTo(k[0], k[1] - mc.player.getEyeHeight(), k[2], (float) k[3], (float) k[4]);
		mc.player.setDeltaMovement(Vec3.ZERO);
		if (t >= son || o.bitti()) {
			oynuyor = false;
			o.durdur(true);
			Tekrar.bildir(Tekrar.t("Kamera yolu bitti"));
		} else if (o.durdu()) {
			// Biri tekrarı duraklattı (K / menü): yol da durur
			oynuyor = false;
		}
	}

	/** Yol dururken dünyada parçacıklarla görünür (noktalar parlak, aralar ince) */
	private static void cizgiTik(Minecraft mc, Oynatici o, List<Nokta> l) {
		if (!cizgi || l.isEmpty() || mc.level == null || o.yukleniyor() || TekrarVideo.aktif() || ++cizgiSayac % 15 != 0) return;
		for (Nokta n : l) mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, n.x(), n.y(), n.z(), 0, 0, 0);
		if (l.size() < 2) return;
		long bas = l.get(0).zaman(), son = l.get(l.size() - 1).zaman();
		// Yaklaşık her 1,5 blokta bir parçacık (en fazla 80)
		double uzunluk = 0;
		for (int i = 1; i < l.size(); i++) {
			Nokta a = l.get(i - 1), b = l.get(i);
			uzunluk += Math.sqrt((a.x() - b.x()) * (a.x() - b.x()) + (a.y() - b.y()) * (a.y() - b.y()) + (a.z() - b.z()) * (a.z() - b.z()));
		}
		int adet = (int) Math.max(8, Math.min(80, uzunluk / 1.5));
		for (int i = 1; i < adet; i++) {
			double[] k = konum(bas + (son - bas) * (i / (double) adet), 1f);
			mc.level.addParticle(ParticleTypes.END_ROD, k[0], k[1], k[2], 0, 0, 0);
		}
	}

	/** Kare başına kamera (Kamera.kare'den): yol oynarken */
	static double[] kare(float kismi) {
		List<Nokta> l = noktalar();
		if (!oynuyor || l.size() < 2) return null;
		Oynatici o = Oynatici.aktif();
		if (o == null || o.yukleniyor()) return null;
		double t = o.kareGecen(kismi);
		return konum(Math.min(t, l.get(l.size() - 1).zaman()), kismi);
	}

	/** Yolun t anındaki konumu ve bakışı: {x, y, z, yRot, xRot}; takip varsa bakış o kişiye */
	static double[] konum(double t, float kismi) {
		double[] k = yolKonumu(t);
		if (k == null) return null;
		Sahne s = sahne();
		Minecraft mc = Minecraft.getInstance();
		if (s.takip != Integer.MIN_VALUE && mc.level != null) {
			Entity e = mc.level.getEntity(s.takip);
			if (e != null && !e.isRemoved()) {
				Vec3 hedef = e.getEyePosition(kismi);
				double dx = hedef.x - k[0], dy = hedef.y - k[1], dz = hedef.z - k[2];
				double yatay = Math.sqrt(dx * dx + dz * dz);
				k[3] = Math.toDegrees(Math.atan2(-dx, dz));
				k[4] = Mth.clamp(Math.toDegrees(Math.atan2(-dy, yatay)), -90, 90);
			}
		}
		return k;
	}

	private static double[] yolKonumu(double t) {
		List<Nokta> l = noktalar();
		int n = l.size();
		if (n == 0) return null;
		if (n == 1 || t <= l.get(0).zaman()) return dizi(l.get(0));
		if (t >= l.get(n - 1).zaman()) return dizi(l.get(n - 1));
		int i = 0;
		while (i < n - 2 && l.get(i + 1).zaman() <= t) i++;
		Nokta p1 = l.get(i), p2 = l.get(i + 1);
		double u = (t - p1.zaman()) / (double) Math.max(1, p2.zaman() - p1.zaman());
		double y1 = p1.yRot(), y2 = yakinAci(p2.yRot(), y1);
		if (sahne().duz) {
			return new double[] { Mth.lerp(u, p1.x(), p2.x()), Mth.lerp(u, p1.y(), p2.y()), Mth.lerp(u, p1.z(), p2.z()), Mth.lerp(u, y1, y2),
					Mth.lerp(u, p1.xRot(), p2.xRot()) };
		}
		Nokta p0 = i > 0 ? l.get(i - 1) : p1, p3 = i + 2 < n ? l.get(i + 2) : p2;
		// Bakış açısı en kısa yoldan döner (359° → 1° tam tur atmaz)
		double y0 = yakinAci(p0.yRot(), y1), y3 = yakinAci(p3.yRot(), y2);
		return new double[] { cr(p0.x(), p1.x(), p2.x(), p3.x(), u), cr(p0.y(), p1.y(), p2.y(), p3.y(), u), cr(p0.z(), p1.z(), p2.z(), p3.z(), u),
				cr(y0, y1, y2, y3, u), Math.max(-90, Math.min(90, cr(p0.xRot(), p1.xRot(), p2.xRot(), p3.xRot(), u))) };
	}

	private static double[] dizi(Nokta p) {
		return new double[] { p.x(), p.y(), p.z(), p.yRot(), p.xRot() };
	}

	/** a'yı b'ye en yakın eşdeğer açıya çevir */
	private static double yakinAci(double a, double b) {
		double d = ((a - b) % 360 + 540) % 360 - 180;
		return b + d;
	}

	/** Catmull-Rom eğrisi */
	private static double cr(double p0, double p1, double p2, double p3, double u) {
		double u2 = u * u, u3 = u2 * u;
		return 0.5 * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
	}

	/** Tekrar kapanınca */
	static void sifirla() {
		oynuyor = baslatBekliyor = false;
		seciliNokta = -1;
	}

	/** Kayıt silinince / adı değişince kamera yolu dosyası da */
	static void dosyaTasi(Path eski, Path yeni) {
		Path e = dosyasi(eski);
		try {
			if (Files.exists(e)) {
				if (yeni == null) Files.deleteIfExists(e);
				else Files.move(e, dosyasi(yeni));
			}
		} catch (IOException ex) {
			KczClient.LOG.warn("KCZ Tekrar: kamera yolu taşınamadı: {}", ex.toString());
		}
		if (eski.equals(yuklenen)) yuklenen = null;
	}
}
