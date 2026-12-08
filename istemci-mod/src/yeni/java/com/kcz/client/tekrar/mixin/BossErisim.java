package com.kcz.client.tekrar.mixin;

import java.util.Map;
import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;

/** Ekrandaki boss çubukları */
@Mixin(BossHealthOverlay.class)
public interface BossErisim {
	@Accessor("events")
	Map<UUID, LerpingBossEvent> kcz$cubuklar();
}