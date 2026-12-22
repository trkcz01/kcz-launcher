package com.kcz.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.vertex.PoseStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.joml.Quaternionf;

/**
 * Danslar ve el hareketleri: N basılı tutulunca çark açılır (CarkEkrani), seçilen hareketi karakter yapar.
 * Sadece çizimdir, oynanan sunucuya bir şey gitmez. KCZ kullanan yakındakiler de görür: hareketin adı launcher
 * üzerinden KCZ sunucusuna gider, onların launcher'ı config/kcz-hareket.json'a yazar.
 * Yürüyünce, zıplayınca, eğilince ya da vurunca biter. Danslar dünya saatine göre oynar: yan yana olanlar aynı adımı atar.
 */
public final class Danslar {
	private Danslar() {
	}

	/** sure: en çok kaç saniye; dans: dünya saatine uyar (tekrarı 120 saniyeyi tam böler) */
	public record Tur(String id, String ad, String simge, int sure, boolean dans) {
	}

	/** Çarktaki sıra (CarkEkrani 8 dilim) */
	public static final List<Tur> LISTE = List.of(
			new Tur("selam", "El salla", "minecraft:feather", 4, false),
			new Tur("dans", "Disko", "minecraft:jukebox", 60, true),
			new Tur("halay", "Halay", "minecraft:red_wool", 60, true),
			new Tur("zeybek", "Zeybek", "minecraft:golden_sword", 60, true),
			new Tur("otur", "Otur", "minecraft:oak_stairs", 60, false),
			new Tur("robot", "Robot", "minecraft:piston", 60, true),
			new Tur("alkis", "Alkışla", "minecraft:totem_of_undying", 5, false),
			new Tur("asker", "Asker selamı", "minecraft:shield", 4, false));

	private static final float GECIS_SN = 0.3f;

	private static final class Oynayan {
		Tur tur, onceki;
		long bas, bitis;
		/** Animasyonun bas anındaki saati (saniye) */
		float faz, oncekiFaz;
		double x, y, z;
	}

	private static final Map<Integer, Oynayan> oynayanlar = new ConcurrentHashMap<>();
	/** Başkalarının oynatılmış son hareketi (ad -> no): aynısı iki kez başlamaz */
	private static final Map<String, Long> gorulen = new HashMap<>();
	private static boolean kamera = false;
	private static long sonBaslatma = 0, sonDegisme = 0;
	private static int sayac = 0;

	private static Tur bul(String id) {
		for (Tur t : LISTE) if (t.id().equals(id)) return t;
		return null;
	}

	private static float sn(long bas) {
		return (System.nanoTime() - bas) / 1.0e9f;
	}

	private static float yumusak(float x) {
		float k = Math.max(0f, Math.min(1f, x));
		return k * k * (3 - 2 * k);
	}

	private static boolean uygun(Player o) {
		return o.isAlive() && o.getPose() == net.minecraft.world.entity.Pose.STANDING && !o.isPassenger() && !o.isSleeping();
	}

	/* ---------- Başlatma ve bitirme ---------- */

	private static boolean basla(Minecraft mc, Player o, Tur t) {
		if (t == null || !uygun(o)) return false;
		Oynayan e = oynayanlar.get(o.getId()), y = new Oynayan();
		y.tur = t;
		y.bas = System.nanoTime();
		y.faz = t.dans() ? (mc.level.getGameTime() % 2400) / 20f : 0f;
		if (e != null && e.bitis == 0) {
			y.onceki = e.tur;
			y.oncekiFaz = e.faz + sn(e.bas);
		}
		y.x = o.getX();
		y.y = o.getY();
		y.z = o.getZ();
		oynayanlar.put(o.getId(), y);
		return true;
	}

	private static void bitir(Oynayan e) {
		if (e != null && e.bitis == 0) e.bitis = System.nanoTime();
	}

	/** Çarktan seçildi */
	public static void benim(Minecraft mc, String id) {
		long simdi = System.currentTimeMillis();
		if (mc.player == null || mc.level == null || simdi - sonBaslatma < 600) return;
		if (!basla(mc, mc.player, bul(id))) return;
		sonBaslatma = simdi;
		// Kendini göresin diye kamera öne geçer, bitince eski hâline döner
		if (mc.options.getCameraType() == CameraType.FIRST_PERSON) {
			mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			kamera = true;
		}
		gonder(mc, id);
	}

	private static void kameraGeri(Minecraft mc) {
		if (kamera && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(CameraType.FIRST_PERSON);
		kamera = false;
	}

	/** Launcher'a: bu hareketi yapıyorum (boş: bitti). Launcher kapalıysa sadece kendi ekranında görünür. */
	private static void gonder(Minecraft mc, String id) {
		if (mc.getConnection() == null || !Arkadaslar.bagli() || KczOyunculari.tekBasina(mc)) return;
		JsonObject o = new JsonObject();
		o.addProperty("tur", "hareket");
		o.addProperty("hareket", id);
		Arkadaslar.istekBirak(mc, o);
	}

	/** Pet hareketi: KCZ kullanan yakındakiler de görsün */
	static void petGonder(Minecraft mc, String id) {
		gonder(mc, id);
	}

	public static void tick(Minecraft mc) {
		while (KczClient.HAREKET.consumeClick()) {
			if (CarkEkrani.acikMi()) CarkEkrani.tusBasildi();
			else CarkEkrani.dansAc(mc);
		}
		if (mc.level == null || mc.player == null) {
			oynayanlar.clear();
			gorulen.clear();
			sonDegisme = 0;
			if (kamera) kameraGeri(mc);
			return;
		}
		if (++sayac % 10 == 0) oku(mc);
		for (var g : oynayanlar.entrySet()) {
			Oynayan e = g.getValue();
			Entity v = mc.level.getEntity(g.getKey());
			boolean ben = v == mc.player;
			if (!(v instanceof Player o)) {
				oynayanlar.remove(g.getKey());
				continue;
			}
			if (e.bitis == 0) {
				double dx = o.getX() - e.x, dy = o.getY() - e.y, dz = o.getZ() - e.z;
				boolean dur = !uygun(o) || dx * dx + dz * dz > 0.12 || Math.abs(dy) > 0.4 || sn(e.bas) > e.tur.sure();
				if (ben) dur |= mc.options.keyJump.isDown() || mc.options.keyShift.isDown() || (mc.options.keyAttack.isDown() && !CarkEkrani.acikMi() && sn(e.bas) > 0.4f);
				if (dur) {
					bitir(e);
					if (ben) {
						kameraGeri(mc);
						gonder(mc, "");
					}
				}
			} else if (sn(e.bitis) > GECIS_SN) oynayanlar.remove(g.getKey());
		}
	}

	/** Launcher'ın yazdığı liste: yakındaki KCZ oyuncularının süren hareketleri */
	private static void oku(Minecraft mc) {
		Path p = FabricLoader.getInstance().getConfigDir().resolve("kcz-hareket.json");
		try {
			if (!Files.exists(p)) return;
			long d = Files.getLastModifiedTime(p).toMillis();
			// Launcher kapandıysa eski dosyadan hareket başlatma
			if (d == sonDegisme || System.currentTimeMillis() - d > 30_000) return;
			sonDegisme = d;
			Map<String, AbstractClientPlayer> oyuncular = new HashMap<>();
			for (AbstractClientPlayer o : mc.level.players()) if (o != mc.player) oyuncular.put(Uyum.profilAdi(o.getGameProfile()), o);
			Set<String> suren = new HashSet<>();
			for (JsonElement x : JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonArray()) {
				JsonObject o = x.getAsJsonObject();
				String ad = o.get("ad").getAsString();
				long no = o.get("no").getAsLong();
				suren.add(ad);
				AbstractClientPlayer kim = oyuncular.get(ad);
				if (kim == null || Long.valueOf(no).equals(gorulen.get(ad))) continue;
				String h = o.get("hareket").getAsString();
				if (h.startsWith("pet") ? Petler.disaridan(kim.getId(), h) : basla(mc, kim, bul(h))) gorulen.put(ad, no);
			}
			for (var o : oyuncular.entrySet()) if (!suren.contains(o.getKey())) bitir(oynayanlar.get(o.getValue().getId()));
			gorulen.keySet().retainAll(suren);
		} catch (Exception e) {
			KczClient.LOG.warn("Hareketler okunamadı: {}", e.toString());
		}
	}

	/* ---------- Çizim (PozMixin, PozGovdeMixin, BasTakipMixin) ---------- */

	public static boolean var(int id) {
		return !oynayanlar.isEmpty() && oynayanlar.containsKey(id);
	}

	private static final float PI = (float) Math.PI;
	private static final float[][] VAN = new float[6][3], A = new float[6][3], B = new float[6][3];
	private static final float[] EK_A = new float[3], EK_B = new float[3];

	/** Önceki (yoksa oyunun kendi duruşu) ve şimdiki hareketi hesaplar; {geçiş, ağırlık} */
	private static float[] hesapla(Oynayan e) {
		for (int i = 0; i < 6; i++) {
			System.arraycopy(VAN[i], 0, A[i], 0, 3);
			System.arraycopy(VAN[i], 0, B[i], 0, 3);
		}
		float t = sn(e.bas);
		EK_A[0] = EK_A[1] = EK_A[2] = 0f;
		if (e.onceki != null && t < GECIS_SN) hedef(e.onceki.id(), e.oncekiFaz + t, A, EK_A);
		hedef(e.tur.id(), e.faz + t, B, EK_B);
		return new float[] { yumusak(t / GECIS_SN), e.bitis == 0 ? 1f : 1f - yumusak(sn(e.bitis) / GECIS_SN) };
	}

	public static void uygula(int id, ModelPart bas, ModelPart govde, ModelPart sagKol, ModelPart solKol, ModelPart sagBacak, ModelPart solBacak) {
		Oynayan e = oynayanlar.get(id);
		if (e == null) return;
		ModelPart[] m = { bas, govde, sagKol, solKol, sagBacak, solBacak };
		for (int i = 0; i < 6; i++) {
			VAN[i][0] = m[i].xRot;
			VAN[i][1] = m[i].yRot;
			VAN[i][2] = m[i].zRot;
		}
		float[] g = hesapla(e);
		for (int i = 0; i < 6; i++) {
			m[i].xRot = karistir(VAN[i][0], A[i][0], B[i][0], g);
			m[i].yRot = karistir(VAN[i][1], A[i][1], B[i][1], g);
			m[i].zRot = karistir(VAN[i][2], A[i][2], B[i][2], g);
		}
	}

	private static float karistir(float v, float a, float b, float[] g) {
		return v + (a + (b - a) * g[0] - v) * g[1];
	}

	public static void govde(int id, PoseStack ps) {
		Oynayan e = oynayanlar.get(id);
		if (e == null) return;
		float[] g = hesapla(e);
		float dy = karistir(0f, EK_A[0], EK_B[0], g), don = karistir(0f, EK_A[1], EK_B[1], g);
		if (dy != 0f) ps.translate(0.0, dy, 0.0);
		if (don != 0f) ps.rotateAround(new Quaternionf().rotationY((float) Math.toRadians(don)), 0f, 0f, 0f);
	}

	/** Robot: yarım saniyede bir keskin hareketle sıradaki duruşa geçer */
	private static float adimli(float t, float... d) {
		float b = t / 0.5f;
		int i = (int) Math.floor(b);
		float once = d[Math.floorMod(i - 1, d.length)], simdi = d[Math.floorMod(i, d.length)];
		return once + (simdi - once) * yumusak((b - i) * 4f);
	}

	/** Açılar Poz'daki gibi: 0 kafa, 1 gövde, 2 sağ kol, 3 sol kol, 4 sağ bacak, 5 sol bacak; ek: {alçalma (blok), dönüş (derece)} */
	private static void hedef(String id, float t, float[][] p, float[] ek) {
		ek[0] = ek[1] = ek[2] = 0f;
		switch (id) {
			case "alkis" -> {
				// Kollar önde, eller saniyede iki buçuk kez birleşir
				float a = 0.5f - 0.5f * (float) Math.cos(t * 2 * PI * 2.5f);
				kol(p[2], -1.25f, -0.62f + 0.4f * a, 0f);
				kol(p[3], -1.25f, 0.62f - 0.4f * a, 0f);
				p[0][0] -= 0.05f;
			}
			case "asker" -> {
				// Sağ el şakakta, dimdik durur
				kol(p[2], -2.42f, -0.12f, 0.1f);
				kol(p[3], 0f, 0f, -0.03f);
				kol(p[4], 0f, 0f, 0f);
				kol(p[5], 0f, 0f, 0f);
			}
			case "halay" -> {
				// Kollar iki yana açık (omuz omuza), sağ el mendil sallar; iki vuruşta bir ayak öne
				float v = t / 0.5f, tur = v % 4f;
				float omuz = 0.1f * (float) Math.sin(v * 2 * PI);
				float sag = tur < 1f ? (float) Math.sin(tur * PI) : 0f, sol = tur >= 2f && tur < 3f ? (float) Math.sin((tur - 2f) * PI) : 0f;
				kol(p[2], 0f, 0f, 1.5f + omuz + 0.35f * Math.abs((float) Math.sin(v * PI / 2)));
				kol(p[3], 0f, 0f, -1.5f + omuz);
				kol(p[4], -0.75f * sag, 0f, 0.04f);
				kol(p[5], -0.75f * sol, 0f, -0.04f);
				ek[0] = 0.07f * Math.abs((float) Math.sin(v * PI));
				ek[1] = 9f * (float) Math.sin(v * PI / 2);
				p[0][2] = 0.08f * (float) Math.sin(v * PI / 2);
			}
			case "zeybek" -> {
				// Kollar kartal kanadı gibi yukarı açık, ağır ağır süzülür; sonra diz kırar
				float d = t % 8f, s = (float) Math.sin(t * 2 * PI / 8f);
				float diz = d < 4f ? 0f : d < 5f ? yumusak(d - 4f) : d < 6.8f ? 1f : 1f - yumusak((d - 6.8f) / 1.2f);
				kol(p[2], -0.15f, 0f, 2.05f + 0.16f * s);
				kol(p[3], -0.15f, 0f, -2.05f + 0.16f * s);
				float adim = d < 4f ? 0.35f * (float) Math.sin(d * PI / 2) : 0f, aci = 0.95f * diz;
				kol(p[4], adim + aci, 0f, 0.05f);
				kol(p[5], -adim - aci, 0f, -0.05f);
				// Bacak boyu 0,7 blok: diz kırınca ayaklar yerde kalsın
				ek[0] = -0.7f * (1f - (float) Math.cos(Math.abs(adim) + aci));
				ek[1] = 32f * s;
				p[0][2] = -0.1f * s;
			}
			case "robot" -> {
				kol(p[2], adimli(t, -1.57f, -1.57f, 0f, 0f), 0f, adimli(t, 0f, 0f, 1.57f, 0f));
				kol(p[3], adimli(t, 0f, 0f, -1.57f, -1.57f), 0f, adimli(t, -1.57f, 0f, 0f, 0f));
				p[0][0] = 0f;
				p[0][1] = adimli(t, 0.6f, 0f, -0.6f, 0f);
				p[0][2] = 0f;
				float b = adimli(t, 0.28f, 0f, -0.28f, 0f);
				kol(p[4], b, 0f, 0f);
				kol(p[5], -b, 0f, 0f);
				ek[1] = adimli(t, 18f, 0f, -18f, 0f);
			}
			default -> Poz.hedef(id, t, p, ek);
		}
	}

	private static void kol(float[] p, float x, float y, float z) {
		p[0] = x;
		p[1] = y;
		p[2] = z;
	}
}
