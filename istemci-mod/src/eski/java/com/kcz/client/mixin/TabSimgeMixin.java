package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import com.kcz.client.KczOyunculari;
import com.kcz.client.surum.Uyum;

/** Tab listesinde KÇZ kullananların isminin önüne KÇZ simgesi (her sunucuda). */
@Mixin(PlayerTabOverlay.class)
public class TabSimgeMixin {
	@ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
	private Component kcz$simge(Component ad, @Local(argsOnly = true) PlayerInfo oyuncu) {
		// Kapatınca sadece bu oyuncunun ekranında gizlenir (başkalarına bir şey gitmez)
		if (oyuncu == null || !com.kcz.client.Ayar.get().tabSimge || !KczOyunculari.kczMi(Uyum.profilAdi(oyuncu.getProfile()))) return ad;
		return Component.empty().append(KczOyunculari.SIMGE).append(" ").append(ad);
	}
}