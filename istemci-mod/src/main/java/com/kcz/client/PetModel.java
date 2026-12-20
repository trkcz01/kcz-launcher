package com.kcz.client;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Launcher'daki petlerin ve kıyafetlerin oyundaki modeli. Veri assets/kcz-client/pet altında; onu pet-uret.mjs launcher'ın
 * çizimlerinden (ui/kozmetik.js) üretir. Birim: 1 = 1 skin pikseli, y yukarı, ön yüz +z.
 */
public final class PetModel {
	/** Bir köşe yazılır: konum, doku yeri, ışık (tam parlak mı), yön */
	public interface Yazici {
		void kose(float x, float y, float z, float u, float v, boolean parlak, float nx, float ny, float nz);
	}

	/** Yüzler: köşe, u yönü, v yönü (aşağı), dışa bakan yön. pet-uret.mjs'teki adlarla aynı. */
	private static final String[] YUZ_AD = { "on", "arka", "sol", "sag", "ust", "alt" };
	private static final float[][][] YUZ = {
			{ { 0, 1, 1 }, { 1, 0, 0 }, { 0, -1, 0 }, { 0, 0, 1 } },
			{ { 1, 1, 0 }, { -1, 0, 0 }, { 0, -1, 0 }, { 0, 0, -1 } },
			{ { 1, 1, 1 }, { 0, 0, -1 }, { 0, -1, 0 }, { 1, 0, 0 } },
			{ { 0, 1, 0 }, { 0, 0, 1 }, { 0, -1, 0 }, { -1, 0, 0 } },
			{ { 0, 1, 0 }, { 1, 0, 0 }, { 0, 0, 1 }, { 0, 1, 0 } },
			{ { 0, 0, 1 }, { 1, 0, 0 }, { 0, 0, -1 }, { 0, -1, 0 } } };

	private record Kutu(int kemik, float[] a, float[] s, boolean parlak, float[][] yuz) {
	}

	/** Hareketin bir değeri: sabit, sürekli dönen (pervane) ya da eğri */
	private record Kanal(int yer, float bas, float tur, float[] egri) {
	}

	public final String id;
	/** Uçan pet mi (yerde yürümez) */
	public final boolean ucar;
	/** Doku null ise petin dokusu oyuncunun kendi skini (Mini sen) */
	public final boolean skinli;
	public final int en, boy;
	private final byte[] renkNo, isik;
	private final String[] renkler, boya;
	private final int[] ust;
	private final Kutu[] kutular;
	private final Kanal[] yan, omuz, yuru, kos;
	/** Bir adım döngüsünde kaç blok gider: yürürken, koşarken */
	public final float yuruTur, kosTur;
	private final float sure;
	/** Kıyafet türü (sapka, maske, zirh, sirt, pelerin); pette boş */
	public final String tur;
	/** Şapka: altındaki maskenin kesildiği yükseklik (yoksa boş). Zırh: omzun üstü */
	public final String kes;
	public final float omuzUstu;

	private static Map<String, PetModel> hepsi, kiyafetler;

	/** Petler ilk kullanımda okunur; okunamazsa boş kalır (oyun bozulmaz) */
	public static PetModel al(String id) {
		if (hepsi == null) hepsi = dosya("petler.json");
		return id == null ? null : hepsi.get(id);
	}

	public static PetModel kiyafet(String id) {
		if (id == null || id.isEmpty()) return null;
		if (kiyafetler == null) kiyafetler = dosya("kiyafetler.json");
		return kiyafetler.get(id);
	}

	private static Map<String, PetModel> dosya(String ad) {
		Map<String, PetModel> m = new HashMap<>();
		try (InputStream g = PetModel.class.getResourceAsStream("/assets/kcz-client/pet/" + ad)) {
			JsonObject o = JsonParser.parseReader(new InputStreamReader(g, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var e : o.entrySet()) m.put(e.getKey(), new PetModel(e.getKey(), e.getValue().getAsJsonObject()));
		} catch (Exception e) {
			KczClient.LOG.warn("{} okunamadı: {}", ad, e.toString());
		}
		return m;
	}

	private PetModel(String id, JsonObject o) {
		this.id = id;
		tur = o.has("tur") && o.get("tur").isJsonPrimitive() ? o.get("tur").getAsString() : "";
		boolean pet = tur.isEmpty();
		kes = o.has("kes") ? o.get("kes").getAsString() : "";
		omuzUstu = !pet && o.has("omuz") ? o.get("omuz").getAsFloat() : 24.2f;
		ucar = pet && "ucar".equals(o.get("yer").getAsString());
		sure = o.get("sure").getAsFloat();
		boya = pet ? yazilar(o.getAsJsonArray("boya")) : new String[0];
		renkler = yazilar(o.getAsJsonArray("renkler"));
		skinli = o.get("doku").isJsonNull();
		if (skinli) {
			en = boy = 64;
			renkNo = isik = null;
		} else {
			JsonObject d = o.getAsJsonObject("doku");
			en = d.get("en").getAsInt();
			boy = d.get("boy").getAsInt();
			renkNo = Base64.getDecoder().decode(d.get("renk").getAsString());
			isik = Base64.getDecoder().decode(d.get("isik").getAsString());
		}
		JsonArray k = o.getAsJsonArray("kemik");
		ust = new int[k.size()];
		for (int i = 0; i < ust.length; i++) ust[i] = k.get(i).getAsInt();
		JsonArray kl = o.getAsJsonArray("kutu");
		kutular = new Kutu[kl.size()];
		for (int i = 0; i < kutular.length; i++) {
			JsonObject b = kl.get(i).getAsJsonObject(), y = b.getAsJsonObject("y");
			float[][] yuz = new float[6][];
			for (int f = 0; f < 6; f++) if (y.has(YUZ_AD[f])) yuz[f] = sayilar(y.getAsJsonArray(YUZ_AD[f]));
			kutular[i] = new Kutu(b.get("k").getAsInt(), sayilar(b.getAsJsonArray("a")), sayilar(b.getAsJsonArray("s")), b.has("e"), yuz);
		}
		yan = kanallar(o.getAsJsonArray("yan"));
		boolean yurur = pet && !ucar;
		omuz = pet ? kanallar(o.getAsJsonArray("omuz")) : null;
		yuru = yurur ? kanallar(o.getAsJsonArray("yuru")) : null;
		kos = yurur ? kanallar(o.getAsJsonArray("kos")) : null;
		yuruTur = yurur ? o.getAsJsonArray("tur").get(0).getAsFloat() : 1;
		kosTur = yurur ? o.getAsJsonArray("tur").get(1).getAsFloat() : 1;
	}

	private static String[] yazilar(JsonArray a) {
		String[] s = new String[a.size()];
		for (int i = 0; i < s.length; i++) s[i] = a.get(i).getAsString();
		return s;
	}

	private static float[] sayilar(JsonArray a) {
		float[] s = new float[a.size()];
		for (int i = 0; i < s.length; i++) s[i] = a.get(i).getAsFloat();
		return s;
	}

	private static Kanal[] kanallar(JsonArray a) {
		Kanal[] l = new Kanal[a.size()];
		for (int i = 0; i < l.length; i++) {
			JsonArray c = a.get(i).getAsJsonArray();
			int yer = c.get(0).getAsInt() * 6 + c.get(1).getAsInt();
			l[i] = switch (c.get(2).getAsString()) {
				case "tur" -> new Kanal(yer, c.get(4).getAsFloat(), c.get(3).getAsFloat(), null);
				case "egri" -> {
					float alt = c.get(3).getAsFloat(), fark = c.get(4).getAsFloat();
					byte[] b = Base64.getDecoder().decode(c.get(5).getAsString());
					float[] v = new float[b.length / 2];
					for (int k = 0; k < v.length; k++) v[k] = alt + fark * ((b[k * 2] & 255) | (b[k * 2 + 1] & 255) << 8) / 65535f;
					yield new Kanal(yer, 0, 0, v);
				}
				default -> new Kanal(yer, c.get(3).getAsFloat(), 0, null);
			};
		}
		return l;
	}

	/* ---------- Hareket ---------- */
	/** o: döngünün neresinde (tam kısmı önemsiz) */
	private static void oku(Kanal[] l, double yer, float[] cikti) {
		float o = (float) (yer - Math.floor(yer));
		for (Kanal k : l) {
			if (k.egri == null) {
				cikti[k.yer] = k.bas + k.tur * o;
				continue;
			}
			float x = o * k.egri.length;
			int i = Math.min((int) x, k.egri.length - 1);
			float a = k.egri[i], b = k.egri[(i + 1) % k.egri.length];
			cikti[k.yer] = a + (b - a) * (x - i);
		}
	}

	/**
	 * Her kemiğin son yeri. otur: 0 yürür / uçar, 1 oturur, yatar ya da tüner; arası yumuşak geçiş.
	 * @param kok petin dünyadaki yeri, yönü ve boyu
	 * @param adim yürüyende adım döngüsü (1 = bir tam adım çifti), uçanda saniye
	 * @param hizli 0 yürüyüş, 1 koşu
	 */
	private float oturKalk = Float.NaN;
	private float[] ayakta;

	/** Ayakta duruş: parçalar yerinde durur (yer sıfırlanırsa pet üst üste çöker, toprağa gömülür), sadece adımın salladığı açılar düzelir */
	private float[] ayakta() {
		if (ayakta == null) {
			float[] d = new float[ust.length * 6];
			oku(yuru, 0, d);
			for (Kanal k : yuru) if (k.yer % 6 > 2 && k.egri != null) d[k.yer] = 0;
			ayakta = d;
		}
		return ayakta;
	}

	/** Oturma pozunda en alt nokta yerin ne kadar altında (model birimi): o kadar yukarı kaldırılır, yere gömülmez */
	public float oturKalk() {
		if (Float.isNaN(oturKalk)) {
			float[] en = { 0 };
			Yazici y = (x, yy, z, u, v, p, nx, ny, nz) -> en[0] = Math.min(en[0], yy);
			for (int i = 0; i < 8; i++) yaz(kemikler(new Matrix4f(), 0, 0, i * sure / 8, 1, 0), y);
			oturKalk = -en[0];
		}
		return oturKalk;
	}

	public Matrix4f[] kemikler(Matrix4f kok, double adim, float hizli, double durusZamani, float otur, float salinim) {
		float[] a = new float[ust.length * 6];
		if (otur < 1f) {
			if (ucar) oku(yan, adim / sure, a);
			else {
				karistir(a, yuru, kos, adim, adim, hizli);
				// Dururken düz duruş: adım pozu yumuşakça ayakta duruşa döner
				if (salinim < 0.999f) {
					float s = salinim * salinim * (3 - 2 * salinim);
					float[] d = ayakta();
					for (int i = 0; i < a.length; i++) a[i] = d[i] + (a[i] - d[i]) * s;
				}
			}
		}
		if (otur > 0f) {
			float[] b = new float[a.length];
			oku(omuz, durusZamani / sure, b);
			if (otur >= 1f) a = b;
			else for (int i = 0; i < a.length; i++) a[i] += (b[i] - a[i]) * otur;
		}
		return yerlestir(new Matrix4f[] { kok }, a);
	}

	/** Kıyafet: kökler oyuncunun kemikleri (kafa, gövde, sağ kol, sol kol, sağ bacak, sol bacak, sırt); null = o parça çizilmez */
	public Matrix4f[] giyili(Matrix4f[] kokler, double zaman) {
		float[] a = new float[ust.length * 6];
		oku(yan, zaman / sure, a);
		return yerlestir(kokler, a);
	}

	private Matrix4f[] yerlestir(Matrix4f[] kokler, float[] a) {
		Matrix4f[] m = new Matrix4f[ust.length];
		for (int i = 0; i < m.length; i++) {
			int j = i * 6;
			Matrix4f u = ust[i] < 0 ? kokler[-1 - ust[i]] : m[ust[i]];
			if (u == null) continue;
			m[i] = new Matrix4f(u).translate(a[j], a[j + 1], a[j + 2]).rotateZYX((float) Math.toRadians(a[j + 5]),
					(float) Math.toRadians(a[j + 4]), (float) Math.toRadians(a[j + 3]));
		}
		return m;
	}

	private static void karistir(float[] a, Kanal[] x, Kanal[] y, double xYer, double yYer, float oran) {
		if (oran < 1f) oku(x, xYer, a);
		if (oran <= 0f) return;
		float[] b = new float[a.length];
		oku(y, yYer, b);
		for (int i = 0; i < a.length; i++) a[i] = oran >= 1f ? b[i] : a[i] + (b[i] - a[i]) * oran;
	}

	/** Bütün yüzleri sırayla yazar (her yüz 4 köşe, dışarıdan bakınca saat yönünün tersine) */
	public void yaz(Matrix4f[] m, Yazici y) {
		Vector3f p = new Vector3f(), n = new Vector3f();
		for (Kutu k : kutular) {
			Matrix4f d = m[k.kemik];
			if (d == null) continue;
			for (int f = 0; f < 6; f++) {
				float[] r = k.yuz[f];
				if (r == null) continue;
				float[][] q = YUZ[f];
				d.transformDirection(n.set(q[3][0], q[3][1], q[3][2])).normalize();
				for (int c = 0; c < 4; c++) {
					int u = c == 2 || c == 3 ? 1 : 0, v = c == 1 || c == 2 ? 1 : 0;
					d.transformPosition(p.set(k.a[0] + (q[0][0] + q[1][0] * u + q[2][0] * v) * k.s[0], k.a[1] + (q[0][1] + q[1][1] * u + q[2][1] * v) * k.s[1],
							k.a[2] + (q[0][2] + q[1][2] * u + q[2][2] * v) * k.s[2]));
					y.kose(p.x, p.y, p.z, (r[0] + u * r[2]) / (float) en, (r[1] + v * r[3]) / (float) boy, k.parlak, n.x, n.y, n.z);
				}
			}
		}
	}

	/* ---------- Doku ve boya (ui/kozmetik.js'teki boyaci ile aynı hesap) ---------- */
	/** Dokunun pikselleri (ABGR), istenirse petin rengi değişmiş: renk "#d62f2f" ya da boş */
	public int[] doku(String renk) {
		int[] c = new int[renkler.length];
		for (int i = 0; i < c.length; i++) c[i] = boya.length > 0 && renk != null && !renk.isEmpty() ? boyali(renkler[i], renk) : sayi(renkler[i]);
		int[] p = new int[en * boy];
		for (int i = 0; i < p.length; i++) {
			int no = renkNo[i] & 255;
			if (no >= c.length) continue;
			float l = (isik[i] & 255) / 128f;
			int r = Math.min(255, Math.round((c[no] >> 16 & 255) * l)), g = Math.min(255, Math.round((c[no] >> 8 & 255) * l)), b = Math.min(255, Math.round((c[no] & 255) * l));
			p[i] = 0xFF000000 | b << 16 | g << 8 | r;
		}
		return p;
	}

	private static int sayi(String h) {
		return Integer.parseInt(h.substring(1), 16);
	}

	private static float[] hsl(int c) {
		float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f, u = Math.max(r, Math.max(g, b)), a = Math.min(r, Math.min(g, b)), f = u - a, l = (u + a) / 2;
		if (f == 0) return new float[] { 0, 0, l };
		float h = u == r ? ((g - b) / f + 6) % 6 : u == g ? (b - r) / f + 2 : (r - g) / f + 4;
		return new float[] { h * 60, f / (1 - Math.abs(2 * l - 1)), l };
	}

	private static float kanal(float n, float h, float s, float l) {
		float k = (n + h / 30 + 12) % 12;
		return l - s * Math.min(l, 1 - l) * Math.max(-1, Math.min(Math.min(k - 3, 9 - k), 1));
	}

	private static float arada(float v, float a, float b) {
		return Math.max(a, Math.min(b, v));
	}

	private int boyali(String eski, String hedef) {
		int c = sayi(eski);
		boolean var = false;
		for (String x : boya) var |= x.equals(eski);
		if (!var) return c;
		float[] m = hsl(sayi(boya[0])), y = hsl(sayi(hedef)), q = hsl(c);
		boolean canli = m[1] > 0.2f && q[1] > 0.2f;
		float h = (y[0] + (canli ? (q[0] - m[0] + 540) % 360 - 180 : 0) + 360) % 360;
		float s = arada(y[1] * (canli ? arada(q[1] / m[1], 0.7f, 1.15f) : 1), 0, 1), l = arada(y[2] + q[2] - m[2], 0.05f, 0.96f);
		return Math.round(255 * kanal(0, h, s, l)) << 16 | Math.round(255 * kanal(8, h, s, l)) << 8 | Math.round(255 * kanal(4, h, s, l));
	}
}
