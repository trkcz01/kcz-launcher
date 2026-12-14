package com.kcz.client.surum;

import org.joml.Matrix4f;

import com.kcz.client.KczClient;
import com.kcz.client.Kiyafet;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.LightCoordsUtil;

/** Dolaptaki kıyafetler oyuncunun üstünde (hesap Kiyafet'te). 26.x katmanı. */
final class KiyafetKatmani extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static boolean bozuk = false;

	private KiyafetKatmani(RenderLayerParent<AvatarRenderState, PlayerModel> ust) {
		super(ust);
	}

	static void baslat() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((tur, cizici, yardimci, c) -> {
			if (cizici instanceof AvatarRenderer<?> a) yardimci.register(new KiyafetKatmani(a));
		});
	}

	private static Matrix4f yer(ModelPart... zincir) {
		PoseStack p = new PoseStack();
		for (ModelPart m : zincir) m.translateAndRotate(p);
		return new Matrix4f(p.last().pose());
	}

	@Override
	public void submit(PoseStack yigin, SubmitNodeCollector toplayici, int isik, AvatarRenderState s, float yon, float egim) {
		var mc = Minecraft.getInstance();
		if (bozuk || s.isInvisible || s.isSpectator || mc.level == null || !(mc.level.getEntity(s.id) instanceof AbstractClientPlayer o)) return;
		try {
			PlayerModel m = getParentModel();
			ModelPart k = m.root();
			Matrix4f[] kemik = { yer(k, m.head), yer(k, m.body), yer(k, m.rightArm), yer(k, m.leftArm), yer(k, m.rightLeg), yer(k, m.leftLeg) };
			int kaplama = LivingEntityRenderer.getOverlayCoords(s, 0f);
			for (Kiyafet.Parca p : Kiyafet.hazirla(o, s.distanceToCameraSq, kemik, 4 + s.capeLean / 2 + s.capeFlap, s.capeLean2 / 2, s.showCape && s.skin.cape() != null, s.ageInTicks % 1f)) {
				toplayici.submitCustomGeometry(yigin, RenderTypes.entityCutoutCull(PetCizici.doku(p.model(), "")), (yer, v) -> p.model().yaz(p.kemik(),
						(x, y, z, u, w, parlak, nx, ny, nz) -> v.addVertex(yer, x, y, z).setColor(-1).setUv(u, w).setOverlay(kaplama)
								.setLight(parlak ? LightCoordsUtil.FULL_BRIGHT : isik).setNormal(yer, nx, ny, nz)));
			}
		} catch (RuntimeException e) {
			bozuk = true;
			KczClient.LOG.warn("Kıyafetler çizilemedi, bu oturumda kapatıldı", e);
		}
	}
}
