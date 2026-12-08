package com.kcz.client.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sunucunun giriş penceresi (diyalog) ya da tıklanan yazı komutu sohbetten değil sendUnattendedCommand ile gönderir;
 * Fabric'in komut olayı bunu görmez. "/login şifre" böyle gönderilirse de şifre hatırlansın.
 */
@Mixin(ClientPacketListener.class)
public class KomutMixin {
	@Inject(method = "sendUnattendedCommand", at = @At("HEAD"))
	private void kcz$komut(String komut, Screen sonra, CallbackInfo ci) {
		com.kcz.client.Sifreler.komutGonderildi(komut);
	}
}
