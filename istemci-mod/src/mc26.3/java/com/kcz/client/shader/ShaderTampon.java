package com.kcz.client.shader;

import java.nio.ByteBuffer;
import java.util.Map;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;

/**
 * KCZ Shader (26.3): ekran efekti geçişlerinin uniform tamponları oyunda bir kere yazılır ve
 * değiştirilemez. KczDurum bloğu her karede değiştiği için yazılabilir bir tamponla değiştirilir.
 * (26.2 ve 26.3'te tampon sınıflarının paketi farklı; ikisinde de kod aynı.)
 */
public final class ShaderTampon {
	private ShaderTampon() {
	}

	/** Tampon yazılabilir değilse (ilk kare ya da kaynaklar yeniden yüklendiyse) yenisini koyar */
	public static Object hazirla(Map<String, Object> uniformlar, String ad, Object eski, int boyut) {
		GpuBuffer b = (GpuBuffer) eski;
		if ((b.usage() & GpuBuffer.USAGE_COPY_DST) != 0 && b.size() >= boyut) return b;
		GpuBuffer yeni = RenderSystem.getDevice().createBuffer(() -> "KCZ Shader " + ad,
				GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, Math.max(boyut, b.size()));
		uniformlar.put(ad, yeni);
		b.close();
		return yeni;
	}

	public static void yaz(Object tampon, ByteBuffer veri) {
		GpuBuffer b = (GpuBuffer) tampon;
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(b.slice(0, veri.remaining()), veri);
	}
}
