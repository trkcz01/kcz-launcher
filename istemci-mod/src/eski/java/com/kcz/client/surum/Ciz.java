package com.kcz.client.surum;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Sürümden bağımsız çizim. Ortak kod (src/main) yalnızca bunu kullanır.
 * 1.21.1 / 1.20.1: GuiGraphics (3B poz yığını, z = 0 düzleminde).
 */
public final class Ciz {
	private final GuiGraphics g;
	private final Poz poz;

	private Ciz(GuiGraphics g) {
		this.g = g;
		this.poz = new Poz(g.pose());
	}

	public static Ciz of(GuiGraphics g) {
		return new Ciz(g);
	}

	public GuiGraphics ham() {
		return g;
	}

	public int guiWidth() {
		return g.guiWidth();
	}

	public int guiHeight() {
		return g.guiHeight();
	}

	public void fill(int x0, int y0, int x1, int y1, int renk) {
		g.fill(x0, y0, x1, y1, renk);
	}

	public void fillGradient(int x0, int y0, int x1, int y1, int ust, int alt) {
		g.fillGradient(x0, y0, x1, y1, ust, alt);
	}

	public void outline(int x, int y, int w, int h, int renk) {
		g.renderOutline(x, y, w, h, renk);
	}

	public void text(Font f, String s, int x, int y, int renk) {
		g.drawString(f, s, x, y, renk);
	}

	public void text(Font f, String s, int x, int y, int renk, boolean golge) {
		g.drawString(f, s, x, y, renk, golge);
	}

	public void text(Font f, Component s, int x, int y, int renk) {
		g.drawString(f, s, x, y, renk);
	}

	public void text(Font f, Component s, int x, int y, int renk, boolean golge) {
		g.drawString(f, s, x, y, renk, golge);
	}

	public void text(Font f, FormattedCharSequence s, int x, int y, int renk) {
		g.drawString(f, s, x, y, renk);
	}

	public void text(Font f, FormattedCharSequence s, int x, int y, int renk, boolean golge) {
		g.drawString(f, s, x, y, renk, golge);
	}

	public void centeredText(Font f, String s, int x, int y, int renk) {
		g.drawCenteredString(f, s, x, y, renk);
	}

	public void centeredText(Font f, Component s, int x, int y, int renk) {
		g.drawCenteredString(f, s, x, y, renk);
	}

	public void item(ItemStack e, int x, int y) {
		g.renderItem(e, x, y);
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		g.enableScissor(x0, y0, x1, y1);
	}

	public void disableScissor() {
		g.disableScissor();
	}

	/** Dokunun tamamını (x0,y0)-(x1,y1) dikdörtgenine çizer (saydamlık açık) */
	public void doku(Doku d, int x0, int y0, int x1, int y1) {
		int w = x1 - x0, h = y1 - y0;
		if (w <= 0 || h <= 0) return;
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		g.blit(d.id(), x0, y0, w, h, 0f, 0f, 1, 1, 1, 1);
		RenderSystem.disableBlend();
	}

	public Poz pose() {
		return poz;
	}

	/** Konum/ölçek yığını (eski sürümler: 3B PoseStack, hep z = 0 düzleminde) */
	public static final class Poz {
		private final PoseStack m;

		Poz(PoseStack m) {
			this.m = m;
		}

		public void pushMatrix() {
			m.pushPose();
		}

		public void popMatrix() {
			m.popPose();
		}

		public void translate(float x, float y) {
			m.translate(x, y, 0f);
		}

		public void scale(float x, float y) {
			m.scale(x, y, 1f);
		}

		public void rotate(float radyan) {
			m.mulPose(Axis.ZP.rotation(radyan));
		}
	}
}
