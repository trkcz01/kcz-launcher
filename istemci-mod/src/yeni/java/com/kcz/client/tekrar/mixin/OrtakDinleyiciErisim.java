package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;

/** Ayar aşamasındaki dinleyicinin bağlantısı (Fabric olayı sadece dinleyiciyi verir) */
@Mixin(ClientCommonPacketListenerImpl.class)
public interface OrtakDinleyiciErisim {
	@Accessor("connection")
	Connection kcz$baglanti();
}