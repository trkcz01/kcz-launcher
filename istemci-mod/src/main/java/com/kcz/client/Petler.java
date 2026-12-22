package com.kcz.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;

import com.kcz.client.surum.PetCizici;
import com.kcz.client.surum.Uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Launcher'da takılan petin oyundaki hâli: sahibini takip eder ya da omzunda oturur. Sadece görüntüdür, sunucuya
 * hiçbir şey gitmez; KCZ kullanan oyuncular birbirinin petini görür. Görünmez olan oyuncunun peti de çizilmez.
 */
public final class Petler {
	private Petler() {
	}

	/** Bir karede çizilecek pet. kemik: kameraya göre yerler */
	public record Cizim(PetModel model, String renk, AbstractClientPlayer sahip, Matrix4f[] kemik, int isik) {
	}

	/** Petin üstündeki yazılar (adı, uyurken "z z z"): kameraya göre yer, alttan üste satırlar */
	public record Yazi(double x, double y, double z, List<String> satirlar, int isik) {
	}

	private static List<Yazi> yazilar = List.of();

	/** Son hazirla() çağrısının yazıları */
	public static List<Yazi> yazilar() {
		return yazilar;
	}

	/** Oyunda 1 skin pikseli kaç blok (oyuncu modeli 0.9375 küçültülür) */
	private static final float PIKSEL = 0.9375f / 16f;
	private static final int EN_COK = 24;

	/** Sahibini takip eden pet */
	private static final class Takip {
		String pet = "";
		double x, y, z, ox, oy, oz;
		float yon, oyon, otur, ootur;
		/** Dönüş hızı (derece/tick): ani dönmez, yumuşak döner. yuru: bacak salınımı 0 düz durur, 1 tam adım */
		float donus, yuru, oyuru;
		/** Adım döngüsü (uçanda kanat zamanı): gidilen yola göre ilerler, ayak yerde kaymaz */
		double adim, oadim, hiz;
		/** 0 yürüyüş, 1 koşu */
		float hizli, ohizli;
		int durma;
		Object dunya;
		/** Gideceği yer: sahibinin peşi (takip) ya da sahibi AFK'yken etrafta gezinti (gezer) */
		double hedefX, hedefZ;
		boolean hedefVar, gezer;
		/** Sahibi kaç tick'tir yerinde; bir sonraki gezintiye kalan; durunca kaç tick sonra oturur */
		int sahipDurgun, bekle, oturEsik = 300, takildi;
		/** 0 karada, 1 yüzüyor (yumuşak geçiş) */
		float yuz, oyuz;
		/** Sahibi dururken yer değiştirmeye kalan (sağına, soluna, arkasına geçer); gezinti hızı */
		int yerDegis = 160;
		double gezHiz = 0.05;
		/** Peşinden gelirken önüne düşmesin diye seçilen yan/arka nokta (sahibine göre) */
		boolean kaymali;
		double kayX, kayZ;
	}

	private static final Map<Integer, Takip> takipler = new HashMap<>();

	/* ---------- Pet hareketleri: tuşa basınca (sadece kendi ekranında) ya da iki kez hızlı eğilince (KCZ kullanan herkes görür) ---------- */
	private static final class Oyun {
		/** 0 zıplar, 1 döner, 2 sevinir, 3 takla atar, 4 sahibine sarılır, 5 uyur */
		int tur, sure, gecen;
	}

	private static final int[] OYUN_SURE = { 30, 24, 44, 34, 80, 1200 };
	static final int UYU = 5, SARIL = 4;
	/** Başkalarına giden adları (KCZ Core'da hareket: sadece küçük harf) */
	private static final String[] OYUN_AD = { "petzipla", "petdon", "petsevin", "pettakla", "petsaril", "petuyu" };
	private static final String[] OYUN_YAZI = { "Zıpla", "Dön", "Sevin", "Takla", "Sarıl", "Uyu" };

	/** Başka bir KCZ oyuncusunun petinin hareketi (Danslar köprüsünden): tanınırsa true */
	static boolean disaridan(int kim, String ad) {
		for (int i = 0; i < OYUN_AD.length; i++) if (OYUN_AD[i].equals(ad)) {
			oyunlar.remove(kim);
			oynat(kim, i);
			return true;
		}
		return false;
	}
	private static final Map<Integer, Oyun> oyunlar = new HashMap<>();
	/** Son eğilmenin zamanı (tick) ve bir önceki tickte eğik miydi */
	private static final Map<Integer, long[]> egilmeler = new HashMap<>();
	private static int sira = 0, basili = 0;
	/** Kendi petim: "otur, bekle" dendi */
	private static boolean bekliyor = false;

	/** Testler için: süren hareketi bitirir */
	public static void oyunBitir(int kim) {
		oyunlar.remove(kim);
	}

	static void oynat(int kim, int tur) {
		if (oyunlar.containsKey(kim)) return;
		Oyun y = new Oyun();
		y.tur = tur;
		y.sure = OYUN_SURE[tur];
		oyunlar.put(kim, y);
	}

	/** Pet tuşu: kısa basış sıradaki hareket, basılı tutuş otur-bekle / gel */
	private static void tus(Minecraft mc) {
		boolean basiliMi = Uyum.ekran() == null && KczClient.PET.isDown();
		while (KczClient.PET.consumeClick()) {
			if (basili == 0) basili = 1; // aynı tick içinde basılıp bırakılmış olabilir
		}
		if (basili == 0) return;
		Dolap d = KczOyunculari.benimDolap();
		PetModel m = d == null ? null : PetModel.al(d.pet());
		if (m == null || Uyum.ekran() != null) {
			if (m == null && basili == 1 && Uyum.ekran() == null) Arkadaslar.bildir(mc, Dil.t("Petin yok"), Dil.t("Launcher'da Dolap > Petler'den bir pet tak"));
			basili = basiliMi ? 1000 : 0;
			return;
		}
		if (basiliMi) {
			if (++basili == 9 && !d.omuzda()) {
				bekliyor = !bekliyor;
				Arkadaslar.bildir(mc, Dil.t(bekliyor ? "Petin burada bekliyor" : "Petin geliyor"), Dil.t("{tus} basılı tut: bekle / gel").replace("{tus}", KczClient.PET.getTranslatedKeyMessage().getString()));
			}
			return;
		}
		if (basili < 9) {
			int kim = mc.player.getId();
			oyunlar.remove(kim); // uyurken basınca uyanır, sıradaki hareketi yapar
			oynat(kim, sira);
			Arkadaslar.bildir(mc, Dil.t("Pet") + ": " + Dil.t(OYUN_YAZI[sira]), Dil.t("{tus} basılı tut: bekle / gel").replace("{tus}", KczClient.PET.getTranslatedKeyMessage().getString()));
			Danslar.petGonder(mc, OYUN_AD[sira]);
			sira = (sira + 1) % OYUN_SURE.length;
		}
		basili = 0;
	}

	private static void oyunTick(Minecraft mc, List<AbstractClientPlayer> l) {
		Set<Integer> var = new HashSet<>();
		long simdi = mc.level.getGameTime();
		for (AbstractClientPlayer o : l) {
			int id = o.getId();
			var.add(id);
			long[] e = egilmeler.computeIfAbsent(id, k -> new long[] { -100, 0 });
			boolean egik = o.isCrouching();
			if (egik && e[1] == 0) {
				if (simdi - e[0] <= 8 && simdi >= e[0]) {
					oynat(id, 2);
					e[0] = -100;
				} else e[0] = simdi;
			}
			e[1] = egik ? 1 : 0;
			Oyun y = oyunlar.get(id);
			if (y == null) continue;
			if (++y.gecen >= y.sure) {
				oyunlar.remove(id);
				continue;
			}
			if ((y.tur == 2 && y.gecen % 9 == 2 || y.tur == SARIL && y.gecen > 24 && y.gecen % 12 == 4) && gorunur(mc, o)) {
				Dolap d = dolap(mc, o);
				Takip t = takipler.get(id);
				double aci = Math.toRadians(o.yBodyRot), x, yy, z;
				if (d != null && d.omuzda()) {
					x = o.getX() + Math.cos(aci) * 0.4;
					yy = o.getY() + 1.9;
					z = o.getZ() + Math.sin(aci) * 0.4;
				} else if (t != null) {
					x = t.x;
					yy = t.y + 0.7;
					z = t.z;
				} else continue;
				var r = mc.level.getRandom();
				mc.level.addParticle(ParticleTypes.HEART, x + (r.nextDouble() - 0.5) * 0.5, yy, z + (r.nextDouble() - 0.5) * 0.5, 0, 0.02, 0);
			}
		}
		oyunlar.keySet().retainAll(var);
		egilmeler.keySet().retainAll(var);
	}

	/** Harekete göre yükselme (blok), dönme ve yana sallanma (derece) */
	private static float[] oyunDurusu(int kim, float kt) {
		Oyun y = oyunlar.get(kim);
		if (y == null) return null;
		float t = Math.min(y.sure, y.gecen + kt), o = t / y.sure;
		return switch (y.tur) {
			case 0 -> new float[] { Math.abs(Mth.sin(o * Mth.PI * 2)) * 0.55f, 0, 0, 0 };
			case 1 -> new float[] { Mth.sin(o * Mth.PI) * 0.3f, 360 * o * o * (3 - 2 * o), 0, 0 };
			case 3 -> { float q = Mth.clamp((o - 0.12f) / 0.76f, 0, 1); yield new float[] { Mth.sin(o * Mth.PI) * 0.8f, 0, 0, -360 * q * q * (3 - 2 * q) }; }
			// Sarıl: koşup sahibinin önüne gelir (ilerlet), sonra sokulup kıpırdar
			case 4 -> { float q = Mth.clamp((t - 24) / 20f, 0, 1); yield new float[] { Math.abs(Mth.sin(t * 0.45f)) * 0.08f * q, 0, Mth.sin(t * 0.5f) * 11 * q, -14 * q }; }
			case 5 -> null;
			default -> new float[] { Math.abs(Mth.sin(o * Mth.PI * 5)) * 0.24f, 0, Mth.sin(o * Mth.PI * 10) * 9, 0 };
		};
	}
	private static List<AbstractClientPlayer> yakin = List.of();

	private static Dolap dolap(Minecraft mc, AbstractClientPlayer o) {
		if (o == mc.player) return KczOyunculari.benimDolap();
		if (!"herkes".equals(Ayar.get().petler)) return null;
		KczOyunculari.Kisi k = KczOyunculari.kisi(Uyum.profilAdi(o.getGameProfile()));
		return k == null ? null : k.dolap();
	}

	private static boolean gorunur(Minecraft mc, AbstractClientPlayer o) {
		return o.isAlive() && !o.isInvisible() && !o.isSpectator();
	}

	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || "kapali".equals(Ayar.get().petler)) {
			if (!takipler.isEmpty()) takipler.clear();
			oyunlar.clear();
			egilmeler.clear();
			bekliyor = false;
			while (KczClient.PET.consumeClick()) {
				// petler kapalıyken basılan tuş sonra çalışmasın
			}
			basili = 0;
			yakin = List.of();
			return;
		}
		if (mc.isPaused()) return;
		double enUzak = Performans.uzakVarlik ? 16 : 40;
		List<AbstractClientPlayer> l = new ArrayList<>();
		for (AbstractClientPlayer o : mc.level.players()) {
			Dolap d = dolap(mc, o);
			if (d == null || PetModel.al(d.pet()) == null || o.distanceToSqr(mc.player) > enUzak * enUzak) continue;
			l.add(o);
		}
		// Kalabalıkta sadece en yakındakiler (kendi petin uzaklığı 0, hep dahil); düşük sistemde en çok 4
		int sinir = Mth.clamp(Ayar.get().petSiniri, 2, EN_COK);
		if (Ayar.get().dusukSistem) sinir = Math.min(sinir, 4);
		if (l.size() > sinir) {
			l.sort(Comparator.comparingDouble(o -> o.distanceToSqr(mc.player)));
			l = new ArrayList<>(l.subList(0, sinir));
		}
		tus(mc);
		oyunTick(mc, l);
		Set<Integer> kalan = new HashSet<>();
		for (AbstractClientPlayer o : l) {
			Dolap d = dolap(mc, o);
			if (d.omuzda()) continue;
			kalan.add(o.getId());
			ilerlet(mc, o, d, PetModel.al(d.pet()), takipler.computeIfAbsent(o.getId(), k -> new Takip()));
		}
		takipler.keySet().retainAll(kalan);
		yakin = l;
	}

	/** Oyun testi için: her petin sahibine göre yeri, yüksekliği ve yüzüp yüzmediği */
	static void testYaz(String ne) {
		Minecraft mc = Minecraft.getInstance();
		StringBuilder b = new StringBuilder("KCZ TEST: pet ").append(ne).append(':');
		for (AbstractClientPlayer o : yakin) {
			Takip t = takipler.get(o.getId());
			if (t != null) b.append(String.format(java.util.Locale.ROOT, " %s(%.2f,%.2f y%.2f%s%s%s)", t.pet, t.x - o.getX(), t.z - o.getZ(), t.y, t.yuz > 0.5f ? " yuz" : "", t.otur > 0.5f ? " otur" : "",
					dolu(mc, BlockPos.containing(t.x, t.y + 0.3, t.z)) ? " DUVARDA" : ""));
		}
		KczClient.LOG.info(b.toString());
	}

	/** Nokta sahibinin görüş açısının önünde mi (bakış yönüne ±70 derece) */
	private static boolean onunde(AbstractClientPlayer o, double x, double z) {
		double dx = x - o.getX(), dz = z - o.getZ(), u = Math.sqrt(dx * dx + dz * dz);
		if (u < 0.01) return false;
		double a = Math.toRadians(o.getYRot());
		return (dx * -Math.sin(a) + dz * Math.cos(a)) / u > 0.34;
	}

	/** Sahibinin yanında ya da arkasında rastgele bir nokta (önünde değil), rr blok uzakta */
	private static double[] yanArka(AbstractClientPlayer o, net.minecraft.util.RandomSource r, double rr) {
		double a = Math.toRadians(o.getYRot()), b = Math.toRadians(75 + r.nextDouble() * 210);
		double fx = -Math.sin(a), fz = Math.cos(a), yx = Math.cos(a), yz = Math.sin(a);
		return new double[] { o.getX() + (fx * Math.cos(b) + yx * Math.sin(b)) * rr, o.getZ() + (fz * Math.cos(b) + yz * Math.sin(b)) * rr };
	}

	/** Pet oraya gidebilir mi: zemin sahibininkine yakın ya da su (kuşlar her yere) */
	private static boolean gidilir(Minecraft mc, AbstractClientPlayer o, PetModel m, double gx, double gz) {
		if (m.ucar) return true;
		double gy = zemin(mc, o, gx, o.getY() + 1.2, gz);
		return !Double.isNaN(gy) && (Math.abs(gy - o.getY()) < 1.2 || !Double.isNaN(suYuzeyi(mc, gx, gy + 0.05, gz)));
	}

	/** Pet bu noktaya yürüyemez mi: ayak hizasında ve bir üstünde katı blok var (tek basamak çıkılır) */
	private static boolean duvar(Minecraft mc, double x, double y, double z) {
		return dolu(mc, BlockPos.containing(x, y + 0.3, z)) && dolu(mc, BlockPos.containing(x, y + 1.3, z));
	}

	private static boolean dolu(Minecraft mc, BlockPos p) {
		return !mc.level.getBlockState(p).getCollisionShape(mc.level, p).isEmpty();
	}

	/** Noktanın altındaki zemin; yoksa NaN */
	private static double zemin(Minecraft mc, AbstractClientPlayer o, double x, double ust, double z) {
		HitResult r = mc.level.clip(new ClipContext(new Vec3(x, ust, z), new Vec3(x, ust - 6, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, o));
		return r.getType() == HitResult.Type.MISS ? Double.NaN : r.getLocation().y;
	}

	/** Sütundaki suyun yüzeyi (y'den yukarı bakar); su yoksa NaN */
	private static double suYuzeyi(Minecraft mc, double x, double y, double z) {
		boolean su = false;
		for (int i = 0; i < 12; i++) {
			BlockPos p = BlockPos.containing(x, y + i, z);
			boolean b = mc.level.getFluidState(p).is(FluidTags.WATER);
			if (b) su = true;
			else if (su) return p.getY() - 0.1;
			else if (i > 1) return Double.NaN;
		}
		return Double.NaN;
	}

	/** Suda ne kadar batık durur (blok): penguen dalar, kaplumbağa sırtı görünür, diğerleri başı dışarıda kürek çeker */
	private static double batma(PetModel m) {
		return switch (m.id) {
			case "penguen" -> 0.5;
			case "kaplumbaga" -> 0.3;
			default -> 0.42;
		};
	}

	/**
	 * Gerçek bir hayvan gibi: sahibi dönünce dönmez, uzaklaşınca peşinden gelir ve bulunduğu taraftan yaklaşır (sabit bir
	 * noktaya kilitlenmez). Sahibi AFK'yken 1.5-3 blok etrafta gezinir, arada oturur kalkar. Suda yüzer (kuşlar uçar).
	 */
	private static void ilerlet(Minecraft mc, AbstractClientPlayer o, Dolap d, PetModel m, Takip t) {
		t.ox = t.x;
		t.oy = t.y;
		t.oz = t.z;
		t.oyon = t.yon;
		t.ootur = t.otur;
		t.oadim = t.adim;
		t.oyuru = t.yuru;
		t.ohizli = t.hizli;
		t.oyuz = t.yuz;
		double sx = o.getX(), sz = o.getZ(), px = t.x - sx, pz = t.z - sz, uzak = Math.sqrt(px * px + pz * pz);
		boolean yeni = t.dunya != mc.level || !t.pet.equals(d.pet());
		boolean bekle = bekliyor && o == mc.player && !yeni;
		if (bekle && uzak > 32) bekle = bekliyor = false; // sahibi çok uzaklaştı: yanına gelir
		// Yeni pet, ışınlanma, dünya değişimi: sahibinin sol arkasında belirir
		// Duvarın arkasında takılı kaldıysa (3 sn) o da sahibinin yanına gelir
		if (yeni || !bekle && (uzak > 14 || Math.abs(o.getY() - t.y) > 8 || t.takildi > 60 && uzak > 3)) {
			if (o == mc.player) bekliyor = false;
			double[] h = yanArka(o, mc.level.getRandom(), 1.25);
			double hx = h[0], hz = h[1];
			// Orası duvarsa (dar koridor) sahibinin olduğu yerde belirir
			if (!m.ucar && duvar(mc, hx, o.getY(), hz)) { hx = o.getX(); hz = o.getZ(); }
			double y = zemin(mc, o, hx, o.getY() + 1.2, hz);
			t.dunya = mc.level;
			t.pet = d.pet();
			t.x = t.ox = hx;
			t.z = t.oz = hz;
			t.y = t.oy = Double.isNaN(y) ? o.getY() : y;
			t.yon = t.oyon = o.yBodyRot;
			t.hedefVar = t.gezer = false;
			t.durma = 0;
			t.takildi = 0;
			t.otur = t.ootur = 0;
			t.hiz = 0;
			t.sahipDurgun = 0;
			t.bekle = 60;
			t.yerDegis = 160;
			t.yuz = t.oyuz = 0;
			return;
		}
		Oyun oy = oyunlar.get(o.getId());
		boolean uyu = oy != null && oy.tur == UYU, saril = oy != null && oy.tur == SARIL;
		// Sahibi uzaklaşınca uyanır ve peşinden gelir
		if (uyu && uzak > 6) {
			oyunlar.remove(o.getId());
			uyu = false;
		}
		if (uyu) bekle = true;
		var r = mc.level.getRandom();
		double sahipHiz = Math.sqrt(Mth.square(o.getX() - o.xo) + Mth.square(o.getZ() - o.zo));
		t.sahipDurgun = sahipHiz > 0.02 ? 0 : t.sahipDurgun + 1;
		boolean afk = t.sahipDurgun > 200; // 10 saniye kıpırdamadı
		// Sahibi 1 dakika kıpırdamazsa kendiliğinden uyur (AFK sürdükçe uyur); sahibi yürümeye başlayınca uyanır
		if (t.sahipDurgun >= 1200 && t.sahipDurgun % 1200 == 0 && !oyunlar.containsKey(o.getId()) && !bekle) {
			oynat(o.getId(), UYU);
			uyu = bekle = true;
			t.hedefVar = false;
		} else if (uyu && sahipHiz > 0.08 && uzak > 2.5) {
			oyunlar.remove(o.getId());
			uyu = false;
			bekle = bekliyor && o == mc.player;
		}
		if (bekle) t.hedefVar = false;
		else {
			// Sahibi yürüyüp uzaklaşınca peşinden gelir; sahibi sadece dönünce hiç kıpırdamaz (mesafe değişmez)
			boolean takip = t.hedefVar && !t.gezer, basla = false;
			if (!takip && uzak > (sahipHiz > 0.02 ? 2.4 : 3.6)) takip = basla = true;
			if (takip) {
				// Kendi bulunduğu taraftan yaklaşır, sahibine 1.8 blok kala durur. AFK değilken önüne geçmez:
				// o taraf sahibinin önündeyse bir kez yanında/arkasında bir yer seçilir ve sahibiyle birlikte kayar
				double k = 1.8 / Math.max(uzak, 0.001), hx = sx + px * k, hz = sz + pz * k;
				if (basla) {
					t.kaymali = !afk && onunde(o, hx, hz);
					if (t.kaymali) {
						double[] h = yanArka(o, r, 1.8);
						t.kayX = h[0] - sx;
						t.kayZ = h[1] - sz;
					}
				}
				if (t.kaymali) {
					hx = sx + t.kayX;
					hz = sz + t.kayZ;
				}
				t.hedefX = hx;
				t.hedefZ = hz;
				t.hedefVar = true;
				t.gezer = false;
			} else if (afk && !t.hedefVar && --t.bekle <= 0) {
				// AFK: sahibinin 1.5-3.2 blok etrafında (önü dahil) gezinir, arada koşar
				double a = r.nextDouble() * Math.PI * 2, rr = 1.5 + r.nextDouble() * 1.7, gx = sx + Math.cos(a) * rr, gz = sz + Math.sin(a) * rr;
				if (gidilir(mc, o, m, gx, gz)) {
					t.hedefX = gx;
					t.hedefZ = gz;
					t.hedefVar = t.gezer = true;
					t.gezHiz = r.nextFloat() < 0.3f ? 0.11 : 0.05;
				}
				t.bekle = 40 + r.nextInt(100);
			} else if (!afk && !t.hedefVar && t.sahipDurgun > 40 && --t.yerDegis <= 0) {
				// Sahibi duruyor: arada bir sağına, soluna ya da arkasına geçer (önüne gelmez)
				double[] h = yanArka(o, r, 1.3 + r.nextDouble() * 1.0);
				if (gidilir(mc, o, m, h[0], h[1])) {
					t.hedefX = h[0];
					t.hedefZ = h[1];
					t.hedefVar = t.gezer = true;
					t.gezHiz = 0.05;
				}
				t.yerDegis = 200 + r.nextInt(300);
			}
		}
		if (saril) {
			// Sahibinin tam önüne koşar
			double a = Math.toRadians(o.yBodyRot + 90);
			t.hedefX = sx + Math.cos(a) * 0.75;
			t.hedefZ = sz + Math.sin(a) * 0.75;
			t.hedefVar = true;
			t.gezer = false;
		}
		double ux = t.hedefX - t.x, uz = t.hedefZ - t.z, kalan = Math.sqrt(ux * ux + uz * uz);
		if (t.hedefVar && kalan < 0.15 && !saril) {
			// AFK gezintisinin sonunda arada bir zıplar ya da kendi etrafında döner
			if (t.gezer && afk && r.nextFloat() < 0.35f) oynat(o.getId(), r.nextInt(2));
			t.hedefVar = false;
			t.gezer = false;
			t.oturEsik = 200 + r.nextInt(300); // sahibi AFK'yken, durduktan 10-25 sn sonra oturur
		}
		boolean yuzuyor = t.yuz > 0.5f;
		double hiz = 0;
		if (t.hedefVar) hiz = t.gezer ? t.gezHiz : Math.min(kalan * 0.22 + 0.03, Math.max(0.3, sahipHiz * 1.25));
		if (yuzuyor) hiz *= "penguen".equals(m.id) ? 1.4 : "kaplumbaga".equals(m.id) ? 0.9 : 0.6;
		// Birden fırlamaz, birden durmaz
		t.hiz = hiz = Math.min(kalan, t.hiz + (hiz - t.hiz) * (hiz > t.hiz ? 0.35 : 0.5));
		if (hiz < 0.004) t.hiz = hiz = 0;
		// Önce döner, sonra yürür: arkasındaki yere yan yan kaymaz
		float istenen = (float) Math.toDegrees(Math.atan2(-ux, uz)), fark = Mth.wrapDegrees(istenen - t.yon);
		if (hiz > 0 && kalan > 0.1) hiz *= Mth.clamp(Mth.cos(fark * Mth.DEG_TO_RAD) * 0.8f + 0.2f, 0.2f, 1f);
		if (hiz > 0) {
			// Duvardan geçmez: önündeki blok iki kat yüksekse o yönde ilerlemez (bir basamağı çıkar), yana kayar
			double nx = t.x + ux / kalan * hiz, nz = t.z + uz / kalan * hiz;
			boolean gecti = false;
			if (m.ucar || !duvar(mc, nx + Math.signum(ux) * 0.25, t.y, t.z)) { t.x = nx; gecti = true; }
			if (m.ucar || !duvar(mc, t.x, t.y, nz + Math.signum(uz) * 0.25)) { t.z = nz; gecti = true; }
			t.takildi = gecti ? 0 : t.takildi + 1;
			if (!gecti) hiz = 0;
		} else t.takildi = 0;
		t.durma = hiz > 0.02 ? 0 : t.durma + 1;
		boolean hep = "boncuk".equals(m.id) || "tik".equals(m.id); // bunlar hiç konmaz, havada süzülür
		boolean oynuyor = oyunlar.containsKey(o.getId()) && !uyu;
		double alt = zemin(mc, o, t.x, (bekle ? t.y : Math.max(t.y, Math.min(o.getY(), t.y + 2))) + 1.1, t.z);
		double su = suYuzeyi(mc, t.x, (Double.isNaN(alt) ? t.y - 1 : alt) + 0.05, t.z);
		boolean suda = !Double.isNaN(su) && (Double.isNaN(alt) || su - alt > 0.45);
		boolean yuzer = suda && !m.ucar;
		// Kendiliğinden oturmaz (AFK'de de ayakta gezinir); sadece pet tuşuyla "otur, bekle" denince oturur
		boolean konar = bekle && !hep && !oynuyor && !suda;
		if (uyu && !suda) konar = true; // uyurken uçanlar da konar
		if (Double.isNaN(alt)) alt = bekle ? t.y : o.getY();
		double sn = mc.level.getGameTime() + o.getId() % 40;
		double hedefY;
		if (yuzer) {
			// Su yüzeyinde hafif dalgalanır; penguen hızlıyken yunus gibi inip çıkar
			hedefY = su - batma(m) + Mth.sin((float) (sn * 0.16)) * 0.03;
			if ("penguen".equals(m.id) && hiz > 0.08) hedefY += Mth.sin((float) (t.adim * 2.2)) * 0.18 - 0.1;
		} else if (m.ucar && !konar) hedefY = Math.max((suda ? su : alt) + 0.35, o.getY() + (hep ? 0.6 : 0.8));
		else hedefY = alt;
		double dy = hedefY - t.y;
		t.y += m.ucar || yuzer || t.yuz > 0.05f ? dy * 0.2 : dy > 0 ? Math.min(dy, Math.max(0.12, dy * 0.5)) : Math.max(dy, Math.min(-0.12, dy * 0.4));
		t.yuz = Mth.clamp(t.yuz + (yuzer ? 0.12f : -0.12f), 0, 1);
		// Giderken gittiği yöne, dururken arada bir yavaşça sahibine bakar (sahibi dönünce peşinden dönmez)
		// Dönüş hızlanıp yavaşlar (yay gibi); hedefe çok yakınken yön değiştirip titremez
		float don = 0;
		if (hiz > 0.015 && kalan > 0.1) don = Mth.clamp(fark * 0.22f, -11, 11);
		else if (saril && uzak > 0.2) don = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(px, -pz)) - t.yon) * 0.3f, -12, 12);
		else if (uzak > 0.5 && t.durma > 20 && t.durma % 160 < 60) don = Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(px, -pz)) - t.yon) * 0.06f, -2.5f, 2.5f);
		t.donus += (don - t.donus) * 0.3f;
		if (Math.abs(t.donus) < 0.03f) t.donus = 0;
		t.yon += t.donus;
		t.otur = Mth.clamp(t.otur + (konar ? 0.1f : -0.25f), 0, 1);
		// Durunca bacaklar adım ortasında donmaz, yavaşça düz duruşa gelir
		// Suda koşmaz: ayaklar küçük ve yumuşak kürek çeker (dururken daha da hafif, su tepiyor gibi)
		float yuruHedef = yuzuyor ? (hiz > 0.02 ? 0.7f : 0.4f) : hiz > 0.02 || oynuyor ? 1 : 0;
		t.yuru += (yuruHedef - t.yuru) * (hiz > 0.02 ? 0.3f : 0.18f);
		if (m.ucar) t.adim += (1 + hiz * 1.5) / 20;
		else if (yuzuyor) {
			// Yüzerken ayaklar durmaz: penguen kanat çırpar, kaplumbağa ağır kürek, diğerleri köpek kürekleri
			boolean tosba = "kaplumbaga".equals(m.id);
			t.hizli += (0 - t.hizli) * 0.2f;
			t.adim += (tosba ? 0.02 : "penguen".equals(m.id) ? 0.035 : 0.03) + hiz * 0.35;
		} else {
			// Saniyede 2 bloğa kadar yürür, 4'ten sonra koşar
			t.hizli += (Mth.clamp((float) (hiz * 20 - 2) / 2f, 0, 1) - t.hizli) * 0.3f;
			t.adim += hiz > 0.02 ? hiz / Mth.lerp(t.hizli, m.yuruTur, m.kosTur) : oynuyor ? 0.09 : hiz;
		}
		if (!yuzer) isilti(mc, d, t.x, t.y, t.z);
		else if (hiz > 0.05 && r.nextFloat() < 0.3f) mc.level.addParticle(ParticleTypes.SPLASH, t.x, su, t.z, 0, 0.05, 0);
	}

	/** 10. seviyeden sonra arada bir ışıltı: gümüş, 25'ten sonra altın, 50'de karışık */
	private static void isilti(Minecraft mc, Dolap d, double x, double y, double z) {
		int sv = d.seviye();
		var r = mc.level.getRandom();
		if (sv < 10 || r.nextFloat() > (sv >= 50 ? 0.16f : sv >= 25 ? 0.1f : 0.06f)) return;
		ParticleOptions p = sv < 25 ? ParticleTypes.WAX_OFF : sv < 50 || r.nextBoolean() ? ParticleTypes.WAX_ON : ParticleTypes.HAPPY_VILLAGER;
		mc.level.addParticle(p, x + (r.nextDouble() - 0.5) * 0.8, y + 0.1 + r.nextDouble() * 0.7, z + (r.nextDouble() - 0.5) * 0.8, 0, 0.02, 0);
	}

	static List<AbstractClientPlayer> yakindakiler() {
		return yakin;
	}

	static Dolap dolapAl(AbstractClientPlayer o) {
		return dolap(Minecraft.getInstance(), o);
	}

	/** Bu kare çizilecek petler. kx,ky,kz: kamera; disarida: kendi karakterimiz görünüyor mu (F5, Esc kamerası) */
	public static List<Cizim> hazirla(double kx, double ky, double kz, float kt, boolean disarida) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || yakin.isEmpty()) {
			yazilar = List.of();
			return List.of();
		}
		List<Cizim> l = new ArrayList<>();
		List<Yazi> yz = new ArrayList<>();
		double sn = (mc.level.getGameTime() % 24000 + kt) / 20.0;
		for (AbstractClientPlayer o : yakin) {
			if (o.level() != mc.level || !gorunur(mc, o)) continue;
			Dolap d = dolap(mc, o);
			PetModel m = d == null ? null : PetModel.al(d.pet());
			if (m == null) continue;
			float boy = (0.94f + d.seviye() * 0.0046f) * PIKSEL;
			double durus = sn + o.getId() % 7; // herkesin peti aynı anda kıpırdamasın
			double x, y, z;
			Matrix4f k;
			float otur, hizli = 0;
			float[] oyun = oyunDurusu(o.getId(), kt);
			double adim = 0;
			float yuru = 1f;
			if (d.omuzda()) {
				if (o == mc.player && !disarida) continue;
				boolean egik = o.getPose() == Pose.CROUCHING;
				if (!egik && o.getPose() != Pose.STANDING) continue;
				x = Mth.lerp(kt, o.xo, o.getX());
				y = Mth.lerp(kt, o.yo, o.getY());
				z = Mth.lerp(kt, o.zo, o.getZ());
				float ust = Math.max(Kiyafet.omuzUstu(o) - 0.1f, o.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0 : 25.1f) - (egik ? 5f : 0);
				k = yer(x - kx, y - ky, z - kz, Mth.rotLerp(kt, o.yBodyRotO, o.yBodyRot)).scale(PIKSEL).translate(6.5f, ust + (oyun == null ? 0 : oyun[0] * 8), 0.3f).rotateY((float) Math.toRadians(10 + (oyun == null ? 0 : oyun[1])))
						.rotateZ(oyun == null ? 0 : (float) Math.toRadians(oyun[2])).rotateX(oyun == null ? 0 : (float) Math.toRadians(oyun[3])).scale(0.5f * boy / PIKSEL);
				otur = 1f;
				y += 1.4;
			} else {
				Takip t = takipler.get(o.getId());
				if (t == null || t.dunya != mc.level || o.isFallFlying()) continue;
				x = Mth.lerp(kt, t.ox, t.x);
				y = Mth.lerp(kt, t.oy, t.y);
				z = Mth.lerp(kt, t.oz, t.z);
				adim = Mth.lerp(kt, t.oadim, t.adim);
				yuru = Mth.lerp(kt, t.oyuru, t.yuru);
				hizli = Mth.lerp(kt, t.ohizli, t.hizli);
				otur = Mth.lerp(kt, t.ootur, t.otur);
				otur = otur * otur * (3 - 2 * otur);
				if (oyun != null) y += oyun[0];
				// Yüzerken gövde: penguen yatay dalar, kaplumbağa düz süzülür, diğerleri başı yukarıda
				float yuz = Mth.lerp(kt, t.oyuz, t.yuz), egim = yuz * ("penguen".equals(m.id) ? 72 : "kaplumbaga".equals(m.id) ? 0 : -14);
				// Takla gövdenin ortası etrafında döner
				float takla = oyun == null ? 0 : oyun[3], orta = takla == 0 ? 0 : 0.3f * boy / PIKSEL;
				k = yer(x - kx, y - ky, z - kz, Mth.rotLerp(kt, t.oyon, t.yon) + (oyun == null ? 0 : oyun[1])).rotateZ(oyun == null ? 0 : (float) Math.toRadians(oyun[2]))
						.translate(0, orta, 0).rotateX((float) Math.toRadians(egim + takla)).translate(0, -orta, 0).scale((m.ucar ? 0.72f : 0.78f) * boy).translate(0, m.oturKalk() * otur, 0); // oturunca yere gömülmez
				y += 0.4;
			}
			int isik = PetCizici.isik(mc.level, BlockPos.containing(x, y, z));
			l.add(new Cizim(m, m.skinli ? "" : d.petRenk(), o, m.kemikler(k, adim, hizli, durus, otur, yuru), isik));
			// Adı ve uyurken "z z z": yakındaysa (kendi petimin adı birinci şahıs kamerada da görünür)
			Oyun oy = oyunlar.get(o.getId());
			List<String> sat = new ArrayList<>(2);
			if (oy != null && oy.tur == UYU) sat.add("z z z".substring(0, 1 + 2 * (int) ((sn * 1.5) % 3)));
			if (!d.petAdi().isEmpty() && Ayar.get().petAdlari) sat.add(d.petAdi());
			double uzak2 = (x - kx) * (x - kx) + (y - ky) * (y - ky) + (z - kz) * (z - kz);
			if (!sat.isEmpty() && uzak2 < 16 * 16) {
				// y çizimde zeminin 0.4 üstü (omuzda: omuz hizası); yürüyen petlerde hareketin yükselişi y'de zaten var
				double ust = d.omuzda() ? 0.5 + (oyun == null ? 0 : oyun[0]) : 0.3 + 0.5 * boy / PIKSEL * (1 - 0.3 * otur);
				yz.add(new Yazi(x - kx, y + ust - ky, z - kz, sat, isik));
			}
		}
		yazilar = yz;
		return l;
	}

	private static Matrix4f yer(double x, double y, double z, float yon) {
		return new Matrix4f().translate((float) x, (float) y, (float) z).rotateY((float) Math.toRadians(-yon));
	}
}
