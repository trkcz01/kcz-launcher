package com.kcz.client.surum;

import java.util.LinkedHashMap;
import java.util.Map;

import com.kcz.client.KczClient;
import com.kcz.client.PetModel;
import com.kcz.client.Petler;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;

/** Petleri dünyaya çizer (hesap Petler'de). 26.x katmanı. */
public final class PetCizici {
	private PetCizici() {
	}

	private static boolean bozuk = false;
	/** Pet + renk -> doku; en eskisi silinir */
	private static final Map<String, Doku> DOKULAR = new LinkedHashMap<>(16, 0.75f, true);

	public static void baslat() {
		KiyafetKatmani.baslat();
		LevelRenderEvents.COLLECT_SUBMITS.register(c -> {
			if (bozuk) return;
			try {
				var mc = Minecraft.getInstance();
				var kamera = c.levelState().cameraRenderState.pos;
				float kt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
				for (Petler.Cizim p : Petler.hazirla(kamera.x, kamera.y, kamera.z, kt, c.gameRenderer().mainCamera().isDetached())) {
					Identifier doku = p.model().skinli ? p.sahip().getSkin().body().texturePath() : doku(p.model(), p.renk());
					c.submitNodeCollector().submitCustomGeometry(c.poseStack(), RenderTypes.entityCutoutCull(doku), (yer, v) -> p.model().yaz(p.kemik(),
							(x, y, z, u, w, parlak, nx, ny, nz) -> v.addVertex(yer, x, y, z).setColor(-1).setUv(u, w).setOverlay(OverlayTexture.NO_OVERLAY)
									.setLight(parlak ? LightCoordsUtil.FULL_BRIGHT : p.isik()).setNormal(yer, nx, ny, nz)));
				}
				// Adı ve "z z z": oyunun kendi isim etiketiyle (o yarım blok yukarı koyar, geri alınır) (kameraya döner, arkasında yarı saydam zemin)
				var ps = c.poseStack();
				for (Petler.Yazi y : Petler.yazilar()) {
					ps.pushPose();
					ps.translate(y.x(), y.y(), y.z());
					for (int i = y.satirlar().size() - 1, s = 0; i >= 0; i--, s++)
						c.submitNodeCollector().submitNameTag(ps, new Vec3(0, s * 0.26 - 0.5, 0), 0, Component.literal(y.satirlar().get(i)), false, y.isik(), c.levelState().cameraRenderState);
					ps.popPose();
				}
			} catch (RuntimeException e) {
				// Görüntü süsü oyunu düşürmesin: bir kez yaz, bu oturumda kapat
				bozuk = true;
				KczClient.LOG.warn("Petler çizilemedi, bu oturumda kapatıldı", e);
			}
		});
	}

	public static int isik(Level dunya, BlockPos yer) {
		return LightCoordsUtil.getLightCoords(dunya, yer);
	}

	static Identifier doku(PetModel m, String renk) {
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
