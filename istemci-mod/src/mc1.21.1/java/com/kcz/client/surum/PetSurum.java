package com.kcz.client.surum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

/** Pet çiziminin 1.21.1'e özel parçaları */
final class PetSurum {
	private PetSurum() {
	}

	/** İsim etiketinin yatay ölçeği (oyunun kendi etiketiyle aynı; 1.20.5'te kamera yönü değişti) */
	static final float ETIKET_X = 0.025f;

	static float kismi(WorldRenderContext c) {
		return c.tickCounter().getGameTimeDeltaPartialTick(true);
	}

	static ResourceLocation skin(AbstractClientPlayer o) {
		return o.getSkin().texture();
	}

	static boolean pelerinli(AbstractClientPlayer o) {
		return o.getSkin().capeTexture() != null && o.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
	}

	static void kose(VertexConsumer v, PoseStack.Pose yer, float x, float y, float z, float u, float w, int kaplama, int isik, float nx, float ny, float nz) {
		v.addVertex(yer, x, y, z).setColor(-1).setUv(u, w).setOverlay(kaplama).setLight(isik).setNormal(yer, nx, ny, nz);
	}
}
