package com.kcz.client.tekrar;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Tekrardaki kamera ("ikinci kişi"). Sol tıkla birini seç, 1-5 ile nasıl çekileceğini seç:
 * 1 Serbest (uç), 2 Gözünden, 3 Arkasından, 4 Etrafında dön, 5 Sinematik (yumuşak takip).
 */
public final class Kamera {
	private Kamera() {
	}

	public enum Mod {
		SERBEST("Serbest"), GOZ("Gözünden"), ARKA("Arkasından"), ETRAF("Etrafında"), SINEMA("Sinematik");

		public final String ad;

		Mod(String ad) {
			this.ad = ad;
		}
	}

	static Mod mod = Mod.SERBEST;
	/** Seçilen varlığın numarası (geri sarınca aynı numarayla yeniden bulunur) */
	static int hedefId = Integer.MIN_VALUE;
	private static Entity hedef;
	private static int kayipTik = 0;

	/* Etrafında: açı (derece), eğim, uzaklık; Sinematik: konum */
	private static float aci = 0, aciO = 0, egim = 18f, uzaklik = 6f;
	public static boolean otomatikDon = true;
	private static Vec3 sinema, sinemaO;

	public static Mod mod() {
		return mod;
	}

	public static Entity hedef() {
		return hedef;
	}

	/** Tekrar açılınca / kapanınca */
	static void sifirla() {
		Minecraft mc = Minecraft.getInstance();
		mod = Mod.SERBEST;
		hedefId = Integer.MIN_VALUE;
		hedef = null;
		sinema = sinemaO = null;
		KameraYolu.sifirla();
		if (mc.player != null) mc.setCameraEntity(mc.player);
		mc.options.setCameraType(CameraType.FIRST_PERSON);
	}

	/** Geri sarma: mod ve hedef numarası kalır, varlık yeniden bulunur */
	static void yenidenKurulacak() {
		hedef = null;
		sinema = sinemaO = null;
	}

	/** Tekrar yerleşti; ilk açılışta kamera kaydedenin 4 blok arkasından ona bakar */
	static void kurulduktan(Minecraft mc, boolean ilk) {
		kayipTik = 0;
		if (mc.player != null && (mod == Mod.SERBEST || hedefId == Integer.MIN_VALUE)) mc.setCameraEntity(mc.player);
		if (!ilk || mc.player == null) return;
		Entity k = kaydeden(mc);
		if (k == null) return;
		Vec3 goz = k.getEyePosition(1f);
		Vec3 yon = Vec3.directionFromRotation(0f, k.getYRot());
		Vec3 kon = goz.subtract(yon.scale(4)).add(0, 1.2, 0);
		float[] r = bakis(kon, goz);
		mc.player.snapTo(kon.x, kon.y - mc.player.getEyeHeight(), kon.z, r[0], r[1]);
	}

	public static void sec(Mod m) {
		Minecraft mc = Minecraft.getInstance();
		if (m != Mod.SERBEST && hedefBul(mc) == null) {
			// Hedef yoksa önce kayıttaki karakteri seç
			Entity k = kaydeden(mc);
			if (k == null) {
				Tekrar.bildir(Tekrar.t("Önce birine sol tıkla"));
				return;
			}
			hedefYap(k);
		}
		Mod eski = mod;
		mod = m;
		sinema = sinemaO = null;
		if (m == Mod.ETRAF && eski != Mod.ETRAF && hedef != null && mc.player != null) {
			// Bulunduğun yerden dönmeye başla
			Vec3 f = mc.player.position().subtract(hedef.position());
			aci = aciO = (float) Math.toDegrees(Math.atan2(-f.x, f.z));
		}
		uygula(mc);
	}

	private static void uygula(Minecraft mc) {
		if (mc.player == null) return;
		switch (mod) {
			case GOZ -> {
				if (hedef != null) mc.setCameraEntity(hedef);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			}
			case ARKA -> {
				if (hedef != null) mc.setCameraEntity(hedef);
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			}
			default -> {
				if (mc.getCameraEntity() != mc.player) {
					// Kamera başkasındaydı: serbest kamera oradan devam etsin
					Entity c = mc.getCameraEntity();
					if (c != null) {
						mc.player.snapTo(c.getX(), c.getEyeY() - mc.player.getEyeHeight(), c.getZ(), c.getYRot(), c.getXRot());
					}
					mc.setCameraEntity(mc.player);
				}
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			}
		}
	}

	static void hedefYap(Entity e) {
		hedef = e;
		hedefId = e == null ? Integer.MIN_VALUE : e.getId();
	}

	private static Entity hedefBul(Minecraft mc) {
		if (hedef != null && !hedef.isRemoved()) return hedef;
		if (hedefId == Integer.MIN_VALUE || mc.level == null) return null;
		Entity e = mc.level.getEntity(hedefId);
		if (e != null) hedef = e;
		return e;
	}

	/** Kayıttaki karakter (bilgideki oyuncu adıyla) */
	static Entity kaydeden(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null || mc.level == null) return null;
		String ad = o.kaydedenAdi();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e != mc.player && e instanceof net.minecraft.world.entity.player.Player p && p.getGameProfile().name().equals(ad)) return e;
		}
		return null;
	}

	/** Sol tık: baktığın varlığı seç (boşa tıklarsan seçim kalkar) */
	static void tikla(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		Entity c = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
		Vec3 goz = mod == Mod.SERBEST ? mc.player.getEyePosition(1f) : mc.gameRenderer.mainCamera().position();
		Vec3 yon = mod == Mod.SERBEST ? mc.player.getViewVector(1f) : Vec3.directionFromRotation(mc.gameRenderer.mainCamera().xRot(),
				mc.gameRenderer.mainCamera().yRot());
		Vec3 uc = goz.add(yon.scale(96));
		Entity en = null;
		double enYakin = Double.MAX_VALUE;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || e == c && mod == Mod.GOZ) continue;
			AABB k = e.getBoundingBox().inflate(Math.max(0.3, e.getPickRadius()));
			var v = k.clip(goz, uc);
			if (v.isPresent()) {
				double d = goz.distanceToSqr(v.get());
				if (d < enYakin) {
					enYakin = d;
					en = e;
				}
			}
		}
		if (en == null) {
			if (hedef != null) Tekrar.bildir(Tekrar.t("Seçim kaldırıldı"));
			hedefYap(null);
			mod = Mod.SERBEST;
			uygula(mc);
			return;
		}
		hedefYap(en);
		Tekrar.bildir(Tekrar.t("Seçildi: ") + en.getName().getString() + " · " + Tekrar.t("1-5 ile kamera seç"));
		if (mod != Mod.SERBEST) uygula(mc);
	}

	/** Her tik (paketler verildikten sonra) */
	static void tik(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) return;
		if (mod == Mod.SERBEST) {
			if (mc.getCameraEntity() != p) mc.setCameraEntity(p);
			return;
		}
		Entity h = hedefBul(mc);
		if (h == null || h.isRemoved()) {
			hedef = null;
			// Birkaç tik bekle (öldü / boyut değiştirdi / yeniden eklendi), sonra serbest kameraya dön
			if (++kayipTik > 40) {
				mod = Mod.SERBEST;
				uygula(mc);
				Tekrar.bildir(Tekrar.t("Hedef görünmüyor · serbest kamera"));
			}
			return;
		}
		kayipTik = 0;
		// Uzaklık: ileri / geri tuşları
		if (mc.gui.screen() == null) {
			if (mc.options.keyUp.isDown()) uzaklik = Math.max(1.5f, uzaklik - 0.25f);
			if (mc.options.keyDown.isDown()) uzaklik = Math.min(40f, uzaklik + 0.25f);
		}
		switch (mod) {
			case GOZ, ARKA -> {
				if (mc.getCameraEntity() != h) mc.setCameraEntity(h);
				CameraType t = mod == Mod.GOZ ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
				if (mc.options.getCameraType() != t) mc.options.setCameraType(t);
				// Görünmez kamera hedefle birlikte gider (serbest kameraya dönünce oradan devam eder)
				p.snapTo(h.getX(), h.getEyeY() - p.getEyeHeight(), h.getZ(), h.getYRot(), h.getXRot());
			}
			case ETRAF -> {
				if (mc.getCameraEntity() != p) mc.setCameraEntity(p);
				aciO = aci;
				if (otomatikDon && !Oynatici.aktif().durdu()) aci += 0.9f;
				double[] k = etraf(h, 1f, aci);
				p.snapTo(k[0], k[1] - p.getEyeHeight(), k[2], (float) k[3], (float) k[4]);
				p.setDeltaMovement(Vec3.ZERO);
			}
			case SINEMA -> {
				if (mc.getCameraEntity() != p) mc.setCameraEntity(p);
				Vec3 istenen = sinemaHedefi(h, 1f);
				if (sinema == null) sinema = istenen;
				sinemaO = sinema;
				sinema = sinema.add(istenen.subtract(sinema).scale(0.08));
				Vec3 bak = h.getEyePosition(1f);
				float[] r = bakis(sinema, bak);
				p.snapTo(sinema.x, sinema.y - p.getEyeHeight(), sinema.z, r[0], r[1]);
				p.setDeltaMovement(Vec3.ZERO);
			}
			default -> {
			}
		}
	}

	private static double[] etraf(Entity h, float kismi, float a) {
		Vec3 m = h.getPosition(kismi).add(0, h.getBbHeight() * 0.65, 0);
		double e = Math.toRadians(egim), r = Math.toRadians(a);
		double x = m.x - Math.sin(r) * Math.cos(e) * uzaklik;
		double z = m.z + Math.cos(r) * Math.cos(e) * uzaklik;
		double y = m.y + Math.sin(e) * uzaklik;
		float[] b = bakis(new Vec3(x, y, z), m);
		return new double[] { x, y, z, b[0], b[1] };
	}

	private static Vec3 sinemaHedefi(Entity h, float kismi) {
		float govde = h instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : h.getYRot();
		double r = Math.toRadians(govde);
		Vec3 m = h.getPosition(kismi);
		return new Vec3(m.x + Math.sin(r) * uzaklik, m.y + h.getBbHeight() + uzaklik * 0.3, m.z - Math.cos(r) * uzaklik);
	}

	/** a'dan b'ye bakış: {yRot, xRot} (derece) */
	private static float[] bakis(Vec3 a, Vec3 b) {
		Vec3 d = b.subtract(a);
		double yatay = Math.sqrt(d.x * d.x + d.z * d.z);
		float y = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float x = (float) Math.toDegrees(Math.atan2(-d.y, yatay));
		return new float[] { y, Mth.clamp(x, -90f, 90f) };
	}

	/**
	 * Kare başına kamera (Camera mixin'inden): etrafında dönerken ve sinematikte kamera her karede
	 * yumuşakça hesaplanır. null: oyunun kendi kamerası.
	 */
	public static double[] kare(float kismi) {
		if (Oynatici.aktif() == null) return null;
		double[] yol = KameraYolu.kare(kismi);
		if (yol != null) return yol;
		Entity h = hedef;
		if (h == null || h.isRemoved()) return null;
		if (mod == Mod.ETRAF) return etraf(h, kismi, Mth.lerp(kismi, aciO, aci));
		if (mod == Mod.SINEMA && sinema != null && sinemaO != null) {
			Vec3 k = new Vec3(Mth.lerp(kismi, sinemaO.x, sinema.x), Mth.lerp(kismi, sinemaO.y, sinema.y), Mth.lerp(kismi, sinemaO.z, sinema.z));
			float[] b = bakis(k, h.getEyePosition(kismi));
			return new double[] { k.x, k.y, k.z, b[0], b[1] };
		}
		return null;
	}

	/** Fare hareketi (Entity.turn): etrafında modunda açıyı ve eğimi çevirir; true ise oyuncu dönmez */
	public static boolean fare(double xo, double yo) {
		if (Oynatici.aktif() == null) return false;
		if (KameraYolu.oynuyor()) return true;
		if (mod == Mod.ETRAF) {
			float dx = (float) xo * 0.15f;
			aci += dx;
			aciO += dx;
			egim = Mth.clamp(egim + (float) yo * 0.15f, -80f, 85f);
			return true;
		}
		return mod == Mod.SINEMA || mod == Mod.GOZ || mod == Mod.ARKA;
	}

}
