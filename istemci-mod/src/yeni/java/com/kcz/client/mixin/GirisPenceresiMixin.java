package com.kcz.client.mixin;

import java.util.Optional;

import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.ClickEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Diyalogdaki bir eylem düğmesine basıldı (tek parametreli runAction sadece düğmelerden çağrılır; Esc ile kapatma
 * iki parametreliyi çağırır): yazılan şifre GirisPenceresi'ne gider.
 */
@Mixin(DialogScreen.class)
public class GirisPenceresiMixin {
	@Inject(method = "runAction(Ljava/util/Optional;)V", at = @At("HEAD"))
	private void kcz$gonder(Optional<ClickEvent> eylem, CallbackInfo ci) {
		com.kcz.client.surum.GirisPenceresi.gonderiliyor((DialogScreen<?>) (Object) this);
	}
}
