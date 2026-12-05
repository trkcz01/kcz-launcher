package com.kcz.client.mixin;

import java.util.function.BiFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.FormattedCharSequence;

/** Yazı kutusunun biçimlendiricisi (eski sürümlerde tek tane): şifre gizleyici onu sarar (Sifreler). */
@Mixin(EditBox.class)
public interface EditBoxErisim {
	@Accessor("formatter")
	BiFunction<String, Integer, FormattedCharSequence> kcz$formatter();
}
