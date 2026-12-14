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

	/** Oyunda 1 skin pikseli kaç blok (oyuncu modeli 0.9375 küçültülür) */
	private static final float PIKSEL = 0.9375f / 16f;
	private static final int EN_COK = 24;

	/** Sahibini takip eden pet */
	private static final class Takip {
		String pet = "";
		double x, y, z, ox, oy, oz;
		float yon, oyon, otur = 1f, ootur = 1f;
		/** Adım döngüsü (uçanda kanat zamanı): gidilen yola göre ilerler, ayak yerde kaymaz */
		double adim, oadim, hiz;
		/** 0 yürüyüş, 1 koşu */
		float hizli, ohizli;
		int durma;
		boolean yuruyor;
		Object dunya;
	}

	private static final Map<Integer, Takip> takipler = new HashMap<>();

	/* ---------- Pet hareketleri: tuşa basınca (sadece kendi ekranında) ya da iki kez hızlı eğilince (KCZ kullanan herkes görür) ---------- */
	private static final class Oyun {
		/** 0 zıplar, 1 döner, 2 sevinir */
		int tur, sure, gecen;
	}

	private static final int[] OYUN_SURE = { 30, 24, 44 };
	private static final Map<Integer, Oyun> oyunlar = new HashMap<>();
	/** Son eğilmenin zamanı (tick) ve bir önceki tickte eğik miydi */
	private static final Map<Integer, long[]> egilmeler = new HashMap<>();
	private static int sira = 0, basili = 0;
	/** Kendi petim: "otur, bekle" dendi */
	private static boolean bekliyor = false;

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
			oynat(mc.player.getId(), sira);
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
			if (y.tur == 2 && y.gecen % 9 == 2 && gorunur(mc, o)) {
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
			case 0 -> new float[] { Math.abs(Mth.sin(o * Mth.PI * 2)) * 0.55f, 0, 0 };
			case 1 -> new float[] { Mth.sin(o * Mth.PI) * 0.3f, 360 * o * o * (3 - 2 * o), 0 };
			default -> new float[] { Math.abs(Mth.sin(o * Mth.PI * 5)) * 0.24f, 0, Mth.sin(o * Mth.PI * 10) * 9 };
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
		if (l.size() > EN_COK) {
			l.sort(Comparator.comparingDouble(o -> o.distanceToSqr(mc.player)));
			l = new ArrayList<>(l.subList(0, EN_COK));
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

	/** Noktanın altındaki zemin; yoksa NaN */
	private static double zemin(Minecraft mc, AbstractClientPlayer o, double x, double ust, double z) {
		HitResult r = mc.level.clip(new ClipContext(new Vec3(x, ust, z), new Vec3(x, ust - 6, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, o));
		return r.getType() == HitResult.Type.MISS ? Double.NaN : r.getLocation().y;
	}

	private static void ilerlet(Minecraft mc, AbstractClientPlayer o, Dolap d, PetModel m, Takip t) {
		double aci = Math.toRadians(o.yBodyRot), ileriX = -Math.sin(aci), ileriZ = Math.cos(aci), solX = Math.cos(aci), solZ = Math.sin(aci);
		double hx = o.getX() + solX * 1.15 - ileriX * 0.35, hz = o.getZ() + solZ * 1.15 - ileriZ * 0.35;
		t.ox = t.x;
		t.oy = t.y;
		t.oz = t.z;
		t.oyon = t.yon;
		t.ootur = t.otur;
		t.oadim = t.adim;
		t.ohizli = t.hizli;
		double ux = hx - t.x, uz = hz - t.z, uzak = Math.sqrt(ux * ux + uz * uz);
		boolean yeni = t.dunya != mc.level || !t.pet.equals(d.pet());
		boolean bekle = bekliyor && o == mc.player && !yeni;
		if (bekle && uzak > 32) bekle = bekliyor = false; // sahibi çok uzaklaştı: yanına gelir
		// Yeni pet, ışınlanma, dünya değişimi: sahibinin yanında belirir
		if (yeni || !bekle && (uzak > 12 || Math.abs(o.getY() - t.y) > 8)) {
			if (o == mc.player) bekliyor = false;
			double y = zemin(mc, o, hx, o.getY() + 1.2, hz);
			t.dunya = mc.level;
			t.pet = d.pet();
			t.x = t.ox = hx;
			t.z = t.oz = hz;
			t.y = t.oy = Double.isNaN(y) ? o.getY() : y;
			t.yon = t.oyon = o.yBodyRot;
			t.yuruyor = false;
			t.durma = 100;
			t.hiz = 0;
			return;
		}
		// Sahibi yerinde dönünce peşinden koşturmaz: belli bir uzaklıktan sonra kalkar, yanına gelince durur
		if (bekle) t.yuruyor = false;
		else if (!t.yuruyor && uzak > 1.5) t.yuruyor = true;
		else if (t.yuruyor && uzak < 0.2) t.yuruyor = false;
		double hiz = 0;
		if (t.yuruyor) {
			double sahip = Math.sqrt(Mth.square(o.getX() - o.xo) + Mth.square(o.getZ() - o.zo));
			hiz = Math.min(uzak * 0.22 + 0.03, Math.max(0.3, sahip * 1.25));
		}
		// Birden fırlamaz, birden durmaz
		t.hiz = hiz = Math.min(uzak, t.hiz + (hiz - t.hiz) * (hiz > t.hiz ? 0.35 : 0.5));
		if (hiz < 0.004) t.hiz = hiz = 0;
		if (hiz > 0) {
			t.x += ux / uzak * hiz;
			t.z += uz / uzak * hiz;
		}
		t.durma = hiz > 0.02 ? 0 : t.durma + 1;
		boolean hep = "boncuk".equals(m.id) || "tik".equals(m.id); // bunlar hiç konmaz, havada süzülür
		boolean oynuyor = oyunlar.containsKey(o.getId());
		boolean konar = (bekle || t.durma > (m.ucar ? 50 : 4)) && !hep && !oynuyor;
		double alt = zemin(mc, o, t.x, (bekle ? t.y : Math.max(t.y, Math.min(o.getY(), t.y + 2))) + 1.1, t.z);
		if (bekle && Double.isNaN(alt)) alt = t.y;
		else if (!bekle && (o.isInWater() || Double.isNaN(alt))) alt = o.getY();
		double hedefY = m.ucar && !konar ? Math.max(alt + 0.35, o.getY() + (hep ? 0.6 : 0.8)) : alt;
		double dy = hedefY - t.y;
		t.y += m.ucar ? dy * 0.18 : dy > 0 ? Math.min(dy, Math.max(0.12, dy * 0.5)) : Math.max(dy, Math.min(-0.12, dy * 0.4));
		// Giderken gittiği yöne, dururken sahibine bakar
		float yon = hiz > 0.02 ? (float) Math.toDegrees(Math.atan2(-ux, uz)) : (float) Math.toDegrees(Math.atan2(-(o.getX() - t.x), o.getZ() - t.z));
		t.yon += Mth.clamp(Mth.wrapDegrees(yon - t.yon), -24, 24) * (hiz > 0.02 ? 0.6f : 0.2f);
		t.otur = Mth.clamp(t.otur + (konar ? 0.16f : -0.25f), 0, 1);
		if (m.ucar) t.adim += (1 + hiz * 1.5) / 20;
		else {
			// Saniyede 2 bloğa kadar yürür, 4'ten sonra koşar
			t.hizli += (Mth.clamp((float) (hiz * 20 - 2) / 2f, 0, 1) - t.hizli) * 0.3f;
			t.adim += hiz > 0.02 ? hiz / Mth.lerp(t.hizli, m.yuruTur, m.kosTur) : oynuyor ? 0.09 : hiz;
		}
		isilti(mc, d, t.x, t.y, t.z);
	}

	/** 10. seviyeden sonra arada bir ışıltı: gümüş, 25'ten sonra altın, 50'de karışık */
	private static void isilti(Minecraft mc, Dolap d, double x, double y, double z) {
		int sv = d.seviye();
		var r = mc.level.getRandom();
		if (sv < 10 || r.nextFloat() > (sv >= 50 ? 0.16f : sv >= 25 ? 0.1f : 0.06f)) return;
		ParticleOptions p = sv < 25 ? ParticleTypes.WAX_OFF : sv < 50 || r.nextBoolean() ? ParticleTypes.WAX_ON : ParticleTypes.HAPPY_VILLAGER;
		mc.level.addParticle(p, x + (r.nextDouble() - 0.5) * 0.8, y + 0.1 + r.nextDouble() * 0.7, z + (r.nextDouble() - 0.5) * 0.8, 0, 0.02, 0);
	}

	/** Bu kare çizilecek petler. kx,ky,kz: kamera; disarida: kendi karakterimiz görünüyor mu (F5, Esc kamerası) */
	public static List<Cizim> hazirla(double kx, double ky, double kz, float kt, boolean disarida) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || yakin.isEmpty()) return List.of();
		List<Cizim> l = new ArrayList<>();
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
			if (d.omuzda()) {
				if (o == mc.player && !disarida) continue;
				boolean egik = o.getPose() == Pose.CROUCHING;
				if (!egik && o.getPose() != Pose.STANDING) continue;
				x = Mth.lerp(kt, o.xo, o.getX());
				y = Mth.lerp(kt, o.yo, o.getY());
				z = Mth.lerp(kt, o.zo, o.getZ());
				float ust = Math.max(Kiyafet.omuzUstu(o) - 0.1f, o.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 0 : 25.1f) - (egik ? 5f : 0);
				k = yer(x - kx, y - ky, z - kz, Mth.rotLerp(kt, o.yBodyRotO, o.yBodyRot)).scale(PIKSEL).translate(6.5f, ust + (oyun == null ? 0 : oyun[0] * 8), 0.3f).rotateY((float) Math.toRadians(10 + (oyun == null ? 0 : oyun[1])))
						.rotateZ(oyun == null ? 0 : (float) Math.toRadians(oyun[2])).scale(0.5f * boy / PIKSEL);
				otur = 1f;
				y += 1.4;
			} else {
				Takip t = takipler.get(o.getId());
				if (t == null || t.dunya != mc.level || o.isFallFlying()) continue;
				x = Mth.lerp(kt, t.ox, t.x);
				y = Mth.lerp(kt, t.oy, t.y);
				z = Mth.lerp(kt, t.oz, t.z);
				adim = Mth.lerp(kt, t.oadim, t.adim);
				hizli = Mth.lerp(kt, t.ohizli, t.hizli);
				otur = Mth.lerp(kt, t.ootur, t.otur);
				otur = otur * otur * (3 - 2 * otur);
				if (oyun != null) y += oyun[0];
				k = yer(x - kx, y - ky, z - kz, Mth.rotLerp(kt, t.oyon, t.yon) + (oyun == null ? 0 : oyun[1])).rotateZ(oyun == null ? 0 : (float) Math.toRadians(oyun[2])).scale((m.ucar ? 0.72f : 0.78f) * boy);
				y += 0.4;
			}
			l.add(new Cizim(m, m.skinli ? "" : d.petRenk(), o, m.kemikler(k, adim, hizli, durus, otur), PetCizici.isik(mc.level, BlockPos.containing(x, y, z))));
		}
		return l;
	}

	private static Matrix4f yer(double x, double y, double z, float yon) {
		return new Matrix4f().translate((float) x, (float) y, (float) z).rotateY((float) Math.toRadians(-yon));
	}
}
