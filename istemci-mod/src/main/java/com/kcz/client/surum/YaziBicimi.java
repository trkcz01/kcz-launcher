package com.kcz.client.surum;

import net.minecraft.util.FormattedCharSequence;

/** Yazı kutusundaki görünen yazının bir parçasını biçimler (bas: parçanın kutudaki yeri). null: oyunun kendi biçimi. */
@FunctionalInterface
public interface YaziBicimi {
	FormattedCharSequence bicimle(String parca, int bas);
}
