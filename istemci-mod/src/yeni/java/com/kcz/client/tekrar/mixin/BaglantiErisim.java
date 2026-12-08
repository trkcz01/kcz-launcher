package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;

/** Bağlantının Netty kanalı: kayıt sırasında paket yakalayıcı buraya takılır */
@Mixin(Connection.class)
public interface BaglantiErisim {
	@Accessor("channel")
	Channel kcz$kanal();
}