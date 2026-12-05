package com.kcz.client.surum;

import net.minecraft.client.input.MouseButtonEvent;

/** Fare tuşu olayı (26.x: MouseButtonEvent). Tuş numaraları InputConstants.MOUSE_BUTTON_* ile karşılaştırılır. */
public final class Fare {
	private final MouseButtonEvent e;

	Fare(MouseButtonEvent e) {
		this.e = e;
	}

	public double x() {
		return e.x();
	}

	public double y() {
		return e.y();
	}

	public int button() {
		return e.button();
	}

	public boolean hasShiftDown() {
		return e.hasShiftDown();
	}

	MouseButtonEvent ham() {
		return e;
	}
}
