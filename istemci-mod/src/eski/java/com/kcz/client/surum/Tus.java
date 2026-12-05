package com.kcz.client.surum;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

/** Klavye olayı (eski sürümler: tuş, tarama kodu, değiştiriciler ayrı gelir). */
public final class Tus {
	private final int key, scancode, mods;

	Tus(int key, int scancode, int mods) {
		this.key = key;
		this.scancode = scancode;
		this.mods = mods;
	}

	public int key() {
		return key;
	}

	public boolean isConfirmation() {
		return key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
	}

	public boolean hasShiftDown() {
		return (mods & GLFW.GLFW_MOD_SHIFT) != 0;
	}

	public boolean hasControlDown() {
		return (mods & GLFW.GLFW_MOD_CONTROL) != 0;
	}

	public boolean eslesir(KeyMapping k) {
		return k.matches(key, scancode);
	}

	public InputConstants.Key girdi() {
		return InputConstants.getKey(key, scancode);
	}

	int scancode() {
		return scancode;
	}

	int mods() {
		return mods;
	}
}
