package com.kcz.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Uyum;
import net.minecraft.client.player.AbstractClientPlayer;

/**
 * KCZ yakınlık sesli sohbeti (oyun tarafı). Ses launcher'da (WebRTC) işlenir; oyun bulunduğun sunucuyu,
 * yakındaki oyuncuları (mesafeleriyle), bas-konuş tuşunu ve ses ayarlarını (SesEkrani) config/kcz-ses.json'a yazar.
 * Launcher odadakileri, kimin konuştuğunu, mikrofon seviyesini ve cihazları config/kcz-ses-durum.json'a yazar.
 */
public final class Ses {
	/** Bu mesafeden uzaktakiler hiç duyulmaz (blok) */
	public static final double MESAFE = 48;

	/** Simgeler (assets/kcz-client/font/ses.json, 11x8 piksel) */
	public static final int KAPALI = 0, KONUSUYOR = 1, SUSTURDUN = 2, KILIT = 3, MIK = 4, SAGIR = 5, HOPARLOR = 6;
	private static final Component[] SIMGE = new Component[7];
	static {
		for (int i = 0; i < SIMGE.length; i++) {
			SIMGE[i] = Uyum.yaziTipi(Component.literal(String.valueOf((char) (0xE100 + i))), "ses").withStyle(s -> s.withColor(0xFFFFFF));
		}
	}

	public static Component simge(int i) {
		return SIMGE[i];
	}

	/** Boyanmış simge (beyaz simgeler bu renge döner, renkliler koyulaşır) */
	public static Component simge(int i, int renk) {
		return Uyum.yaziTipi(Component.literal(String.valueOf((char) (0xE100 + i))), "ses").withStyle(s -> s.withColor(renk & 0xFFFFFF));
	}

	/** Launcher'ın bildirdiği, odadaki (sesli sohbeti açık) KÇZ oyuncusu */
	public record Kisi(String uuid, String ad, boolean arkadas, boolean bagli, boolean konus) {
	}

	/** Mikrofon / hoparlör (id launcher'ın verdiği kimlik, "" = varsayılan) */
	public record Cihaz(String id, String ad) {
	}

	private static int sayac = 0;
	private static String sonYazilan = "";
	private static long sonYazma = 0, sonOkuma = 0, sonDegisim = 0;
	private static boolean dosyaVar = false;
	private static int bagli = 0;
	private static List<String> konusanlar = List.of();
	private static String hata = "";
	private static boolean konusuyor = false;
	/** Launcher'dan: odaya girildi mi, odadakiler, mikrofon seviyesi (0..1), şu an ses gidiyor mu */
	private static boolean odada = false, acik = false, mikVar = false, aktarma = true, taze = false;
	private static float mik = 0f;
	private static Map<String, Kisi> kisiler = Map.of();
	private static List<Cihaz> girisler = List.of(), cikislar = List.of();
	/** Ses ekranındaki "Kendini dinle" */
	public static boolean deneme = false;
	/** Sadece oyun testi: başının üstündeki simgeler herkes için (isimden) */
	public static boolean testSimge = false;

	private Ses() {
	}

	private static Path dosya(String ad) {
		return FabricLoader.getInstance().getConfigDir().resolve(ad);
	}

	/** UUID'yi launcher'daki biçime çevirir (tiresiz, küçük harf) */
	public static String temiz(Object u) {
		return u == null ? "" : u.toString().replace("-", "").toLowerCase(Locale.ROOT);
	}

	private static boolean ekranAcik() {
		return Uyum.ekran() instanceof SesEkrani;
	}

	public static void tick(Minecraft mc) {
		// İkinci oyun: sesli sohbet ilk oyunda (kcz-ses.json'a iki oyun birden yazmasın, silmesin de)
		if (KczClient.EK_OYUN) return;
		Ayar a = Ayar.get();
		boolean ekran = ekranAcik();
		if (!ekran) deneme = false;
		if (!a.yakinSes && !ekran) {
			if (dosyaVar) {
				try {
					Files.deleteIfExists(dosya("kcz-ses.json"));
				} catch (Exception e) {
					// önemli değil
				}
				dosyaVar = false;
				sifirla();
			}
			return;
		}
		konusuyor = a.yakinSes && KczClient.KONUS.isDown() && mc.player != null;
		// Ekran açıkken daha sık (ayar değişince launcher hemen duysun), yoksa saniyede 5 kez
		if (++sayac % (ekran ? 2 : 4) == 0) yaz(mc, a, ekran);
		long simdi = System.currentTimeMillis();
		if (simdi - sonOkuma > (ekran ? 70 : 400)) {
			sonOkuma = simdi;
			oku(simdi);
		}
	}

	private static void yaz(Minecraft mc, Ayar a, boolean ekran) {
		JsonObject o = new JsonObject();
		String sunucu = Arkadaslar.sunucu(mc);
		boolean oyunda = a.yakinSes && mc.player != null && mc.level != null && sunucu != null;
		o.addProperty("aktif", oyunda);
		if (oyunda) {
			o.addProperty("sunucu", sunucu.toLowerCase(Locale.ROOT));
			o.addProperty("ben", mc.player.getUUID().toString());
			o.addProperty("konus", konusuyor);
			o.addProperty("sadeceArkadas", a.sesSadeceArkadas);
			JsonArray l = new JsonArray();
			for (AbstractClientPlayer p : mc.level.players()) {
				if (p == mc.player) continue;
				double m = mc.player.distanceTo(p);
				if (m > MESAFE + 16) continue;
				JsonObject y = new JsonObject();
				y.addProperty("uuid", p.getUUID().toString());
				y.addProperty("ad", p.getName().getString());
				y.addProperty("mesafe", Math.round(m * 10) / 10.0);
				l.add(y);
			}
			o.add("yakinlar", l);
		}
		// Ses ayarları (launcher mikrofona, hoparlöre ve her kişinin sesine uygular)
		o.addProperty("mod", a.sesMod);
		o.addProperty("esik", Math.round(a.sesEsik * 1000) / 1000.0);
		o.addProperty("mikKazanc", Math.round(a.mikKazanc * 100) / 100.0);
		o.addProperty("genelSes", Math.round(a.genelSes * 100) / 100.0);
		o.addProperty("mikKapali", a.mikKapali);
		o.addProperty("sagir", a.sagir);
		JsonObject ks = new JsonObject();
		a.kisiSes.forEach((u, v) -> {
			if (Math.abs(v - 1f) > 0.005f) ks.addProperty(u, Math.round(v * 100) / 100.0);
		});
		o.add("kisiSes", ks);
		JsonArray su = new JsonArray();
		for (String u : a.kisiSustur) su.add(u);
		o.add("kisiSustur", su);
		o.addProperty("girisCihaz", a.girisCihaz);
		o.addProperty("cikisCihaz", a.cikisCihaz);
		o.addProperty("ekran", ekran);
		o.addProperty("deneme", ekran && deneme);
		String m = o.toString();
		long simdi = System.currentTimeMillis();
		// Değişmediyse saniyede bir yaz (launcher "oyun hâlâ açık" diye anlasın)
		if (!m.equals(sonYazilan) || simdi - sonYazma > 1000) {
			try {
				Path gecici = dosya("kcz-ses.json.tmp");
				Files.writeString(gecici, m, StandardCharsets.UTF_8);
				Files.move(gecici, dosya("kcz-ses.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				sonYazilan = m;
				sonYazma = simdi;
				dosyaVar = true;
			} catch (Exception e) {
				// bir sonraki turda tekrar
			}
		}
	}

	private static void sifirla() {
		konusanlar = List.of();
		bagli = 0;
		kisiler = Map.of();
		odada = false;
		acik = false;
		mik = 0f;
		taze = false;
	}

	private static void oku(long simdi) {
		try {
			Path d = dosya("kcz-ses-durum.json");
			long degisim = Files.exists(d) ? Files.getLastModifiedTime(d).toMillis() : 0;
			if (degisim == 0 || simdi - degisim > 10_000) {
				sifirla();
				hata = Dil.t("Launcher bağlı değil");
				return;
			}
			taze = true;
			if (degisim == sonDegisim) return;
			JsonObject k = JsonParser.parseString(Files.readString(d, StandardCharsets.UTF_8)).getAsJsonObject();
			sonDegisim = degisim;
			bagli = sayi(k, "bagli");
			List<String> kl = new ArrayList<>();
			if (k.has("konusanlar") && k.get("konusanlar").isJsonArray()) for (JsonElement e : k.getAsJsonArray("konusanlar")) kl.add(e.getAsString());
			konusanlar = kl;
			hata = yazi(k, "hata");
			odada = mantik(k, "oda");
			acik = mantik(k, "acik");
			mikVar = mantik(k, "mikVar");
			aktarma = !k.has("aktarma") || mantik(k, "aktarma");
			mik = k.has("mik") && k.get("mik").isJsonPrimitive() ? Math.max(0f, Math.min(1f, k.get("mik").getAsFloat())) : 0f;
			// Ara yazımlarda (launcher meşgulken) liste gelmez: eskisi kalır, simgeler yanıp sönmesin
			if (k.has("odada") && k.get("odada").isJsonArray()) {
				Map<String, Kisi> m = new HashMap<>();
				for (JsonElement e : k.getAsJsonArray("odada")) {
					if (!e.isJsonObject()) continue;
					JsonObject o = e.getAsJsonObject();
					String u = temiz(yazi(o, "u"));
					if (!u.isEmpty()) m.put(u, new Kisi(u, yazi(o, "ad"), mantik(o, "arkadas"), mantik(o, "bagli"), mantik(o, "konus")));
				}
				kisiler = Map.copyOf(m);
			} else if (!odada) {
				kisiler = Map.of();
			}
			if (k.has("girisler")) girisler = cihazlar(k.get("girisler"));
			if (k.has("cikislar")) cikislar = cihazlar(k.get("cikislar"));
		} catch (Exception e) {
			// yarım yazılmış dosya: sonra tekrar
		}
	}

	private static List<Cihaz> cihazlar(JsonElement e) {
		List<Cihaz> l = new ArrayList<>();
		if (e != null && e.isJsonArray()) {
			for (JsonElement x : e.getAsJsonArray()) {
				if (!x.isJsonObject()) continue;
				String id = yazi(x.getAsJsonObject(), "id"), ad = yazi(x.getAsJsonObject(), "ad");
				if (!id.isEmpty()) l.add(new Cihaz(id, ad.isEmpty() ? id : ad));
			}
		}
		return List.copyOf(l);
	}

	private static String yazi(JsonObject o, String a) {
		JsonElement e = o.get(a);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	private static boolean mantik(JsonObject o, String a) {
		JsonElement e = o.get(a);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}

	private static int sayi(JsonObject o, String a) {
		JsonElement e = o.get(a);
		return e != null && e.isJsonPrimitive() ? e.getAsInt() : 0;
	}

	/* ---------- Ekranlar için ---------- */

	public static int bagli() {
		return bagli;
	}

	public static String hata() {
		return hata;
	}

	/** Launcher bağlı ve odaya girildi (sunucudayken) */
	public static boolean odada() {
		return taze && odada;
	}

	public static boolean taze() {
		return taze;
	}

	public static boolean mikVar() {
		return mikVar;
	}

	/** Mikrofon seviyesi (0..1, -60 dB .. 0 dB) */
	public static float mik() {
		return mik;
	}

	/** Şu an ses gidiyor mu (bas-konuşta tuş, sesle açılmada eşik) */
	public static boolean gidiyor() {
		Ayar a = Ayar.get();
		if (!a.yakinSes || a.mikKapali || a.sagir) return false;
		return "ses".equals(a.sesMod) ? taze && acik : konusuyor;
	}

	/** Yabancılarla bağlanılmıyor mu (ayar ya da aktarma sunucusu yok) */
	public static boolean sadeceArkadas() {
		return Ayar.get().sesSadeceArkadas || !aktarma;
	}

	public static Kisi kisi(Object uuid) {
		return kisiler.get(temiz(uuid));
	}

	public static List<Cihaz> girisler() {
		return girisler;
	}

	public static List<Cihaz> cikislar() {
		return cikislar;
	}

	/**
	 * Bir oyuncunun başının üstündeki simge (yoksa null). Sadece sesli sohbetin açıkken bilinir:
	 * odada olmayan KÇZ oyuncusu = sesli sohbeti kapalı.
	 */
	public static Component durumSimgesi(Object uuid, String ad) {
		Ayar a = Ayar.get();
		if (testSimge) {
			String k = ad == null ? "" : ad.toLowerCase(Locale.ROOT);
			return k.contains("kapali") ? SIMGE[KAPALI] : k.contains("konus") ? SIMGE[KONUSUYOR]
					: k.contains("sustur") ? SIMGE[SUSTURDUN] : k.contains("kilit") ? SIMGE[KILIT] : null;
		}
		if (!a.yakinSes || !a.sesSimge || !odada()) return null;
		String u = temiz(uuid);
		Kisi k = kisiler.get(u);
		boolean kcz = k != null || KczOyunculari.kczMi(ad);
		if (!kcz) return null;
		if (a.kisiSustur.contains(u)) return SIMGE[SUSTURDUN];
		if (k == null) return SIMGE[KAPALI];
		if (k.konus()) return SIMGE[KONUSUYOR];
		if (sadeceArkadas() && !k.arkadas()) return SIMGE[KILIT];
		return null;
	}

	/** İsim etiketinin önüne durum simgesi (zaten ekliyse tekrar eklemez) */
	public static Component isimeEkle(Component isim, Object uuid, String ad) {
		if (isim == null) return null;
		List<Component> l = isim.getSiblings();
		if (!l.isEmpty()) {
			Component ilk = l.get(0);
			for (Component s : SIMGE) {
				if (ilk == s) return isim;
			}
		}
		Component s = durumSimgesi(uuid, ad);
		if (s == null) return isim;
		return Component.empty().append(s).append(" ").append(isim);
	}

	/** Sol altta küçük ses göstergesi: konuşuyor musun, kimler konuşuyor, mikrofon/ses kapalı mı */
	public static void ciz(Ciz g) {
		Minecraft mc = Minecraft.getInstance();
		Ayar a = Ayar.get();
		if (!a.yakinSes || mc.player == null) return;
		var font = mc.font;
		int x = 6, y = mc.getWindow().getGuiScaledHeight() - 60;
		List<Component> satirlar = new ArrayList<>();
		List<Integer> renkler = new ArrayList<>();
		for (String k : konusanlar) {
			satirlar.add(Component.empty().append(SIMGE[KONUSUYOR]).append(" " + k));
			renkler.add(0xFF86EFAC);
		}
		boolean oyunda = Arkadaslar.sunucu(mc) != null;
		if (a.sagir) {
			satirlar.add(Component.empty().append(SIMGE[SAGIR]).append(" " + Dil.t("Kimseyi duymuyorsun")));
			renkler.add(0xFFFCA5A5);
		} else if (a.mikKapali) {
			satirlar.add(Component.empty().append(SIMGE[KAPALI]).append(" " + Dil.t("Mikrofon kapalı")));
			renkler.add(0xFFFCA5A5);
		} else if (oyunda && (gidiyor() || (konusuyor && !hata.isEmpty()))) {
			boolean sorun = !hata.isEmpty() && oyunda;
			satirlar.add(Component.empty().append(SIMGE[MIK]).append(" " + (sorun ? hata : Dil.t("Konuşuyorsun"))));
			renkler.add(sorun ? 0xFFFBBF24 : 0xFFF87171);
		}
		for (int i = 0; i < satirlar.size(); i++) {
			Component s = satirlar.get(i);
			int yy = y - (satirlar.size() - 1 - i) * 12;
			g.fill(x - 2, yy - 2, x + font.width(s) + 3, yy + 10, 0x88000000);
			g.text(font, s, x, yy, renkler.get(i), false);
		}
	}
}
