package com.kcz.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

/** Sohbet kutusu: /login yazarken şifreyi gizlemek için (Sifreler). 1.21.1 ve 1.20.1'de alan adı aynı. */
@Mixin(ChatScreen.class)
public interface ChatScreenErisim {
	@Accessor("input")
	EditBox kcz$input();
}
