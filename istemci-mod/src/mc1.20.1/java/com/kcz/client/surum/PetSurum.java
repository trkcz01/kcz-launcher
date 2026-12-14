package com.kcz.client.surum;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Pet çiziminin 1.20.1'e özel parçaları */
final class PetSurum {
	private PetSurum() {
	}

	static float kismi(WorldRenderContext c) {
		return c.tickDelta();
	}

	static ResourceLocation skin(AbstractClientPlayer o) {
		return o.getSkinTextureLocation();
	}

	static void kose(VertexConsumer v, PoseStack.Pose yer, float x, float y, float z, float u, float w, int isik, float nx, float ny, float nz) {
		v.vertex(yer.pose(), x, y, z).color(255, 255, 255, 255).uv(u, w).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(isik).normal(yer.normal(), nx, ny, nz).endVertex();
	}
}
