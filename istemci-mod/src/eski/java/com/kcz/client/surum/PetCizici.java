package com.kcz.client.surum;

import java.util.LinkedHashMap;
import java.util.Map;

import com.kcz.client.KczClient;
import com.kcz.client.PetModel;
import com.kcz.client.Petler;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Petleri dünyaya çizer (hesap Petler'de). Eski sürümler katmanı; köşe yazımı sürüme göre PetSurum'da. */
public final class PetCizici {
	private PetCizici() {
	}

	static final int PARLAK = 0xF000F0;
	private static boolean bozuk = false;
	/** Pet + renk -> doku; en eskisi silinir */
	private static final Map<String, Doku> DOKULAR = new LinkedHashMap<>(16, 0.75f, true);

	public static void baslat() {
		KiyafetKatmani.baslat();
		WorldRenderEvents.AFTER_ENTITIES.register(c -> {
			if (bozuk || c.consumers() == null || c.matrixStack() == null) return;
			try {
				var kamera = c.camera().getPosition();
				var yer = c.matrixStack().last();
				for (Petler.Cizim p : Petler.hazirla(kamera.x, kamera.y, kamera.z, PetSurum.kismi(c), c.camera().isDetached())) {
					ResourceLocation doku = p.model().skinli ? PetSurum.skin(p.sahip()) : doku(p.model(), p.renk());
					var v = c.consumers().getBuffer(RenderType.entityCutout(doku));
					p.model().yaz(p.kemik(), (x, y, z, u, w, parlak, nx, ny, nz) -> PetSurum.kose(v, yer, x, y, z, u, w, OverlayTexture.NO_OVERLAY, parlak ? PARLAK : p.isik(), nx, ny, nz));
				}
				// Adı ve "z z z": kameraya dönük, arkasında yarı saydam zemin (oyunun isim etiketi gibi)
				var font = net.minecraft.client.Minecraft.getInstance().font;
				var ps = c.matrixStack();
				for (Petler.Yazi y : Petler.yazilar()) {
					for (int i = y.satirlar().size() - 1, s = 0; i >= 0; i--, s++) {
						String yazi = y.satirlar().get(i);
						ps.pushPose();
						ps.translate(y.x(), y.y() + s * 0.26, y.z());
						ps.mulPose(c.camera().rotation());
						ps.scale(PetSurum.ETIKET_X, -0.025f, 0.025f);
						font.drawInBatch(yazi, -font.width(yazi) / 2f, 0, 0xFFFFFFFF, false, ps.last().pose(), c.consumers(), net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x40000000, y.isik());
						ps.popPose();
					}
				}
			} catch (RuntimeException e) {
				// Görüntü süsü oyunu düşürmesin: bir kez yaz, bu oturumda kapat
				bozuk = true;
				KczClient.LOG.warn("Petler çizilemedi, bu oturumda kapatıldı", e);
			}
		});
	}

	public static int isik(Level dunya, BlockPos yer) {
		return LevelRenderer.getLightColor(dunya, yer);
	}

	static ResourceLocation doku(PetModel m, String renk) {
		String ad = "pet/" + m.id.replace('@', '_') + (renk.isEmpty() ? "" : "_" + renk.substring(1));
		Doku d = DOKULAR.get(ad);
		if (d == null) {
			int[] p = m.doku(renk);
			NativeImage r = new NativeImage(m.en, m.boy, true);
			for (int i = 0; i < p.length; i++) Doku.piksel(r, i % m.en, i / m.en, p[i]);
			d = new Doku(ad);
			d.yukle(r, "KCZ " + ad);
			DOKULAR.put(ad, d);
			if (DOKULAR.size() > 160) {
				var ilk = DOKULAR.entrySet().iterator();
				ilk.next().getValue().birak();
				ilk.remove();
			}
		}
		return d.id();
	}
}
