package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.multiplayer.ClientPacketListener;

/** Sunucunun chunk ve simülasyon mesafesi (anlık görüntüdeki giriş paketi için) */
@Mixin(ClientPacketListener.class)
public interface DinleyiciErisim {
	@Accessor("serverChunkRadius")
	int kcz$chunkYaricap();

	@Accessor("serverSimulationDistance")
	int kcz$simulasyon();
}