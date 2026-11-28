package com.kcz.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.kcz.client.mixin.PostChainErisim;
import com.kcz.client.mixin.PostPassErisim;
import com.kcz.client.shader.ShaderTampon;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * KCZ Shader: Iris ve Sodium olmadan, oyunun kendi ekran efekti sistemiyle çalışan shader'lar.
 * Dünya çizildikten hemen sonra (el ve arayüzden önce) uygulanır: bloom, ortam gölgesi,
 * güneş huzmeleri, pus, alan derinliği, renk ayarı ve keskinlik.
 *
 * Shader kodları assets/kcz-client/shaders/post, zincirler assets/kcz-client/post_effect
 * (node istemci-mod/shader-uret.mjs üretir). Her karede güneşin ekrandaki yeri, kamera,
 * hava ve seçili paketin ayarları KczDurum bloğuna yazılır.
 */
public final class Shader {
	private Shader() {
	}

	/**
	 * Bir shader paketi. Ayarlar sırasıyla: bloom, ortam gölgesi, güneş huzmesi, alan derinliği,
	 * doygunluk, kontrast, sıcaklık, kenar kararması, pozlama, pus, gren, keskinlik,
	 * gölge tonu (r, g, b), siyah noktası, aydınlık tonu (r, g, b), canlılık.
	 */
	public record Paket(String id, String ad, String aciklama, String zincir, float[] d) {
		/** Açıklama seçili dilde (tablo dil yüklenmeden kurulduğu için çeviri burada) */
		public String aciklamaDilde() {
			return Dil.t(aciklama);
		}
	}

	public static final Paket[] PAKETLER = {
			new Paket("hafif", "KCZ Hafif", "Zayıf bilgisayar · bloom ve renk", "kcz_hafif", new float[] {
					0.35f, 0, 0, 0, 1.12f, 1.05f, 0.08f, 0.22f, 1.0f, 0, 0, 0.25f, 1, 1, 1, 0.005f, 1, 1, 1, 0.25f }),
			new Paket("canli", "KCZ Canlı", "Parlak renkler, güneş huzmesi", "kcz_tam", new float[] {
					0.55f, 0.6f, 0.85f, 0, 1.22f, 1.07f, 0.14f, 0.28f, 1.02f, 0.22f, 0, 0.3f, 0.98f, 0.99f, 1.03f, 0.01f, 1.02f, 1.0f, 0.97f, 0.3f }),
			new Paket("gercekci", "KCZ Gerçekçi", "Derin gölgeler, pus, doğal renk", "kcz_tam", new float[] {
					0.42f, 0.95f, 1.0f, 0, 1.04f, 1.12f, 0.05f, 0.36f, 0.98f, 0.5f, 0.06f, 0.35f, 0.96f, 0.98f, 1.04f, 0.02f, 1.04f, 1.0f, 0.95f, 0.12f }),
			new Paket("sinematik", "KCZ Sinematik", "Alan derinliği, film tonu, gren", "kcz_sinema", new float[] {
					0.5f, 0.75f, 0.95f, 1.0f, 0.96f, 1.16f, 0.06f, 0.55f, 1.0f, 0.38f, 0.32f, 0.15f, 0.9f, 1.0f, 1.08f, 0.03f, 1.08f, 1.0f, 0.88f, 0.1f }),
			new Paket("masal", "KCZ Masal", "Yumuşak ışıltı, pastel renkler", "kcz_tam", new float[] {
					0.95f, 0.45f, 1.0f, 0, 1.14f, 0.95f, 0.16f, 0.22f, 1.05f, 0.32f, 0, 0, 1.02f, 0.98f, 1.06f, 0, 1.03f, 1.0f, 1.0f, 0.35f }),
			new Paket("nostalji", "KCZ Nostalji", "Eski fotoğraf: sıcak, soluk, grenli", "kcz_hafif", new float[] {
					0.3f, 0, 0, 0, 0.82f, 0.9f, 0.9f, 0.5f, 1.03f, 0, 0.4f, 0.1f, 1.06f, 1.0f, 0.88f, -0.06f, 1.1f, 1.02f, 0.8f, 0 }) };

	public static Paket bul(String id) {
		for (Paket p : PAKETLER) {
			if (p.id.equals(id)) return p;
		}
		return PAKETLER[1];
	}

	/** Menüde gösterilecek durum (ör. yüklenemedi) */
	public static volatile String hata = null;

	/** 10 vec4 (kcz_durum.glsl ile aynı) */
	private static final int BOYUT = 10 * 16;
	private static final ByteBuffer VERI = ByteBuffer.allocateDirect(BOYUT).order(ByteOrder.nativeOrder());
	private static final String BLOK = "KczDurum";
	private static final float DERECE = (float) (Math.PI / 180.0);

	private static boolean kapandi = false;
	/** Yüklenemeyen zincir (kayda bir kere yazılsın) */
	private static String hataZincir = null;
	/** Oyunun çizimi bize en son ne zaman uğradı (kanca bağlanmadıysa menüde söylenir) */
	private static volatile long sonCagri = 0;
	private static long sonZaman = 0;
	// Yumuşak geçen değerler (mağaraya girince huzmeler bir anda kesilmesin)
	private static float gozIsik = 1f;
	private static float gunesGorunur = 0f;

	/** Oyun çizerken çağrılır (ShaderMixin): dünya hazır, el ve arayüz henüz çizilmedi */
	public static void uygula(Minecraft mc, RenderTarget ana, GraphicsResourceAllocator havuz) {
		sonCagri = System.currentTimeMillis();
		Ayar a = Ayar.get();
		if (!a.shader || kapandi || mc.level == null || mc.player == null) return;
		Paket p = bul(a.shaderPaketi);
		Identifier id = KczClient.id(p.zincir);
		try {
			PostChain zincir = mc.getShaderManager().getPostChain(id, LevelTargetBundle.MAIN_TARGETS);
			if (zincir == null) {
				if (!p.zincir.equals(hataZincir)) KczClient.LOG.warn("KCZ Shader yüklenemedi: {} (ayrıntı oyun kaydında)", id);
				hataZincir = p.zincir;
				hata = Dil.t("yüklenemedi");
				return;
			}
			hataZincir = null;
			doldur(mc, p, ana);
			List<?> gecisler = ((PostChainErisim) zincir).kczGecisler();
			for (Object g : gecisler) {
				Map<String, Object> u = ((PostPassErisim) g).kczUniformlar();
				Object tampon = u.get(BLOK);
				if (tampon == null) continue;
				tampon = ShaderTampon.hazirla(u, BLOK, tampon, BOYUT);
				VERI.rewind();
				ShaderTampon.yaz(tampon, VERI);
			}
			zincir.process(ana, havuz);
			hata = null;
		} catch (Throwable t) {
			// Bir daha denenmesin: her karede hata yazmasın, oyun bozulmasın
			kapandi = true;
			hata = Dil.t("çalışmadı");
			KczClient.LOG.warn("KCZ Shader kapatıldı ({}): {}", id, t.toString());
		}
	}

	private static void doldur(Minecraft mc, Paket p, RenderTarget ana) {
		CameraRenderState k = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		long simdi = System.nanoTime();
		float dt = sonZaman == 0 ? 0.016f : Math.min(0.25f, (simdi - sonZaman) / 1e9f);
		sonZaman = simdi;

		Matrix4f proj = k != null && k.projectionMatrix != null ? k.projectionMatrix : null;
		float yakin = 0.05f;
		float uzak = k != null && k.depthFar > 1 ? k.depthFar : mc.options.renderDistance().get() * 64f;
		float tanYari = 0.7f, enBoy = (float) ana.width / Math.max(1, ana.height);
		if (proj != null && proj.m11() != 0 && proj.m00() != 0) {
			tanYari = 1f / proj.m11();
			enBoy = proj.m11() / proj.m00();
		}

		// Güneş: gökyüzü çiziminde Y -90°, sonra X güneş açısı kadar döner; güneş +Y'de
		float aci = 0;
		try {
			Float f = mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, pt);
			if (f != null) aci = f * DERECE;
		} catch (Throwable ignored) {
		}
		float gx = (float) -Math.sin(aci), gy = (float) Math.cos(aci);
		float ux = 0.5f, uy = 0.8f, gorunur = 0f;
		if (k != null && k.viewRotationMatrix != null && proj != null) {
			Vector4f v = new Vector4f(gx * 100f, gy * 100f, 0f, 1f);
			k.viewRotationMatrix.transform(v);
			proj.transform(v);
			if (v.w > 0.0001f) {
				float nx = v.x / v.w, ny = v.y / v.w;
				ux = nx * 0.5f + 0.5f;
				uy = ny * 0.5f + 0.5f;
				gorunur = 1f - yumusak(1.0f, 1.7f, Math.max(Math.abs(nx), Math.abs(ny)));
			}
		}
		gunesGorunur += (gorunur - gunesGorunur) * Math.min(1f, dt * 12f);

		Level l = mc.level;
		float yagmur = l.getRainLevel(pt), firtina = l.getThunderLevel(pt);
		BlockPos goz = BlockPos.containing(mc.gameRenderer.mainCamera().position());
		float hedefIsik = l.getBrightness(LightLayer.SKY, goz) / 15f;
		gozIsik += (hedefIsik - gozIsik) * Math.min(1f, dt * 1.5f);
		float sivi = 0;
		if (k != null && k.fogType != null) {
			switch (k.fogType.name()) {
				case "WATER" -> sivi = 1;
				case "LAVA" -> sivi = 2;
				case "POWDER_SNOW" -> sivi = 3;
				default -> sivi = 0;
			}
		}
		float boyut = Level.NETHER.equals(l.dimension()) ? 1 : Level.END.equals(l.dimension()) ? 2 : 0;
		float sr = 0.7f, sg = 0.8f, sb = 1f;
		if (k != null && k.fogData != null && k.fogData.color != null) {
			sr = k.fogData.color.x();
			sg = k.fogData.color.y();
			sb = k.fogData.color.z();
		}
		float[] d = p.d;
		float saniye = (float) ((simdi / 1_000_000L) % 1_000_000L) / 1000f;

		VERI.clear();
		vec4(yakin, uzak, tanYari, enBoy);
		vec4(ux, uy, gunesGorunur, gy);
		vec4(yagmur, firtina, gozIsik, sivi);
		vec4(sr, sg, sb, boyut);
		vec4(d[0], d[1], d[2], d[3]);
		vec4(d[4], d[5], d[6], d[7]);
		vec4(d[8], d[9], d[10], d[11]);
		vec4(d[12], d[13], d[14], d[15]);
		vec4(d[16], d[17], d[18], d[19]);
		vec4(saniye, 0, 0, 0);
		VERI.flip();
	}

	private static void vec4(float x, float y, float z, float w) {
		VERI.putFloat(x).putFloat(y).putFloat(z).putFloat(w);
	}

	private static float yumusak(float a, float b, float x) {
		float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
		return t * t * (3f - 2f * t);
	}

	/** Menüde paket değişince ya da açılınca: hata varsa bir daha dene */
	public static void yenidenDene() {
		kapandi = false;
		hata = null;
		hataZincir = null;
	}

	/** Menüde gösterilecek sorun (yoksa null) */
	public static String sorun(Minecraft mc) {
		if (hata != null) return Dil.t("Shader ") + hata;
		// Dünya açık, shader açık ama çizim kancası hiç çağrılmıyor: bu sürümde bağlanamadı
		if (Ayar.get().shader && mc.level != null && sonCagri != 0 && System.currentTimeMillis() - sonCagri > 3000)
			return Dil.t("Shader bu sürümde bağlanamadı");
		if (Ayar.get().shader && mc.level != null && sonCagri == 0) return Dil.t("Shader bu sürümde bağlanamadı");
		return null;
	}
}
