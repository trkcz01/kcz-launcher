package com.kcz.client.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.EditBox;

/**
 * Yazı kutusunun biçimlendiricileri: ilk boş olmayan sonuç çizilir. Şifre gizleyici komut renklendirmesinden
 * önce çalışsın diye listenin başına eklenir (Sifreler). Alan adı 26.2 ve 26.3'te aynı.
 */
@Mixin(EditBox.class)
public interface EditBoxErisim {
	@Accessor("formatters")
	List<EditBox.TextFormatter> kcz$formatters();
}
