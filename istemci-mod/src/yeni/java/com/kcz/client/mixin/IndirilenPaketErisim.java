package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.ServerPackManager;

/** Hesap geçişinde sunucu doku paketini tutmak için: sunucu paketlerinin yöneticisi (PaketKoruma). */
@Mixin(DownloadedPackSource.class)
public interface IndirilenPaketErisim {
	@Accessor("manager")
	ServerPackManager kcz$yonetici();
}
