package com.kcz.client;

import com.kcz.client.surum.Uyum;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Esc kamerası: Esc menüsü açıkken kamera gözden çıkıp karakterin önüne süzülür (F5 gibi ama yumuşak).
 * İki stil: "360" yavaşça etrafında döner (varsayılan), "salinan" önden sağa sola salınır; "kapali" = normal Esc.
 * Karakter ekranın sağında durur (menü solda). Sadece kamera değişir: oyuncunun gerçek bakışı ve konumu
 * değişmez, sunucu hiçbir şey görmez. Duvara girmez; dar yerde en açık yönü seçer.
 * Kamera her karede EscKameraMixin'den (Camera.alignWithEntity sonu) hesaplanır.
 */
public final class EscKamera {
	private EscKamera() {
	}

	public static final String[] STILLER = { "360", "salinan", "kapali" };

	/** Esc (ya da Esc'den açılan bir ekran) açık ve kamera dışarıda olmalı */
	private static boolean acik = false;
	/** 0 = göz (normal), 1 = tam dışarıda. Açılış ve kapanış aynı yoldan. */
	private static float ilerleme = 0f;
	private static long sonNano = 0L;
	/** Açıldığı an (360'ın dönüşü ve salınım buradan sayılır) */
	private static long acilisNano = 0L;
	/** Açıldığı andaki bakış yönü: "ön" bu */
	private static float acilisYaw = 0f;
	/** Dar yerde seçilen en açık yön (önden kaç derece sapık) */
	private static float yonOfset = 0f;
	/** Kameranın karakter çevresindeki anlık açısı (yumuşatılmış; stil değişince de kaymadan geçer) */
	private static float aci = 0f;
	/** Duvar yüzünden kısalan mesafe oranı (yumuşatılmış) */
	private static double olcek = 1.0;

	private static final float ACILIS_SN = 0.75f, KAPANIS_SN = 0.5f;
	/** 360: tam tur süresi (sn) */
	private static final float TUR_SN = 40f;
	/** Salınım: genlik (derece) ve süre (sn) */
	private static final float SALINIM = 32f, SALINIM_SN = 11f;
	/** Karakterin ekrandaki yatay yeri (-1 sol kenar, 0 orta, 1 sağ kenar) */
	private static final double SAG = 0.42;

	public static String stil() {
		String s = Ayar.get().escKamera;
		return "salinan".equals(s) || "kapali".equals(s) ? s : "360";
	}

	/** HUD ve el gizlensin mi (kamera dışarıdayken) */
	public static boolean disarida() {
		return ilerleme > 0.001f;
	}

	/** Esc menüsünün karartması çizilmesin (karakter net görünsün) */
	public static boolean arkaplanYok() {
		return acik && ilerleme > 0.001f;
	}

	private static boolean istendi(Minecraft mc) {
		if (mc.player == null || mc.level == null) return false;
		if ("kapali".equals(stil())) return false;
		if (mc.getCameraEntity() != mc.player || mc.player.isSleeping()) return false;
		Screen s = Uyum.ekran();
		if (s == null) return false;
		if (s instanceof PauseScreen ps) return Uyum.duraklatmaMenusu(ps);
		// HUD düzenlerken normal görüntü gerekir
		if (s instanceof HudDuzenleEkrani) return false;
		// Esc'den açılan ekranlarda (KCZ Menü, Ayarlar...) kamera dışarıda kalır
		return acik;
	}

	/**
	 * Vanilla kamera yerleştikten sonra çağrılır. null: dokunma (normal kamera).
	 * Dönen dizi: {x, y, z, yaw, pitch}
	 */
	/** Kaç kez çağrıldı (oyun testinde mixin çalışıyor mu diye bakılır) */
	static long cagri = 0L;

	public static double[] hesapla(Vec3 goz, float gozYaw, float gozPitch, float kismi) {
		cagri++;
		Minecraft mc = Minecraft.getInstance();
		long simdi = System.nanoTime();
		float dt = sonNano == 0L ? 0f : Math.min(0.1f, (simdi - sonNano) / 1.0e9f);
		sonNano = simdi;

		boolean istek = istendi(mc);
		if (istek && !acik) {
			acik = true;
			if (ilerleme <= 0.001f) {
				// Yeni açılış: kamera arkadan başlayıp yandan önüne döner
				acilisYaw = gozYaw;
				acilisNano = simdi;
				aci = gozYaw + 178f;
				olcek = 1.0;
				yonOfset = "salinan".equals(stil()) ? acikYon(mc, gozYaw, kismi) : 0f;
			}
		} else if (!istek) {
			acik = false;
		}
		float hedef = acik ? 1f : 0f;
		float hiz = acik ? 1f / ACILIS_SN : 1f / KAPANIS_SN;
		ilerleme = ilerleme < hedef ? Math.min(hedef, ilerleme + dt * hiz) : Math.max(hedef, ilerleme - dt * hiz);
		if (ilerleme <= 0f || mc.player == null) {
			ilerleme = 0f;
			// Açılışın ilk karesinde süre sayacı sıfırlanmamalı: yoksa geçen süre hep 0 kalır, kamera hiç çıkmaz
			if (!acik || mc.player == null) {
				acik = false;
				sonNano = 0L;
			}
			return null;
		}

		var o = mc.player;
		double boy = o.getBbHeight();
		Vec3 merkez = o.getPosition(kismi).add(0, boy * 0.55, 0);

		// Kameranın hedef açısı (karakterin etrafında, yataydan)
		float t = (simdi - acilisNano) / 1.0e9f;
		float hedefAci;
		if (!acik) {
			hedefAci = gozYaw + 178f; // kapanırken geldiği yoldan arkaya döner
		} else if ("salinan".equals(stil())) {
			hedefAci = acilisYaw + yonOfset + SALINIM * (float) Math.sin(t * Math.PI * 2 / SALINIM_SN);
		} else {
			hedefAci = acilisYaw + yonOfset + t * 360f / TUR_SN;
		}
		aci += Mth.wrapDegrees(hedefAci - aci) * (1f - (float) Math.exp(-dt * 3.2));

		// Mesafe: karakterin boyu ekranın ~%60'ı olsun (görüş açısına göre)
		double vfov = Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110));
		double mesafe = Mth.clamp(boy / (0.6 * 2 * Math.tan(vfov / 2)), 1.3, 4.5);
		float yukseklik = (float) (boy * 0.16 + ("salinan".equals(stil()) ? 0.08 * Math.sin(t * Math.PI * 2 / 14) : 0));
		Vec3 yon = yonVektoru(aci);
		Vec3 istenen = merkez.add(yon.x * mesafe, yukseklik, yon.z * mesafe);

		// Duvar: merkezden kameraya ışınlar; kısalırken hemen, açılırken yavaş
		double serbest = serbestOran(mc, merkez, istenen);
		olcek = serbest < olcek ? serbest : olcek + (serbest - olcek) * (1 - Math.exp(-dt * 2.5));
		Vec3 disari = merkez.add(istenen.subtract(merkez).scale(olcek));

		// Karaktere bak, sonra karakter sağda kalsın diye biraz sola dön
		double dx = merkez.x - disari.x, dy = merkez.y - disari.y, dz = merkez.z - disari.z;
		float bakYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float bakPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		var p = mc.getWindow();
		double oran = p.getHeight() > 0 ? p.getWidth() / (double) p.getHeight() : 16 / 9.0;
		float kayma = (float) Math.toDegrees(Math.atan(SAG * Math.tan(vfov / 2) * oran));
		bakYaw -= kayma;

		// Gözden dışarıya yumuşak geçiş (yavaş başlar, yavaş biter)
		float e = ilerleme * ilerleme * (3 - 2 * ilerleme);
		Vec3 konum = goz.lerp(disari, e);
		float yaw = gozYaw + Mth.wrapDegrees(bakYaw - gozYaw) * e;
		float pitch = Mth.lerp(e, gozPitch, bakPitch);
		return new double[] { konum.x, konum.y, konum.z, yaw, pitch };
	}

	/** Bakış yönünün (yaw) yatay birim vektörü: Minecraft'ta ileri = (-sin, 0, cos) */
	private static Vec3 yonVektoru(float yaw) {
		double r = Math.toRadians(yaw);
		return new Vec3(-Math.sin(r), 0, Math.cos(r));
	}

	/** Merkezden hedefe ne kadarı boş (0..1). Kameranın köşeleri de denenir (duvara sürtünmesin). */
	private static double serbestOran(Minecraft mc, Vec3 merkez, Vec3 hedef) {
		double uzunluk = hedef.distanceTo(merkez);
		if (uzunluk < 1e-3) return 1.0;
		double enAz = uzunluk;
		for (int i = 0; i < 8; i++) {
			double ox = ((i & 1) * 2 - 1) * 0.1, oy = ((i >> 1 & 1) * 2 - 1) * 0.1, oz = ((i >> 2 & 1) * 2 - 1) * 0.1;
			Vec3 a = merkez.add(ox, oy, oz), b = hedef.add(ox, oy, oz);
			HitResult h = mc.level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
			if (h.getType() != HitResult.Type.MISS) {
				double d = h.getLocation().distanceTo(a) - 0.2;
				if (d < enAz) enAz = d;
			}
		}
		return Mth.clamp(enAz / uzunluk, 0.12, 1.0);
	}

	/** Salınan stil: önü kapalıysa (duvar, ağaç) en açık yönü seç */
	private static float acikYon(Minecraft mc, float yaw, float kismi) {
		var o = mc.player;
		double boy = o.getBbHeight();
		Vec3 merkez = o.getPosition(kismi).add(0, boy * 0.55, 0);
		double vfov = Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110));
		double mesafe = Mth.clamp(boy / (0.6 * 2 * Math.tan(vfov / 2)), 1.3, 4.5);
		float enIyi = 0f;
		double enIyiOran = -1;
		for (float d : new float[] { 0, 35, -35, 70, -70, 110, -110, 150, -150, 180 }) {
			Vec3 yon = yonVektoru(yaw + d);
			double oran = serbestOran(mc, merkez, merkez.add(yon.x * mesafe, boy * 0.16, yon.z * mesafe));
			if (oran >= 0.9) return d;
			if (oran > enIyiOran) {
				enIyiOran = oran;
				enIyi = d;
			}
		}
		return enIyi;
	}
}
