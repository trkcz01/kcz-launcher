package com.kcz.client.tekrar.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;

/** Gün saati (26.x saat sistemi): sunucu sadece değişince gönderir, anlık görüntü buradan yazar */
@Mixin(ClientClockManager.class)
public interface SaatErisim {
	@Accessor("clocks")
	Map<Holder<WorldClock>, ?> kcz$saatler();
}