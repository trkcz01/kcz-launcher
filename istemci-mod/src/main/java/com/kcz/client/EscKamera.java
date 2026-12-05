package com.kcz.client;

import com.kcz.client.surum.Uyum;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Esc kamerası ("karakter vitrini"): Esc menüsü açıkken kamera gözden çıkıp drone gibi kavis çizerek
 * karakterin önüne süzülür. İki stil: "360" yavaşça etrafında döner (varsayılan), "salinan" önden sağa sola
 * salınır; "kapali" = normal Esc. Karakter ekranın sağında durur (menü solda).
 * Fareyle: boş yeri sürükle = çevir, tekerlek = yakın/uzak; en uzaktan bir daha uzaklaşınca harita (tepeden,
 * kuzey yukarıda). Karakterin kafası imleci takip eder, fotoğrafta objektife bakar.
 * Sadece kamera ve çizim değişir: oyuncunun gerçek bakışı ve konumu değişmez, sunucu hiçbir şey görmez.
 * Duvara girmez; dar yerde en açık yönü seçer. Harita sadece gökyüzü açıkken; sunucuda alçak ve kısa menzilli.
 * Kamera her karede EscKameraMixin'den (Camera.alignWithEntity / setup sonu) hesaplanır.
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
	/** Açıldığı an (yüzme hareketi buradan sayılır) */
	private static long acilisNano = 0L;
	/** Açıldığı andaki bakış yönü: "ön" bu */
	private static float acilisYaw = 0f;
	/** Dar yerde seçilen en açık yön (önden kaç derece sapık) */
	private static float yonOfset = 0f;
	/** Kameranın karakter çevresindeki anlık açısı (yumuşatılmış; stil değişince de kaymadan geçer) */
	private static float aci = 0f;
	/** Duvar yüzünden kısalan mesafe oranı (yumuşatılmış) */
	private static double olcek = 1.0;

	private static final float ACILIS_SN = 1.0f, KAPANIS_SN = 0.5f, HARITA_SN = 1.1f;
	/** 360: tam tur süresi (sn) */
	private static final float TUR_SN = 40f;
	/** Salınım: genlik (derece) ve süre (sn) */
	private static final float SALINIM = 32f, SALINIM_SN = 11f;
	/** Karakterin ekrandaki yatay yeri (-1 sol kenar, 0 orta, 1 sağ kenar) */
	private static final double SAG = 0.42;
	/** Tekerlek: mesafe çarpanı sınırları; en uzaktayken bir daha uzaklaşınca harita açılır */
	private static final double YAKIN_EN = 0.55, UZAK_EN = 1.8;
	/** Harita: oyuncunun en az kaç blok üstünden */
	private static final double HARITA_EN_ALCAK = 10;

	// Elle kontrol
	/** 0 yok, 1 kamerayı çeviriyor, 2 haritayı kaydırıyor */
	private static int surukle = 0;
	private static double sonFareX, sonFareY;
	/** Son elle dokunma (0 = hiç): otomatik hareket 3 sn durur, sonra yavaşça devam eder */
	private static long sonEl = 0L;
	private static float elAci = 0f, elEgim = 0f;
	private static double yakinlik = 1.0;
	/** Otomatik hareketin saati (elle dokunulunca durur) */
	private static float oto = 0f;

	// Harita
	private static boolean harita = false;
	private static float haritaIl = 0f;
	private static double haritaH = 20, haritaHedefH = 30, kaydirX = 0, kaydirZ = 0;

	// Son karenin bilgisi (kafa takibi ve harita işareti)
	private static double kamX, kamY, kamZ, oyuncuX, oyuncuY, oyuncuZ;
	private static float oyuncuYaw;
	private static float basYaw = 0f, basPitch = 0f;
	private static boolean basHazir = false;

	// Fotoğraf: 1 = panel gizli, birkaç kare sonra çekilir
	private static int foto = 0;
	private static int fotoGizliKare = 0;
	private static long fotoAn = 0L;

	// Kısa uyarı ("Burada gökyüzü kapalı")
	private static String uyari = null;
	private static long uyariAn = 0L;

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

	/** Yeni açılışta elle yapılanlar sıfırlanır */
	private static void sifirla() {
		surukle = 0;
		sonEl = 0L;
		elAci = 0f;
		elEgim = 0f;
		yakinlik = 1.0;
		oto = 0f;
		harita = false;
		haritaIl = 0f;
		kaydirX = kaydirZ = 0;
		basHazir = false;
		foto = 0;
		uyari = null;
	}

	/** Kaç kez çağrıldı (oyun testinde mixin çalışıyor mu diye bakılır) */
	static long cagri = 0L;

	/**
	 * Vanilla kamera yerleştikten sonra çağrılır. null: dokunma (normal kamera).
	 * Dönen dizi: {x, y, z, yaw, pitch}
	 */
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
				// Yeni açılış: kamera arkadan başlayıp kavis çizerek önüne döner
				sifirla();
				acilisYaw = gozYaw;
				acilisNano = simdi;
				aci = gozYaw + 178f;
				olcek = 1.0;
				yonOfset = "salinan".equals(stil()) ? acikYon(mc, gozYaw, kismi) : 0f;
			}
		} else if (!istek) {
			acik = false;
			surukle = 0;
		}
		float hedef = acik ? 1f : 0f;
		float hiz = acik ? 1f / ACILIS_SN : 1f / KAPANIS_SN;
		ilerleme = ilerleme < hedef ? Math.min(hedef, ilerleme + dt * hiz) : Math.max(hedef, ilerleme - dt * hiz);
		if (ilerleme <= 0f || mc.player == null) {
			ilerleme = 0f;
			basHazir = false;
			// Açılışın ilk karesinde süre sayacı sıfırlanmamalı: yoksa geçen süre hep 0 kalır, kamera hiç çıkmaz
			if (!acik || mc.player == null) {
				acik = false;
				sonNano = 0L;
				harita = false;
				haritaIl = 0f;
			}
			return null;
		}

		LocalPlayer o = mc.player;
		double boy = o.getBbHeight();
		Vec3 ayak = o.getPosition(kismi);
		Vec3 merkez = ayak.add(0, boy * 0.55, 0);
		float t = (simdi - acilisNano) / 1.0e9f;

		// Fare basılı tutulup sürükleniyorsa (her kare imlecin ne kadar kaydığına bakılır)
		if (surukle != 0) {
			double fx = mc.mouseHandler.xpos(), fy = mc.mouseHandler.ypos();
			surukleIs(fx - sonFareX, fy - sonFareY);
			sonFareX = fx;
			sonFareY = fy;
		}
		// Otomatik hareket: elle dokununca durur, 3 sn sonra yavaşça devam eder
		float otoHiz = sonEl == 0L ? 1f : Mth.clamp(((simdi - sonEl) / 1.0e9f - 3f) / 1.5f, 0f, 1f);
		if (surukle != 0) otoHiz = 0f;
		oto += dt * otoHiz;

		// Kameranın hedef açısı (karakterin etrafında, yataydan)
		float hedefAci;
		if (!acik) {
			hedefAci = gozYaw + 178f; // kapanırken geldiği yoldan arkaya döner
		} else if ("salinan".equals(stil())) {
			hedefAci = acilisYaw + yonOfset + elAci + SALINIM * (float) Math.sin(oto * Math.PI * 2 / SALINIM_SN);
		} else {
			hedefAci = acilisYaw + yonOfset + elAci + oto * 360f / TUR_SN;
		}
		float takip = surukle == 1 ? 14f : 3.2f;
		aci += Mth.wrapDegrees(hedefAci - aci) * (1f - (float) Math.exp(-dt * takip));

		// Mesafe ve yükseklik: karakterin boyu ekranın belli bir oranı (ayar), uzaktayken biraz yukarıdan;
		// hafifçe yukarı aşağı süzülür. Tekerlek uzaklığı, sürükleme bakış yüksekliğini değiştirir.
		double vfov = Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110));
		double mesafe = mesafe(boy, vfov);
		double yuk0 = boy * 0.16 + Math.max(0, mesafe - 2.2) * 0.12 + 0.1 * Math.sin(t * Math.PI * 2 / 9);
		double r = Math.sqrt(mesafe * mesafe + yuk0 * yuk0) * yakinlik;
		double egim = Mth.clamp(Math.atan2(yuk0, mesafe) + Math.toRadians(elEgim), -0.3, 1.35);
		Vec3 yon = yonVektoru(aci);
		Vec3 istenen = merkez.add(yon.x * r * Math.cos(egim), r * Math.sin(egim), yon.z * r * Math.cos(egim));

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
		// Fotoğrafta panel yok: karakter ortada
		float kayma = foto == 1 ? 0f : (float) Math.toDegrees(Math.atan(SAG * Math.tan(vfov / 2) * oran));
		bakYaw -= kayma;

		// Harita: tepeden, kuzey yukarıda. Kapanırken haritadan doğrudan göze iner.
		float haritaHedef = acik ? (harita ? 1f : 0f) : haritaIl;
		haritaIl = haritaIl < haritaHedef ? Math.min(haritaHedef, haritaIl + dt / HARITA_SN) : Math.max(haritaHedef, haritaIl - dt / HARITA_SN);
		if (haritaIl > 0f && mc.level != null) {
			haritaH += (haritaHedefH - haritaH) * (1 - Math.exp(-dt * 4));
			double gozY = ayak.y + o.getEyeHeight();
			double hx = ayak.x + kaydirX, hz = ayak.z + kaydirZ;
			int zemin = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(hx), Mth.floor(hz));
			Vec3 tepe = new Vec3(hx, Math.max(gozY + haritaH, zemin + 6), hz);
			float e2 = yumusak(haritaIl);
			disari = disari.lerp(tepe, e2);
			bakYaw += Mth.wrapDegrees(180f - bakYaw) * e2;
			bakPitch = Mth.lerp(e2, bakPitch, 90f);
		}

		// Gözden dışarıya: yavaş başlar, yavaş biter; açılırken drone gibi yukarı kavis çizer (tavana girmeden)
		float e = yumusak(ilerleme);
		double yay = haritaIl > 0.3f ? 0 : acik ? Math.min(2.5, 0.8 + 0.35 * mesafe) : 0.3;
		if (yay > 0) yay = Math.min(yay, yukariBos(mc, merkez, yay + 0.4) - 0.4);
		Vec3 konum = goz.lerp(disari, e).add(0, Math.max(0, yay) * Math.sin(Math.PI * e), 0);
		float yaw = gozYaw + Mth.wrapDegrees(bakYaw - gozYaw) * e;
		float pitch = Mth.lerp(e, gozPitch, bakPitch);

		kamX = konum.x;
		kamY = konum.y;
		kamZ = konum.z;
		oyuncuX = ayak.x;
		oyuncuY = ayak.y;
		oyuncuZ = ayak.z;
		oyuncuYaw = Mth.rotLerp(kismi, o.yHeadRotO, o.yHeadRot);
		basHesapla(mc, o, konum, yaw, pitch, vfov, kismi, dt, e);
		return new double[] { konum.x, konum.y, konum.z, yaw, pitch };
	}

	private static float yumusak(float x) {
		return x * x * (3 - 2 * x);
	}

	/** Karakterin kafası imlece baksın (fotoğrafta objektife). Sadece çizim: gerçek bakış değişmez. */
	private static void basHesapla(Minecraft mc, LocalPlayer o, Vec3 kam, float yaw, float pitch, double vfov, float kismi, float dt, float e) {
		float govde = Mth.rotLerp(kismi, o.yBodyRotO, o.yBodyRot);
		float gercekYaw = Mth.wrapDegrees(Mth.rotLerp(kismi, o.yHeadRotO, o.yHeadRot) - govde);
		float gercekPitch = Mth.lerp(kismi, o.xRotO, o.getXRot());
		Vec3 bas = o.getPosition(kismi).add(0, o.getEyeHeight(), 0);
		Vec3 hedef;
		if (foto == 1) {
			hedef = kam;
		} else {
			var p = mc.getWindow();
			int sw = p.getScreenWidth(), sh = p.getScreenHeight();
			if (sw <= 0 || sh <= 0) return;
			double nx = mc.mouseHandler.xpos() / sw * 2 - 1, ny = 1 - mc.mouseHandler.ypos() / sh * 2;
			double ty = Math.tan(vfov / 2), tx = ty * sw / (double) sh;
			double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
			Vec3 ileri = new Vec3(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr));
			Vec3 sag = new Vec3(-Math.cos(yr), 0, -Math.sin(yr));
			Vec3 ust = sag.cross(ileri);
			Vec3 isin = ileri.add(sag.scale(nx * tx)).add(ust.scale(ny * ty)).normalize();
			hedef = kam.add(isin.scale(kam.distanceTo(bas)));
		}
		Vec3 d = hedef.subtract(bas);
		float hYaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float hPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
		float goreli = Mth.clamp(Mth.wrapDegrees(hYaw - govde), -70f, 70f);
		hPitch = Mth.clamp(hPitch, -45f, 45f);
		// Açılırken ve kapanırken gerçek bakıştan yumuşak geçiş
		goreli = gercekYaw + Mth.wrapDegrees(goreli - gercekYaw) * e;
		hPitch = Mth.lerp(e, gercekPitch, hPitch);
		if (!basHazir || foto == 1) {
			basYaw = goreli;
			basPitch = hPitch;
			basHazir = true;
		} else {
			float k = 1 - (float) Math.exp(-dt * 9);
			basYaw += Mth.wrapDegrees(goreli - basYaw) * k;
			basPitch += (hPitch - basPitch) * k;
		}
	}

	/** Model çizilirken: bu varlığın kafası imleci takip etsin mi (sadece kendi karakterin, kamera dışarıdayken) */
	public static boolean basTakip(LivingEntity v) {
		return basHazir && ilerleme > 0.001f && v == Minecraft.getInstance().player;
	}

	/** Kafanın gövdeye göre yatay açısı (derece) */
	public static float basYaw() {
		return basYaw;
	}

	/** Kafanın yukarı/aşağı açısı (derece) */
	public static float basPitch() {
		return basPitch;
	}

	// ---- Fare ve tekerlek (MouseHandlerMixin'den) ----

	/** Esc menüsü açık ve kamera dışarıda mı (fareyle oynanabilir) */
	private static boolean kontrol(Minecraft mc) {
		return acik && ilerleme >= 0.6f && foto == 0 && mc.player != null && Uyum.ekran() instanceof PauseScreen;
	}

	/** İmleç Esc panelinin ya da bir düğmenin üstünde mi */
	private static boolean fareUstunde(Minecraft mc) {
		var p = mc.getWindow();
		double gx = mc.mouseHandler.xpos() * p.getGuiScaledWidth() / Math.max(1, p.getScreenWidth());
		double gy = mc.mouseHandler.ypos() * p.getGuiScaledHeight() / Math.max(1, p.getScreenHeight());
		return Uyum.ekran() instanceof PauseScreen ps && EscTema.fareUstunde(ps, gx, gy);
	}

	/** Fare tuşu. true: olay bizde kaldı (ekrana gitmez). tus 0 sol, 1 sağ; eylem 1 bas, 0 bırak. */
	public static boolean fareTusu(int tus, int eylem) {
		Minecraft mc = Minecraft.getInstance();
		if (!kontrol(mc)) {
			surukle = 0;
			return false;
		}
		if (tus == 0 && eylem == 1) {
			if (!harita && fareUstunde(mc)) return false;
			surukle = harita ? 2 : 1;
			sonFareX = mc.mouseHandler.xpos();
			sonFareY = mc.mouseHandler.ypos();
			sonEl = System.nanoTime();
			return true;
		}
		if (tus == 0 && eylem == 0 && surukle != 0) {
			surukle = 0;
			sonEl = System.nanoTime();
			return true;
		}
		if (tus == 1 && eylem == 1 && harita) {
			haritaKapat();
			return true;
		}
		return false;
	}

	/** Tekerlek. true: olay bizde kaldı. dikey > 0 yaklaş, < 0 uzaklaş. */
	public static boolean tekerlek(double dikey) {
		Minecraft mc = Minecraft.getInstance();
		if (dikey == 0 || !kontrol(mc)) return false;
		if (!harita && fareUstunde(mc)) return false;
		tekerlekIs(dikey > 0 ? 1 : -1);
		return true;
	}

	static void tekerlekIs(int yon) {
		sonEl = System.nanoTime();
		if (harita) {
			if (yon > 0) {
				if (haritaHedefH <= HARITA_EN_ALCAK + 0.01) haritaKapat();
				else haritaHedefH = Math.max(HARITA_EN_ALCAK, haritaHedefH / 1.25);
			} else {
				haritaHedefH = Math.min(haritaEnYuksek(Minecraft.getInstance()), haritaHedefH * 1.25);
			}
		} else if (yon > 0) {
			yakinlik = Math.max(YAKIN_EN, yakinlik / 1.12);
		} else if (yakinlik >= UZAK_EN - 1e-6) {
			haritaAc();
		} else {
			yakinlik = Math.min(UZAK_EN, yakinlik * 1.12);
		}
	}

	/** Sürükleme (pencere pikseli): kamerayı çevirir ya da haritayı kaydırır */
	static void surukleIs(double dx, double dy) {
		if (dx == 0 && dy == 0) return;
		sonEl = System.nanoTime();
		Minecraft mc = Minecraft.getInstance();
		if (harita) {
			// Tutup çekmek gibi: sağa çekince harita sağa kayar (kamera batıya gider)
			int sh = Math.max(1, mc.getWindow().getScreenHeight());
			double vfov = Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110));
			double blokPiksel = 2 * haritaH * Math.tan(vfov / 2) / sh;
			kaydirX -= dx * blokPiksel;
			kaydirZ -= dy * blokPiksel;
			double en = kaydirEn(mc), u = Math.sqrt(kaydirX * kaydirX + kaydirZ * kaydirZ);
			if (u > en) {
				kaydirX *= en / u;
				kaydirZ *= en / u;
			}
		} else {
			// Sağa çekince kamera karakterin etrafında sola gider (karakter sağa döner); aşağı çekince yukarıdan bakar
			elAci += (float) dx * 0.25f;
			elEgim = Mth.clamp(elEgim + (float) dy * 0.2f, -25f, 70f);
		}
	}

	// ---- Harita ----

	/** Harita açılabilir mi: karakterin üstü açık gökyüzü (mağara, ev içi, Nether olmaz) */
	public static boolean haritaUygun() {
		Minecraft mc = Minecraft.getInstance();
		var o = mc.player;
		return o != null && mc.level != null && mc.level.canSeeSky(BlockPos.containing(o.getX(), o.getEyeY(), o.getZ()));
	}

	/** Tek oyunculuda görüş mesafesi kadar yükseğe çıkar; sunucuda alçak kalır (freecam gibi olmasın) */
	private static double haritaEnYuksek(Minecraft mc) {
		return mc.isLocalServer() ? Mth.clamp(mc.options.renderDistance().get() * 16 * 0.6, 30, 128) : 28;
	}

	/** Haritanın karakterden en fazla ne kadar kaydırılabileceği (blok) */
	private static double kaydirEn(Minecraft mc) {
		return mc.isLocalServer() ? Mth.clamp(mc.options.renderDistance().get() * 16 * 0.5, 16, 96) : 12;
	}

	public static void haritaAc() {
		Minecraft mc = Minecraft.getInstance();
		if (!haritaUygun()) {
			uyar(Dil.t("Burada gökyüzü kapalı · açık bir yere çık"));
			return;
		}
		if (!harita) {
			harita = true;
			kaydirX = kaydirZ = 0;
			haritaHedefH = Math.min(haritaEnYuksek(mc), mc.isLocalServer() ? 40 : 22);
			if (haritaIl <= 0f) haritaH = haritaHedefH * 0.5;
		}
		sonEl = System.nanoTime();
	}

	public static void haritaKapat() {
		harita = false;
		surukle = 0;
		sonEl = System.nanoTime();
	}

	/** Esc panelindeki "Harita" düğmesi */
	public static void haritaDugmesi() {
		if (harita) haritaKapat();
		else haritaAc();
	}

	/** Haritanın ne kadar açık olduğu (0 karakter, 1 tam harita; yumuşatılmış) */
	public static float haritaGorunur() {
		return yumusak(haritaIl);
	}

	/** Karakterin haritadaki yeri {x, y, bakış yaw} (GUI pikseli); tam haritada değilse null */
	public static float[] haritaIsareti(int gw, int gh) {
		if (haritaIl < 0.95f || gw <= 0 || gh <= 0) return null;
		Minecraft mc = Minecraft.getInstance();
		double derinlik = kamY - (oyuncuY + 0.9);
		if (derinlik < 1) return null;
		double ty = Math.tan(Math.toRadians(Mth.clamp(mc.options.fov().get(), 30, 110)) / 2), tx = ty * gw / (double) gh;
		double nx = (oyuncuX - kamX) / (derinlik * tx), ny = -(oyuncuZ - kamZ) / (derinlik * ty);
		return new float[] { (float) ((nx + 1) / 2 * gw), (float) ((1 - ny) / 2 * gh), oyuncuYaw };
	}

	/** Harita alt yazısı için: {x, y, z, kaç blok yukarıdan} */
	public static int[] haritaBilgi() {
		return new int[] { Mth.floor(oyuncuX), Mth.floor(oyuncuY), Mth.floor(oyuncuZ), (int) Math.round(kamY - oyuncuY) };
	}

	// ---- Fotoğraf ----

	/** Esc panelindeki "Fotoğraf" düğmesi: panel gizlenir, karakter objektife bakar, fotoğraf çekilir */
	public static void fotoCek() {
		if (foto == 0 && disarida()) {
			foto = 1;
			fotoGizliKare = 0;
		}
	}

	/** Fotoğraf için panel gizli mi */
	public static boolean fotoGizli() {
		return foto == 1;
	}

	/** Panel gizliyken her kare çağrılır (birkaç temiz kare çizilince çekilir) */
	static void fotoKaresi() {
		if (foto == 1) fotoGizliKare++;
	}

	/** Her tick: bekleyen fotoğrafı çek (son çizilen kare panelsiz) */
	public static void tik(Minecraft mc) {
		if (foto != 1) return;
		if (!(Uyum.ekran() instanceof PauseScreen) || mc.player == null) {
			foto = 0;
			return;
		}
		if (fotoGizliKare < 2) return;
		foto = 0;
		Screenshot.grab(mc.gameDirectory, Uyum.anaHedef(mc), m -> KczClient.LOG.info("KCZ Esc fotoğrafı: {}", m.getString()));
		fotoAn = System.currentTimeMillis();
	}

	/** Fotoğraftan hemen sonra beyaz parlama (1 → 0) */
	public static float flas() {
		long g = System.currentTimeMillis() - fotoAn;
		return fotoAn == 0 || g > 300 ? 0f : 1f - g / 300f;
	}

	/** Fotoğraf çekileli kısa süre oldu mu ("Fotoğraf kaydedildi" yazısı) */
	public static boolean fotoYeni() {
		return fotoAn != 0 && System.currentTimeMillis() - fotoAn < 2500;
	}

	// ---- Uyarı ve ipucu ----

	private static void uyar(String s) {
		uyari = s;
		uyariAn = System.currentTimeMillis();
	}

	/** Gösterilecek kısa uyarı (yoksa null) */
	public static String uyari() {
		return uyari != null && System.currentTimeMillis() - uyariAn < 2500 ? uyari : null;
	}

	/** "Sürükle: çevir..." ipucunun görünürlüğü: açıldıktan 1,2 sn sonra çıkar, 6 sn'de kaybolur; dokununca hiç */
	public static float ipucu() {
		if (!acik || sonEl != 0L || ilerleme < 1f) return 0f;
		float t = (System.nanoTime() - acilisNano) / 1.0e9f;
		if (t < 1.2f || t > 6.5f) return 0f;
		return Math.min(1f, Math.min((t - 1.2f) / 0.4f, (6.5f - t) / 0.6f));
	}

	// ---- Yardımcılar ----

	/** Karakterin boyu ekran yüksekliğinin bu kadarı olsun: yakın %60, orta %42, uzak %30 */
	private static double mesafe(double boy, double vfov) {
		String u = Ayar.get().escUzaklik;
		double oran = "yakin".equals(u) ? 0.6 : "uzak".equals(u) ? 0.3 : 0.42;
		return Mth.clamp(boy / (oran * 2 * Math.tan(vfov / 2)), 1.3, 7.0);
	}

	/** Bakış yönünün (yaw) yatay birim vektörü: Minecraft'ta ileri = (-sin, 0, cos) */
	private static Vec3 yonVektoru(float yaw) {
		double r = Math.toRadians(yaw);
		return new Vec3(-Math.sin(r), 0, Math.cos(r));
	}

	/** Merkezden yukarı ne kadar boş (en fazla uzunluk kadar) */
	private static double yukariBos(Minecraft mc, Vec3 merkez, double uzunluk) {
		HitResult h = mc.level.clip(new ClipContext(merkez, merkez.add(0, uzunluk, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		return h.getType() == HitResult.Type.MISS ? uzunluk : h.getLocation().distanceTo(merkez);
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
		double mesafe = mesafe(boy, vfov);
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
