package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.PauseScreen;

/** 1.20.1: Esc menüsü düğmeleriyle mi açık (sonraki sürümlerde showsPauseMenu()) */
@Mixin(PauseScreen.class)
public interface PauseScreenErisim {
	@Accessor("showPauseMenu")
	boolean kcz$menuVar();
}
