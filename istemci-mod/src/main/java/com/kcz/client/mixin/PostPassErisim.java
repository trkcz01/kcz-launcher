package com.kcz.client.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.PostPass;

/** KCZ Shader: geçişin uniform tamponları (ad -> GpuBuffer; tampon sınıfı sürüme göre farklı paketten) */
@Mixin(PostPass.class)
public interface PostPassErisim {
	@Accessor("customUniforms")
	Map<String, Object> kczUniformlar();
}
