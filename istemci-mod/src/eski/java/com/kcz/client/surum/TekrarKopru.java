package com.kcz.client.surum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** KCZ Tekrar köprüsü: 1.21.1 / 1.20.1'de tekrar yok (sadece 26.x) */
public final class TekrarKopru {
	private TekrarKopru() {
	}

	public static boolean acik() {
		return false;
	}

	public static void baslat() {
	}

	public static boolean izleniyor() {
		return false;
	}

	public static boolean klip(Minecraft mc) {
		return false;
	}

	public static Screen ekran(Screen onceki) {
		return null;
	}
}