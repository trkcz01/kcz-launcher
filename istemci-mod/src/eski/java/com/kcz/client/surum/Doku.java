package com.kcz.client.surum;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Kodla üretilen doku (komut çarkı halkası, fotoğraflar). Ciz.doku ile çizilir. Eski sürümler katmanı. */
public final class Doku {
	private final ResourceLocation id;

	public Doku(String yol) {
		this.id = ResourceLocation.tryBuild("kcz-client", yol);
	}

	public ResourceLocation id() {
		return id;
	}

	/** Resmi bu dokuya yükle (önceki varsa bırakılır). Oyun iş parçacığında çağrılmalı. */
	public void yukle(NativeImage img, String ad) {
		var tm = Minecraft.getInstance().getTextureManager();
		tm.release(id);
		tm.register(id, new DynamicTexture(img));
	}

	public void birak() {
		Minecraft.getInstance().getTextureManager().release(id);
	}

	/** Resme ABGR (NativeImage'ın kendi düzeni) piksel yaz */
	public static void piksel(NativeImage img, int x, int y, int abgr) {
		img.setPixelRGBA(x, y, abgr);
	}
}
