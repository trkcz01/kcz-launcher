package com.kcz.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.joml.Quaternionf;

/**
 * Esc'de karakterin pozu: el sallar, oturur ya da dans eder. Sadece çizim ve sadece kendi ekranında
 * (sunucuya bir şey gitmez, başkaları görmez). Esc kamerası dışarı çıkarken yavaşça başlar, dönerken biter;
 * pozlar arasında yumuşak geçiş yapar.
 *
 * Model açıları (radyan): xRot eksi = kol/bacak öne-yukarı; sağ kolda zRot artı = yana kalkar (sol kolda eksi).
 * Mixinler: kol/bacak açıları modelin hazırlandığı yerde ({@link #uygula}), oturma alçalması ve dans dönüşü
 * karakter çizilmeden önce ({@link #govde}).
 */
public final class Poz {
	private Poz() {
	}

	public static final String[] POZLAR = { "selam", "otur", "dans" };

	/** Ekranda görünen poz ve bir önceki (geçiş için) */
	private static String aktif = "yok", onceki = "yok";
	/** Önceki pozdan aktif poza geçiş (0..1) */
	private static float gecis = 1f;
	/** Pozların başladığı an (animasyon zamanı) */
	private static long aktifBas = System.nanoTime(), oncekiBas = aktifBas;
	/** Genel ağırlık: kamera dışarıda mı × karakter poz verebilir mi (ayakta, binekte değil) */
	private static float ag = 0f, uygunluk = 0f;

	/** Seçili poz (ayardan) */
	public static String secili() {
		return Ayar.get().escPoz;
	}

	/** Esc panelindeki düğme: aynı poza tekrar basınca kapanır */
	public static void sec(String poz) {
		String yeni = poz.equals(secili()) ? "yok" : poz;
		Ayar.get().escPoz = yeni;
		Ayar.kaydet();
		Player o = Minecraft.getInstance().player;
		if (yeni.equals("yok") || o == null || uygun(o)) return;
		EscKamera.uyar(Dil.t("Ayakta dururken poz verilir"));
	}

	private static boolean uygun(Player o) {
		return o.getPose() == net.minecraft.world.entity.Pose.STANDING && !o.isPassenger() && !o.isSleeping();
	}

	/** Her kare (EscKamera'dan): disari = kameranın dışarıda olma oranı (0..1, yumuşatılmış) */
	static void tik(float dt, float disari) {
		long simdi = System.nanoTime();
		String istenen = secili();
		if (!istenen.equals(aktif)) {
			// Yarım kalmış geçişte yeni poz gelirse: ekranda ağırlığı fazla olan önceki sayılır
			if (gecis >= 0.5f || onceki.equals(istenen)) {
				onceki = aktif;
				oncekiBas = aktifBas;
			}
			aktif = istenen;
			aktifBas = simdi;
			gecis = 0f;
		}
		gecis = Math.min(1f, gecis + dt / 0.4f);
		Player o = Minecraft.getInstance().player;
		float hedef = o != null && uygun(o) ? 1f : 0f;
		uygunluk += (hedef - uygunluk) * (1f - (float) Math.exp(-dt * 10));
		// Esc açılınca dans/selam baştan başlasın
		if (ag <= 0.001f && disari > 0.001f) {
			aktifBas = simdi;
			oncekiBas = simdi;
		}
		ag = disari * uygunluk;
	}

	/** Bu kare bir poz çizilecek mi */
	private static boolean var() {
		return ag > 0.001f && !("yok".equals(aktif) && ("yok".equals(onceki) || gecis >= 1f));
	}

	/** Bu varlık (26.x: çizim durumundaki kimlik) kendi karakterin mi ve poz var mı */
	public static boolean bizim(int id) {
		Player o = Minecraft.getInstance().player;
		return o != null && o.getId() == id && var();
	}

	public static boolean bizim(Entity v) {
		return v != null && v == Minecraft.getInstance().player && var();
	}

	// ---- Hesap: her poz, oyunun verdiği açılardan (v) hedef açıları yazar ----

	/** Parçalar: 0 kafa, 1 gövde, 2 sağ kol, 3 sol kol, 4 sağ bacak, 5 sol bacak; her biri {xRot, yRot, zRot} */
	private static final float[][] VAN = new float[6][3], A = new float[6][3], B = new float[6][3];
	/** Gövde: {alçalma (blok, eksi aşağı), dönüş (derece), kamera için sabit alçalma} */
	private static final float[] EK_A = new float[3], EK_B = new float[3];

	private static float sn(long bas) {
		return (System.nanoTime() - bas) / 1.0e9f;
	}

	private static float yumusak(float x) {
		return x * x * (3 - 2 * x);
	}

	private static final float PI = (float) Math.PI;

	private static void hedef(String poz, float t, float[][] p, float[] ek) {
		ek[0] = ek[1] = ek[2] = 0f;
		switch (poz) {
			case "selam" -> {
				// Sağ kol yana-yukarı kalkık, aşağı yukarı sallanır; kafa hafifçe yana eğilir.
				// (Tam dik ve öne olursa yukarıdaki kameraya doğru bakar, kısa görünür; yana ve hafif geride net okunur)
				float w = (float) Math.sin(t * 2 * PI * 1.6f);
				p[2][0] = 0.12f;
				p[2][1] = 0f;
				p[2][2] = 2.1f + 0.42f * w;
				p[3][2] = p[3][2] - 0.08f;
				p[0][2] = 0.07f;
			}
			case "otur" -> {
				// Yere oturur: bacaklar önde hafif açık, eller dizlerde, hafif nefes
				float n = (float) Math.sin(t * 2 * PI * 0.25f);
				ek[0] = ek[2] = -0.5f;
				p[4][0] = -1.42f;
				p[4][1] = 0.2f;
				p[4][2] = 0.06f;
				p[5][0] = -1.42f;
				p[5][1] = -0.2f;
				p[5][2] = -0.06f;
				p[2][0] = -0.62f + 0.03f * n;
				p[2][1] = -0.12f;
				p[2][2] = 0.1f;
				p[3][0] = -0.62f + 0.03f * n;
				p[3][1] = 0.12f;
				p[3][2] = -0.1f;
				p[1][0] = 0.02f * n;
			}
			case "dans" -> {
				// 120 BPM: her vuruşta hafif zıplar, gövde sağa sola döner, kafa ritme uyar.
				// İki figür sırayla (4'er saniye): kollar sırayla havaya / disko (sağ kol yukarı-çapraz, aşağı-karşı)
				float f = t * PI; // bir tur = iki vuruş
				float s = (float) Math.sin(f);
				float vurus = 1f - Math.abs(s);
				float d = t % 8f;
				float k = d < 3.5f ? 0f : d < 4f ? yumusak((d - 3.5f) / 0.5f) : d < 7.5f ? 1f : 1f - yumusak((d - 7.5f) / 0.5f);
				ek[0] = -0.075f * vurus;
				ek[1] = (16f - 6f * k) * s;
				// Figür 1: kollar sırayla havaya
				float sag = Math.max(0f, s), sol = Math.max(0f, -s);
				float x1r = -0.15f - 0.3f * sag, z1r = 0.3f + 2.25f * sag;
				float x1l = -0.15f - 0.3f * sol, z1l = -(0.3f + 2.25f * sol);
				// Figür 2: disko
				float u = (s + 1f) / 2f;
				float x2r = -0.75f + 0.4f * u, z2r = -0.4f + 2.8f * u;
				float x2l = -0.1f, z2l = -0.45f - 0.1f * s;
				p[2][0] = x1r + (x2r - x1r) * k;
				p[2][1] = 0f;
				p[2][2] = z1r + (z2r - z1r) * k;
				p[3][0] = x1l + (x2l - x1l) * k;
				p[3][1] = 0f;
				p[3][2] = z1l + (z2l - z1l) * k;
				// Bacaklar: kalça sallanır gibi yana, adım gibi hafif öne
				p[4][0] = -0.28f * Math.max(0f, -s);
				p[4][2] = 0.09f + 0.07f * s;
				p[5][0] = -0.28f * Math.max(0f, s);
				p[5][2] = -0.09f + 0.07f * s;
				p[0][0] += 0.16f * vurus - 0.06f;
				p[0][2] = 0.12f * s;
			}
			default -> {
			}
		}
	}

	/** Önceki ve aktif pozu oyunun açılarıyla karıştırıp parçalara yazar */
	private static void hesapla() {
		for (int i = 0; i < 6; i++) {
			System.arraycopy(VAN[i], 0, A[i], 0, 3);
			System.arraycopy(VAN[i], 0, B[i], 0, 3);
		}
		hedef(onceki, sn(oncekiBas), A, EK_A);
		hedef(aktif, sn(aktifBas), B, EK_B);
	}

	/** Model parçaları (oyunun açıları kurulduktan sonra): pozu uygular */
	public static void uygula(ModelPart bas, ModelPart govde, ModelPart sagKol, ModelPart solKol, ModelPart sagBacak, ModelPart solBacak) {
		ModelPart[] m = { bas, govde, sagKol, solKol, sagBacak, solBacak };
		for (int i = 0; i < 6; i++) {
			VAN[i][0] = m[i].xRot;
			VAN[i][1] = m[i].yRot;
			VAN[i][2] = m[i].zRot;
		}
		hesapla();
		float g = yumusak(gecis), a = ag;
		for (int i = 0; i < 6; i++) {
			m[i].xRot = karistir(VAN[i][0], A[i][0], B[i][0], g, a);
			m[i].yRot = karistir(VAN[i][1], A[i][1], B[i][1], g, a);
			m[i].zRot = karistir(VAN[i][2], A[i][2], B[i][2], g, a);
		}
	}

	private static float karistir(float v, float a, float b, float g, float ag) {
		float p = a + (b - a) * g;
		return v + (p - v) * ag;
	}

	/** Karakter çizilmeden önce: oturunca alçalır, dansta zıplar ve döner */
	public static void govde(PoseStack ps) {
		hesapla();
		float g = yumusak(gecis);
		float dy = karistir(0f, EK_A[0], EK_B[0], g, ag);
		float don = karistir(0f, EK_A[1], EK_B[1], g, ag);
		if (dy != 0f) ps.translate(0.0, dy, 0.0);
		if (don != 0f) ps.rotateAround(new Quaternionf().rotationY((float) Math.toRadians(don)), 0f, 0f, 0f);
	}

	/**
	 * Eski sürümler: oyun her karede bazı açıları (kafa/gövde yana eğilmesi) sıfırlamaz ve model herkes için ortaktır.
	 * Poz verilen model bir sonraki kurulumda baştaki duruşa döner ki başka oyunculara/zombilere geçmesin.
	 */
	private static Object kirli = null;

	public static boolean temizle(Object model) {
		if (kirli != model) return false;
		kirli = null;
		return true;
	}

	public static void kirlendi(Object model) {
		kirli = model;
	}

	/** Kamera için: oturunca karakterin ne kadar alçaldığı (blok, eksi), zıplamasız */
	static float kameraAlcalma() {
		if (!var()) return 0f;
		hesapla();
		return karistir(0f, EK_A[2], EK_B[2], yumusak(gecis), ag);
	}

	/** Pozun adı (Esc paneli) */
	public static String ad(String poz) {
		return switch (poz) {
			case "selam" -> Dil.t("Selam");
			case "otur" -> Dil.t("Otur");
			case "dans" -> Dil.t("Dans");
			default -> Dil.t("Normal");
		};
	}
}
