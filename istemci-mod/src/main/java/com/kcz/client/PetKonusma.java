package com.kcz.client;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Petler ara sıra konuşur ve hayvan sesi çıkarır (sadece bu bilgisayarda; sunucuya bir şey gitmez).
 * Kendi petin duruma göre konuşur (AFK, geri dönüş, can azalınca, ölünce, gece, yağmur, su, uzun oyun, seviye,
 * yanına oyuncu gelince); başkalarının petleri ara sıra kendi kendine konuşur. Cümleler pet/konusma.json'da,
 * sesler sounds/pet/<dil>/<id>.ogg (launcher dilinde). Aynı cümle üst üste gelmez (her konu bir torba).
 */
public final class PetKonusma {
	private PetKonusma() {
	}

	private static final Random R = new Random();
	private static Map<String, Map<String, String>> yazi;
	private static Map<String, List<String>> kategori;
	private static Map<String, String> kisilik;
	/** Konu torbaları: hepsi bir kez söylenmeden aynısı tekrar gelmez */
	private static final Map<String, ArrayDeque<String>> torba = new HashMap<>();
	private static final Map<String, String> sonSoylenen = new HashMap<>();

	private record Balon(String yazi, long bas, long bitis, boolean kendi) {
	}

	private static final Map<Integer, Balon> balonlar = new HashMap<>();
	/** Her pet (sahibinin numarası) en son ne zaman konuştu / ses çıkardı (ms) */
	private static final Map<Integer, Long> sonKonusma = new HashMap<>(), sonSes = new HashMap<>(), sonrakiSohbet = new HashMap<>();
	/** Yanına gelen oyuncular: ad -> en son ne zaman tepki verildi (ms) */
	private static final Map<String, Long> gorulen = new HashMap<>();

	// Kendi durumumuz
	private static double sonX, sonY, sonZ;
	private static float sonYaw, sonPitch;
	private static int durgun, afkSonraki;
	private static boolean afk, olu, gece, yagmur, suda, canAz;
	private static long oturumBas, sonUzun, sonSu;
	private static int sonSeviye = -1;
	private static Object dunya;

	/* ---------- Cümleler ---------- */
	private static boolean yukle() {
		if (yazi != null) return !yazi.isEmpty();
		yazi = new HashMap<>();
		kategori = new HashMap<>();
		kisilik = new HashMap<>();
		try (InputStream in = PetKonusma.class.getResourceAsStream("/assets/kcz-client/pet/konusma.json")) {
			if (in == null) return false;
			JsonObject o = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("yazi").entrySet()) {
				Map<String, String> m = new HashMap<>();
				for (Map.Entry<String, JsonElement> d : e.getValue().getAsJsonObject().entrySet()) m.put(d.getKey(), d.getValue().getAsString());
				yazi.put(e.getKey(), m);
			}
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("kategori").entrySet()) {
				List<String> l = new ArrayList<>();
				for (JsonElement x : e.getValue().getAsJsonArray()) l.add(x.getAsString());
				kategori.put(e.getKey(), l);
			}
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("kisilik").entrySet()) kisilik.put(e.getKey(), e.getValue().getAsString());
		} catch (Exception e) {
			KczClient.LOG.warn("Pet konuşmaları okunamadı: {}", e.toString());
		}
		return !yazi.isEmpty();
	}

	/** Konudan sıradaki cümle: torba boşalınca karıştırılıp yeniden dolar, son söylenen başa gelmez */
	private static String sec(String konu) {
		List<String> l = kategori.get(konu);
		if (l == null || l.isEmpty()) return null;
		ArrayDeque<String> t = torba.computeIfAbsent(konu, k -> new ArrayDeque<>());
		if (t.isEmpty()) {
			List<String> k = new ArrayList<>(l);
			Collections.shuffle(k, R);
			if (k.size() > 1 && k.get(0).equals(sonSoylenen.get(konu))) Collections.swap(k, 0, k.size() - 1);
			t.addAll(k);
		}
		String s = t.poll();
		sonSoylenen.put(konu, s);
		return s;
	}

	/** Petin kendi karakter cümleleri (kedi, köpek, robot…): kisilik.json'daki tür + 1, 2 */
	private static String karakter(String pet) {
		String tur = kisilik.get(pet);
		if (tur == null) return null;
		List<String> l = new ArrayList<>();
		for (String id : yazi.keySet()) if (id.startsWith(tur) && id.substring(tur.length()).matches("\\d+")) l.add(id);
		if (l.isEmpty()) return null;
		kategori.putIfAbsent("~" + tur, l);
		return sec("~" + tur);
	}

	/* ---------- Konuşma ---------- */
	private static void soyle(AbstractClientPlayer o, String pet, String id, boolean kendi) {
		if (id == null) return;
		Map<String, String> m = yazi.get(id);
		if (m == null) return;
		String dil = Ayar.get().dil;
		String y = m.getOrDefault(dil, m.get("tr"));
		if (y == null) return;
		long simdi = System.currentTimeMillis();
		balonlar.put(o.getId(), new Balon(y, simdi, simdi + Math.max(3200, y.length() * 85L), kendi));
		sonKonusma.put(o.getId(), simdi);
		if ("sesli".equals(Ayar.get().petKonus)) {
			double[] p = Petler.balonYeri.get(o.getId());
			double x = p != null ? p[0] : o.getX(), yy = p != null ? p[1] : o.getY() + 1, z = p != null ? p[2] : o.getZ();
			String sesDili = m.containsKey(dil) && !"tr".equals(dil) ? dil : "tr";
			Uyum.sesCal("kcz-client:pet." + sesDili + "." + id, x, yy, z, kendi ? 1f : 0.7f, perde(pet));
		}
	}

	/** Ses tonu: her tür biraz farklı (aynı ses kayıtlarından) */
	private static float perde(String pet) {
		String tur = kisilik.getOrDefault(pet, "");
		return switch (tur) {
			case "kedi", "tavsan", "sincap" -> 1.12f;
			case "kus", "nazar" -> 1.18f;
			case "kahraman", "mini" -> 0.9f;
			case "ejder", "panda", "tosba" -> 0.88f;
			case "robot" -> 0.97f;
			default -> 1.04f;
		};
	}

	/** Hayvan sesleri (oyunun kendi sesleri); kahramanlarda yok */
	private static String hayvanSesi(String pet) {
		return switch (pet) {
			case "pamuk" -> "minecraft:entity.cat.ambient|minecraft:entity.cat.purreow";
			case "karabas" -> "minecraft:entity.wolf.ambient|minecraft:entity.wolf.pant";
			case "tavsan", "sincap" -> "minecraft:entity.rabbit.ambient";
			case "marti", "muhabbet", "papagan", "baykus", "penguen" -> "minecraft:entity.parrot.ambient";
			case "panda" -> "minecraft:entity.panda.ambient";
			case "tilkicik" -> "minecraft:entity.fox.ambient";
			case "kaplumbaga" -> "minecraft:entity.turtle.ambient_land";
			case "komur", "kor2" -> "minecraft:entity.blaze.ambient";
			case "tik", "celik" -> "minecraft:block.note_block.bit";
			case "boncuk" -> "minecraft:block.amethyst_block.chime";
			default -> null;
		};
	}

	private static float hayvanPerdesi(String pet) {
		return switch (pet) {
			case "marti" -> 0.8f;
			case "muhabbet" -> 1.5f;
			case "baykus" -> 0.6f;
			case "penguen" -> 0.75f;
			case "sincap" -> 1.5f;
			case "komur", "kor2" -> 1.7f;
			case "tik", "celik" -> 1.6f;
			default -> 0.95f + R.nextFloat() * 0.15f;
		};
	}

	/* ---------- Her tick ---------- */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.isPaused()) return;
		if (!yukle()) return;
		if (dunya != mc.level) {
			dunya = mc.level;
			balonlar.clear();
			durgun = 0;
			afk = false;
			gece = yagmur = suda = canAz = false;
			olu = mc.player.isDeadOrDying();
			if (oturumBas == 0) oturumBas = System.currentTimeMillis();
		}
		long simdi = System.currentTimeMillis();
		balonlar.values().removeIf(b -> simdi > b.bitis());
		boolean konus = !"kapali".equals(Ayar.get().petKonus), ses = Ayar.get().petSes;
		for (AbstractClientPlayer o : Petler.yakindakiler()) {
			Dolap d = Petler.dolapAl(o);
			if (d == null || d.pet() == null || d.pet().isEmpty()) continue;
			boolean kendi = o == mc.player;
			if (konus) {
				if (kendi) kendiDurumu(mc, o, d, simdi);
				else digerPet(mc, o, d, simdi);
			}
			// Hayvan sesi: 30-80 saniyede bir, konuşurken değil
			if (ses && !balonlar.containsKey(o.getId())) {
				long son = sonSes.computeIfAbsent(o.getId(), k -> simdi - R.nextInt(20000));
				if (simdi - son > 30000 + (o.getId() * 7919L & 0xFFFF) % 50000) {
					sonSes.put(o.getId(), simdi);
					String s = hayvanSesi(d.pet());
					double[] p = Petler.balonYeri.get(o.getId());
					if (s != null && p != null) Uyum.sesCal(s, p[0], p[1], p[2], kendi ? 0.35f : 0.2f, hayvanPerdesi(d.pet()));
				}
			}
		}
	}

	private static boolean bekliyor(int kim, long simdi, long bosluk) {
		Long s = sonKonusma.get(kim);
		return s != null && simdi - s < bosluk;
	}

	private static void kendiDurumu(Minecraft mc, AbstractClientPlayer o, Dolap d, long simdi) {
		Player p = mc.player;
		String pet = d.pet();
		int kim = o.getId();
		// Önemli anlar (ölüm, seviye, korku) kısa aralıkla bile söylenir; diğerleri en az 25 saniye arayla
		boolean olum = p.isDeadOrDying();
		if (olum && !olu) { olu = true; soyle(o, pet, sec("olum"), true); return; }
		if (!olum) olu = false;
		if (sonSeviye >= 0 && d.seviye() > sonSeviye) { sonSeviye = d.seviye(); soyle(o, pet, sec("seviye"), true); return; }
		sonSeviye = d.seviye();

		// AFK: 60 saniye hiç kıpırdamayınca
		boolean kipirdi = Math.abs(p.getX() - sonX) + Math.abs(p.getY() - sonY) + Math.abs(p.getZ() - sonZ) > 0.01
				|| Math.abs(p.getYRot() - sonYaw) + Math.abs(p.getXRot() - sonPitch) > 0.5f;
		sonX = p.getX(); sonY = p.getY(); sonZ = p.getZ(); sonYaw = p.getYRot(); sonPitch = p.getXRot();
		durgun = kipirdi ? 0 : durgun + 1;
		if (!afk && durgun > 1200) { afk = true; afkSonraki = 900 + R.nextInt(1500); soyle(o, pet, sec("afk"), true); return; }
		if (afk) {
			if (kipirdi) { afk = false; soyle(o, pet, sec("don"), true); return; }
			if (--afkSonraki <= 0) { afkSonraki = 900 + R.nextInt(1500); soyle(o, pet, R.nextInt(4) == 0 ? karakter(pet) : sec("afk"), true); }
			return;
		}

		// Yanına oyuncu geldi: zırhına göre şaşırır, dalga geçer, korkar ya da kabadayılık yapar
		if (!bekliyor(kim, simdi, 8000)) for (Player q : mc.level.players()) {
			if (q == p || q.isSpectator() || q.isInvisible() || q.distanceToSqr(p) > 36) continue;
			String ad = Uyum.profilAdi(q.getGameProfile());
			Long g = gorulen.get(ad);
			gorulen.put(ad, simdi);
			if (g != null && simdi - g < 300000) continue; // aynı kişiye 5 dakikada bir
			int netherite = 0, elmas = 0, zirh = 0;
			for (EquipmentSlot s : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
				ItemStack e = q.getItemBySlot(s);
				if (e.isEmpty()) continue;
				zirh++;
				String n = e.getItem().getDescriptionId();
				if (n.contains("netherite")) netherite++;
				else if (n.contains("diamond")) elmas++;
			}
			if (netherite >= 2) { Petler.titret(kim, 50); soyle(o, pet, sec("korku"), true); }
			else if (elmas >= 2) soyle(o, pet, sec("kabadayi"), true);
			else if (zirh == 0) soyle(o, pet, sec("setsiz"), true);
			else if (R.nextInt(2) == 0) soyle(o, pet, sec("oyuncu"), true);
			return;
		}
		if (bekliyor(kim, simdi, 25000)) return;

		float can = p.getHealth() / Math.max(1f, p.getMaxHealth());
		if (can < 0.3f && !canAz) { canAz = true; soyle(o, pet, sec("can"), true); return; }
		if (can > 0.5f) canAz = false;
		// Gökyüzü kararınca gece (fırtına da karartır, onu sayma); 26.x'te gün saati yok, karanlık her sürümde var
		boolean geceMi = mc.level.getSkyDarken() >= 8 && !mc.level.isThundering();
		if (geceMi && !gece) { gece = true; if (R.nextInt(2) == 0) { soyle(o, pet, sec("gece"), true); return; } }
		if (!geceMi) gece = false;
		boolean yagiyor = mc.level.isRaining() && mc.level.canSeeSky(p.blockPosition());
		if (yagiyor && !yagmur) { yagmur = true; soyle(o, pet, sec("yagmur"), true); return; }
		if (!mc.level.isRaining()) yagmur = false;
		boolean sudaMi = p.isInWater();
		if (sudaMi && !suda && simdi - sonSu > 180000) { suda = true; sonSu = simdi; soyle(o, pet, sec("su"), true); return; }
		if (!sudaMi) suda = false;
		if (simdi - oturumBas > 7200000 && simdi - sonUzun > 7200000) { sonUzun = simdi; soyle(o, pet, sec("uzun"), true); return; }

		// Ara sıra kendiliğinden: 3-6 dakikada bir
		long sonraki = sonrakiSohbet.computeIfAbsent(kim, k -> simdi + 120000 + R.nextInt(120000));
		if (simdi > sonraki) {
			sonrakiSohbet.put(kim, simdi + 180000 + R.nextInt(180000));
			String k = R.nextInt(5) < 3 ? karakter(pet) : null;
			soyle(o, pet, k != null ? k : sec("genel"), true);
		}
	}

	/** Başkalarının petleri: yakındaysa ara sıra konuşur; sahibi AFK'ysa sıkıldığını söyler */
	private static void digerPet(Minecraft mc, AbstractClientPlayer o, Dolap d, long simdi) {
		if (o.distanceToSqr(mc.player) > 144 || bekliyor(o.getId(), simdi, 60000)) return;
		// Kalabalıkta ekran balonla dolmasın: aynı anda en çok 2 yabancı pet konuşur
		if (balonlar.values().stream().filter(b -> !b.kendi()).count() >= 2) return;
		long sonraki = sonrakiSohbet.computeIfAbsent(o.getId(), k -> simdi + 30000 + R.nextInt(150000));
		if (simdi < sonraki) return;
		sonrakiSohbet.put(o.getId(), simdi + 240000 + R.nextInt(240000));
		String id = Petler.durgun(o.getId()) > 1200 ? sec("afk") : R.nextInt(5) < 3 ? karakter(d.pet()) : sec("genel");
		soyle(o, d.pet(), id != null ? id : sec("genel"), false);
	}

	/* ---------- Balon çizimi (HUD): petin başının üstüne izdüşüm ---------- */
	public static void ciz(Ciz g) {
		Minecraft mc = Minecraft.getInstance();
		if (balonlar.isEmpty() || mc.player == null || EscKamera.disarida()) return;
		long simdi = System.currentTimeMillis();
		double[] k = Petler.kamera;
		boolean ayna = mc.options.getCameraType().isMirrored();
		double yaw = Math.toRadians(mc.player.getYRot() + (ayna ? 180 : 0)), pitch = Math.toRadians(ayna ? -mc.player.getXRot() : mc.player.getXRot());
		// Kameranın bakış, sağ ve yukarı yönleri (Minecraft: yaw 0 = güney, +z)
		double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
		double ux = -fy * rz, uy = rz * fx - rx * fz, uz = fy * rx;
		double tan = Math.tan(Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110)) / 2);
		int gw = g.guiWidth(), gh = g.guiHeight();
		double oran = (double) gw / Math.max(1, gh);
		int altSira = 0;
		for (Map.Entry<Integer, Balon> e : balonlar.entrySet()) {
			Balon b = e.getValue();
			float a = Mth.clamp(Math.min(simdi - b.bas(), b.bitis() - simdi) / 250f, 0f, 1f);
			if (a <= 0.02f) continue;
			double[] p = Petler.balonYeri.get(e.getKey());
			int sx = -1, sy = -1;
			org.joml.Matrix4f m = Petler.gorus;
			if (p != null && m != null) {
				org.joml.Vector4f v = m.transform(new org.joml.Vector4f((float) (p[0] - k[0]), (float) (p[1] - k[1]), (float) (p[2] - k[2]), 1f));
				if (v.w > 0.3f && v.w < 24f) {
					float nx = v.x / v.w, ny = v.y / v.w;
					if (Math.abs(nx) < 1.05f && Math.abs(ny) < 1.05f) { sx = (int) ((nx + 1) / 2 * gw); sy = (int) ((1 - ny) / 2 * gh); }
				}
			} else if (p != null) {
				double dx = p[0] - k[0], dy = p[1] - k[1], dz = p[2] - k[2];
				double z = dx * fx + dy * fy + dz * fz;
				if (z > 0.3 && z < 24) {
					double x = dx * rx + dz * rz, y = dx * ux + dy * uy + dz * uz;
					double nx = x / (z * tan * oran), ny = y / (z * tan);
					if (Math.abs(nx) < 1.05 && Math.abs(ny) < 1.05) { sx = (int) ((nx + 1) / 2 * gw); sy = (int) ((1 - ny) / 2 * gh); }
				}
			}
			// Kendi petin görünmüyorsa (arkanda, omzunda) balon ekranın altında, sıcak çubuğun üstünde
			String yazi = b.yazi();
			if (sx < 0) {
				if (!b.kendi()) continue;
				sx = gw / 2;
				sy = gh - 62 - altSira * 22;
				altSira++;
			}
			balon(g, mc, yazi, sx, sy, a);
		}
	}

	private static void balon(Ciz g, Minecraft mc, String yazi, int x, int y, float a) {
		List<FormattedCharSequence> satirlar = mc.font.split(Component.literal(yazi), 150);
		int en = 0;
		for (FormattedCharSequence s : satirlar) en = Math.max(en, mc.font.width(s));
		int w = en + 10, h = satirlar.size() * 10 + 6;
		int x0 = Mth.clamp(x - w / 2, 2, g.guiWidth() - w - 2), y0 = Math.max(2, y - h - 5);
		int al = (int) (a * 235) << 24, kenar = (int) (a * 255) << 24;
		int zemin = al | 0xFFFFFF, cizgi = kenar | 0x2A2A30;
		// Köşeleri yuvarlak beyaz kutu, ince koyu kenar, aşağıda küçük kuyruk
		g.fill(x0 + 1, y0 - 1, x0 + w - 1, y0, cizgi);
		g.fill(x0 + 1, y0 + h, x0 + w - 1, y0 + h + 1, cizgi);
		g.fill(x0 - 1, y0 + 1, x0, y0 + h - 1, cizgi);
		g.fill(x0 + w, y0 + 1, x0 + w + 1, y0 + h - 1, cizgi);
		g.fill(x0, y0, x0 + w, y0 + h, zemin);
		int kx = Mth.clamp(x, x0 + 6, x0 + w - 6);
		for (int i = 0; i < 4; i++) g.fill(kx - 3 + i, y0 + h + i, kx + 3 - i, y0 + h + i + 1, i == 3 ? cizgi : zemin);
		int ty = y0 + 4;
		for (FormattedCharSequence s : satirlar) {
			g.text(mc.font, s, x0 + 5 + (en - mc.font.width(s)) / 2, ty, kenar | 0x1A1A1F, false);
			ty += 10;
		}
	}

	/** Oyun testi için: yakındaki bütün petler hemen bu konudan bir cümle söyler */
	static void testSoyle(String konu) {
		Minecraft mc = Minecraft.getInstance();
		if (!yukle() || mc.player == null) return;
		for (AbstractClientPlayer o : Petler.yakindakiler()) {
			Dolap d = Petler.dolapAl(o);
			if (d == null) continue;
			if ("korku".equals(konu)) Petler.titret(o.getId(), 60);
			soyle(o, d.pet(), "karakter".equals(konu) ? karakter(d.pet()) : sec(konu), o == mc.player);
		}
	}
}
