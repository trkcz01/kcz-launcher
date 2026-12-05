package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.client.renderer.GameRenderer;

import com.kcz.client.KczClient;

/** Zoom: görüş açısını (FOV) basılı tutarken daraltır. Eski sürümler: GameRenderer.getFov. */
@Mixin(GameRenderer.class)
public class CameraMixin {
	@ModifyReturnValue(method = "getFov", at = @At("RETURN"))
	private double kcz$zoom(double fov) {
		return fov / KczClient.zoomBoleni();
	}
}