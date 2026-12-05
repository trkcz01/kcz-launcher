package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.AbstractWidget;

/** 1.20.1: düğme yüksekliği (sonraki sürümlerde setHeight()) */
@Mixin(AbstractWidget.class)
public interface AbstractWidgetErisim {
	@Accessor("height")
	void kcz$yukseklikYaz(int h);
}
