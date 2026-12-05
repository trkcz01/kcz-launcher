package com.kcz.client.surum;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.input.KeyEvent;

/** Klavye olayı (26.x: KeyEvent). Tuş kodları InputConstants.KEY_* ile karşılaştırılır. */
public final class Tus {
	private final KeyEvent e;

	Tus(KeyEvent e) {
		this.e = e;
	}

	public int key() {
		return e.key();
	}

	/** Enter (ya da sayı tuşlarındaki Enter) */
	public boolean isConfirmation() {
		return e.isConfirmation();
	}

	public boolean hasShiftDown() {
		return e.hasShiftDown();
	}

	public boolean hasControlDown() {
		return e.hasControlDown();
	}

	/** Bu tuş, oyundaki tuş atamasına (KeyMapping) mı denk geliyor */
	public boolean eslesir(net.minecraft.client.KeyMapping k) {
		return k.matches(e);
	}

	/** Tuş atamak için oyunun tuş nesnesi */
	public InputConstants.Key girdi() {
		return InputConstants.getKey(e);
	}

	KeyEvent ham() {
		return e;
	}
}
