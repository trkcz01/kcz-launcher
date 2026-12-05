package com.kcz.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;

/**
 * Güçlü sistem ekran efektleri, 1.21.1 / 1.20.1 (26.x'te PostEfektMixin oyunun yeni efekt sistemini kullanır).
 * Dünya çizildikten hemen sonra, arayüzden önce uygulanır. Zincirler assets/kcz-client/shaders/post/,
 * programlar assets/minecraft/shaders/program/kcz_* (efekt-uret.mjs üretir).
 */
public final class EskiEfekt {
	private EskiEfekt() {
	}

	private static final Map<String, PostChain> ZINCIR = new HashMap<>();
	/** Yüklenemeyen efektler: bir daha denenmez (her karede hata yazmasın), diğerleri çalışır */
	private static final Set<String> BOZUK = new HashSet<>();
	private static int sonGen = -1, sonYuk = -1;
	private static boolean dinleyici = false;

	/** GameRenderer.render içinde renderLevel'dan hemen sonra (sürüm mixin'i çağırır) */
	public static void uygula() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		if (!(Performans.efektBulanik || Performans.efektKenar || Performans.efektRenk || Performans.efektKeskin)) return;
		dinleyiciKur();
		RenderTarget ana = mc.getMainRenderTarget();
		if (ana.width != sonGen || ana.height != sonYuk) {
			sonGen = ana.width;
			sonYuk = ana.height;
			for (PostChain z : ZINCIR.values()) z.resize(sonGen, sonYuk);
		}
		RenderSystem.disableBlend();
		RenderSystem.disableDepthTest();
		RenderSystem.resetTextureMatrix();
		if (Performans.efektBulanik) isle(mc, ana, Performans.EFEKT_BULANIK);
		if (Performans.efektKenar) isle(mc, ana, Performans.EFEKT_KENAR);
		if (Performans.efektRenk) isle(mc, ana, Performans.EFEKT_RENK);
		if (Performans.efektKeskin) isle(mc, ana, Performans.EFEKT_KESKIN);
		ana.bindWrite(true);
	}

	private static void isle(Minecraft mc, RenderTarget ana, String ad) {
		if (BOZUK.contains(ad)) return;
		try {
			PostChain z = ZINCIR.get(ad);
			if (z == null) {
				ResourceLocation id = ResourceLocation.tryBuild(KczClient.ID, "shaders/post/" + ad + ".json");
				z = new PostChain(mc.getTextureManager(), mc.getResourceManager(), ana, id);
				z.resize(ana.width, ana.height);
				ZINCIR.put(ad, z);
			}
			z.process(0f);
		} catch (Throwable t) {
			BOZUK.add(ad);
			KczClient.LOG.warn("KCZ ekran efekti çalışmadı ({}): {}", ad, t.toString());
		}
	}

	/** Doku paketi değişince / F3+T: zincirler eski gölgelendiricileri tutmasın, yeniden kurulsun */
	private static void dinleyiciKur() {
		if (dinleyici) return;
		dinleyici = true;
		ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
			@Override
			public ResourceLocation getFabricId() {
				return ResourceLocation.tryBuild(KczClient.ID, "ekran_efektleri");
			}

			@Override
			public void onResourceManagerReload(ResourceManager rm) {
				for (PostChain z : ZINCIR.values()) z.close();
				ZINCIR.clear();
				BOZUK.clear();
			}
		});
	}
}
