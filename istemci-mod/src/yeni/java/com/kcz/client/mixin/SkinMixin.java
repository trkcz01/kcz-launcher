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
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** İsimle hesabın launcher'dan gelen skini (bkz. YerelSkin). 26.x */
@Mixin(PlayerInfo.class)
public abstract class SkinMixin {
	@Shadow
	public abstract GameProfile getProfile();

	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void kcz$yerelSkin(CallbackInfoReturnable<PlayerSkin> cir) {
		GameProfile p = getProfile();
		if (p == null) return;
		Doku d = YerelSkin.icin(p.name(), p.id(), p.properties().containsKey("textures"));
		if (d == null) return;
		PlayerSkin o = cir.getReturnValue();
		cir.setReturnValue(new PlayerSkin(new ClientAsset.ResourceTexture(d.id(), d.id()), o == null ? null : o.cape(),
				o == null ? null : o.elytra(), YerelSkin.ince() ? PlayerModelType.SLIM : PlayerModelType.WIDE, false));
	}
}
