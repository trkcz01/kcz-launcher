package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.network.PacketDecoder;
import net.minecraft.network.ProtocolInfo;

/** Paket çözücünün protokolü: yakalanan çerçeve ayar (configuration) mı oyun (play) mı */
@Mixin(PacketDecoder.class)
public interface CozucuErisim {
	@Accessor("protocolInfo")
	ProtocolInfo<?> kcz$protokol();
}