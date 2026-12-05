package com.kcz.client.surum;

import net.minecraft.client.gui.screens.Screen;

/** Fare tuşu olayı (eski sürümler: x, y, tuş ayrı gelir). Tuş numaraları InputConstants.MOUSE_BUTTON_* ile karşılaştırılır. */
public final class Fare {
	private final double x, y;
	private final int tus;
	private final boolean shift;

	Fare(double x, double y, int tus) {
		this.x = x;
		this.y = y;
		this.tus = tus;
		this.shift = Screen.hasShiftDown();
	}

	public double x() {
		return x;
	}

	public double y() {
		return y;
	}

	public int button() {
		return tus;
	}

	public boolean hasShiftDown() {
		return shift;
	}
}
