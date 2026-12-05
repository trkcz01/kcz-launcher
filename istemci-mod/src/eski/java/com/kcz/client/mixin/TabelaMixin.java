package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.Vec3;

import com.kcz.client.Performans;

/** Düşük sistem: uzaktaki tabelaların yazıları çizilmez. */
@Mixin(BlockEntityRenderDispatcher.class)
public class TabelaMixin {
	@Shadow
	public Camera camera;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void kcz$uzakTabela(CallbackInfo ci, @Local(argsOnly = true) BlockEntity be) {
		if (!Performans.tabelaGizle || camera == null || !(be instanceof SignBlockEntity)) return;
		Vec3 k = camera.getPosition();
		if (k.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 0.5, be.getBlockPos().getZ() + 0.5) > Performans.TABELA_MESAFE * Performans.TABELA_MESAFE) {
			ci.cancel();
		}
	}
}