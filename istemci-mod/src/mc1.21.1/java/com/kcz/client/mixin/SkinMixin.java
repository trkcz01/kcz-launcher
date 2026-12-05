package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.kcz.client.YerelSkin;
import com.kcz.client.surum.Doku;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;

/** İsimle hesabın launcher'dan gelen skini (bkz. YerelSkin). 1.21.1 */
@Mixin(PlayerInfo.class)
public abstract class SkinMixin {
	@Shadow
	public abstract GameProfile getProfile();

	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void kcz$yerelSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		GameProfile p = getProfile();
		if (p == null) return;
		Doku d = YerelSkin.icin(p.getName(), p.getId(), p.getProperties().containsKey("textures"));
		if (d == null) return;
		PlayerSkin o = cir.getReturnValue();
		cir.setReturnValue(new PlayerSkin(d.id(), null, o == null ? null : o.capeTexture(), o == null ? null : o.elytraTexture(),
				YerelSkin.ince() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, false));
	}
}
