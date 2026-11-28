package com.kcz.client.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.PostChain;

/** KCZ Shader: zincirin geçişleri (her karede KczDurum bloğunu yazmak için) */
@Mixin(PostChain.class)
public interface PostChainErisim {
	@Accessor("passes")
	@SuppressWarnings("rawtypes")
	List kczGecisler();
}
