package com.kcz.client.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.resources.server.ServerPackManager;

/** Sunucu paketleri listesi; öğeleri gizli ServerPackData sınıfından, PaketVerisiErisim ile okunur. */
@Mixin(ServerPackManager.class)
public interface PaketYoneticisiErisim {
	@Accessor("packs")
	List<?> kcz$paketler();
}
