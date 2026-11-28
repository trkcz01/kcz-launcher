package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.kcz.client.Shader;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

/**
 * KCZ Shader: dünya çizilir çizilmez (el ve arayüz çizilmeden, derinlik tamponu henüz doluyken) uygulanır.
 * 26.2'de renderLevel(DeltaTracker), 26.3'te renderLevel(); LevelRenderer.render da farklı: sadece adla hedeflenir.
 */
@Mixin(GameRenderer.class)
public class ShaderMixin {
	@Shadow @Final private RenderTarget mainRenderTarget;
	@Shadow @Final private CrossFrameResourcePool resourcePool;

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;render", shift = At.Shift.AFTER))
	private void kcz$shader(CallbackInfo ci) {
		Shader.uygula(Minecraft.getInstance(), mainRenderTarget, resourcePool);
	}
}
