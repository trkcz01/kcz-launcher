package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.kcz.client.YerelSkin;
import com.kcz.client.surum.Doku;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.ResourceLocation;

/** İsimle hesabın launcher'dan gelen skini (bkz. YerelSkin). 1.20.1: doku ve model ayrı sorulur */
@Mixin(PlayerInfo.class)
public abstract class SkinMixin {
	@Shadow
	public abstract GameProfile getProfile();

	@Unique
	private Doku kcz$doku() {
		GameProfile p = getProfile();
		return p == null ? null : YerelSkin.icin(p.getName(), p.getId(), p.getProperties().containsKey("textures"));
	}

	@Inject(method = "getSkinLocation", at = @At("RETURN"), cancellable = true)
	private void kcz$yerelSkin(CallbackInfoReturnable<ResourceLocation> cir) {
		Doku d = kcz$doku();
		if (d != null) cir.setReturnValue(d.id());
	}

	@Inject(method = "getModelName", at = @At("RETURN"), cancellable = true)
	private void kcz$yerelModel(CallbackInfoReturnable<String> cir) {
		if (kcz$doku() != null) cir.setReturnValue(YerelSkin.ince() ? "slim" : "default");
	}
}
