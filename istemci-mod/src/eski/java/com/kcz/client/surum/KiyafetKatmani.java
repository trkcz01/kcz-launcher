package com.kcz.client.surum;

import org.joml.Matrix4f;

import com.kcz.client.KczClient;
import com.kcz.client.Kiyafet;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;

/** Dolaptaki kıyafetler oyuncunun üstünde (hesap Kiyafet'te). Eski sürümler katmanı. */
final class KiyafetKatmani extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	private static boolean bozuk = false;

	private KiyafetKatmani(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> ust) {
		super(ust);
	}

	static void baslat() {
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((tur, cizici, yardimci, c) -> {
			if (cizici instanceof PlayerRenderer p) yardimci.register(new KiyafetKatmani(p));
		});
	}

	private static Matrix4f yer(ModelPart m) {
		PoseStack p = new PoseStack();
		m.translateAndRotate(p);
		return new Matrix4f(p.last().pose());
	}

	@Override
	public void render(PoseStack yigin, MultiBufferSource tampon, int isik, AbstractClientPlayer o, float adim, float adimBoyu, float kt, float yas, float yon, float egim) {
		if (bozuk || o.isInvisible() || o.isSpectator()) return;
		try {
			var m = getParentModel();
			Matrix4f[] kemik = { yer(m.head), yer(m.body), yer(m.rightArm), yer(m.leftArm), yer(m.rightLeg), yer(m.leftLeg) };
			// Pelerinin savrulması: oyunun kendi pelerin hesabı (CapeLayer)
			double dx = Mth.lerp(kt, o.xCloakO, o.xCloak) - Mth.lerp(kt, o.xo, o.getX()), dy = Mth.lerp(kt, o.yCloakO, o.yCloak) - Mth.lerp(kt, o.yo, o.getY()),
					dz = Mth.lerp(kt, o.zCloakO, o.zCloak) - Mth.lerp(kt, o.zo, o.getZ());
			float aci = Mth.rotLerp(kt, o.yBodyRotO, o.yBodyRot) * Mth.DEG_TO_RAD;
			double sx = Mth.sin(aci), cz = -Mth.cos(aci);
			float acilma = Mth.clamp((float) dy * 10, -6, 32) + Mth.clamp((float) (dx * sx + dz * cz) * 100, 0, 150) / 2, yana = Mth.clamp((float) (dx * cz - dz * sx) * 100, -20, 20) / 2;
			acilma += Mth.sin(Mth.lerp(kt, o.walkDistO, o.walkDist) * 6) * 32 * Mth.lerp(kt, o.oBob, o.bob);
			int kaplama = LivingEntityRenderer.getOverlayCoords(o, 0f);
			double uzak = Minecraft.getInstance().player == null ? 0 : o.distanceToSqr(Minecraft.getInstance().player);
			var pz = yigin.last();
			for (Kiyafet.Parca p : Kiyafet.hazirla(o, uzak, kemik, 4 + acilma, yana, PetSurum.pelerinli(o), kt)) {
				var v = tampon.getBuffer(RenderType.entityCutout(PetCizici.doku(p.model(), "")));
				p.model().yaz(p.kemik(), (x, y, z, u, w, parlak, nx, ny, nz) -> PetSurum.kose(v, pz, x, y, z, u, w, kaplama, parlak ? PetCizici.PARLAK : isik, nx, ny, nz));
			}
		} catch (RuntimeException e) {
			bozuk = true;
			KczClient.LOG.warn("Kıyafetler çizilemedi, bu oturumda kapatıldı", e);
		}
	}
}
