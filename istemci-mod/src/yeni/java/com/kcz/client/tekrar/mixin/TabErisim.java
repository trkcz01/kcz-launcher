package com.kcz.client.tekrar.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;

/** Tab listesinin üst/alt yazısı */
@Mixin(PlayerTabOverlay.class)
public interface TabErisim {
	@Accessor("header")
	Component kcz$ust();

	@Accessor("footer")
	Component kcz$alt();
}