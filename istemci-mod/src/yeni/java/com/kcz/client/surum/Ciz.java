package com.kcz.client.surum;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3x2fStack;

/**
 * Sürümden bağımsız çizim. Ortak kod (src/main) yalnızca bunu kullanır; her sürüm katmanı kendi
 * Minecraft çizim sınıfına aktarır. 26.x: GuiGraphicsExtractor (2B poz yığını).
 */
public final class Ciz {
	private final GuiGraphicsExtractor g;
	private final Poz poz;

	private Ciz(GuiGraphicsExtractor g) {
		this.g = g;
		this.poz = new Poz(g.pose());
	}

	public static Ciz of(GuiGraphicsExtractor g) {
		return new Ciz(g);
	}

	/** Sürüm katmanının kendi işleri için asıl çizim nesnesi */
	public GuiGraphicsExtractor ham() {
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
		g.outline(x, y, w, h, renk);
	}

	public void text(Font f, String s, int x, int y, int renk) {
		g.text(f, s, x, y, renk);
	}

	public void text(Font f, String s, int x, int y, int renk, boolean golge) {
		g.text(f, s, x, y, renk, golge);
	}

	public void text(Font f, Component s, int x, int y, int renk) {
		g.text(f, s, x, y, renk);
	}

	public void text(Font f, Component s, int x, int y, int renk, boolean golge) {
		g.text(f, s, x, y, renk, golge);
	}

	public void text(Font f, FormattedCharSequence s, int x, int y, int renk) {
		g.text(f, s, x, y, renk);
	}

	public void text(Font f, FormattedCharSequence s, int x, int y, int renk, boolean golge) {
		g.text(f, s, x, y, renk, golge);
	}

	public void centeredText(Font f, String s, int x, int y, int renk) {
		g.centeredText(f, s, x, y, renk);
	}

	public void centeredText(Font f, Component s, int x, int y, int renk) {
		g.centeredText(f, s, x, y, renk);
	}

	public void item(ItemStack e, int x, int y) {
		g.item(e, x, y);
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		g.enableScissor(x0, y0, x1, y1);
	}

	public void disableScissor() {
		g.disableScissor();
	}

	/** Dokunun tamamını (x0,y0)-(x1,y1) dikdörtgenine çizer */
	public void doku(Doku d, int x0, int y0, int x1, int y1) {
		g.blit(d.id(), x0, y0, x1, y1, 0f, 1f, 0f, 1f);
	}

	public Poz pose() {
		return poz;
	}

	/** Konum/ölçek yığını (26.x: 2B matris) */
	public static final class Poz {
		private final Matrix3x2fStack m;

		Poz(Matrix3x2fStack m) {
			this.m = m;
		}

		public void pushMatrix() {
			m.pushMatrix();
		}

		public void popMatrix() {
			m.popMatrix();
		}

		public void translate(float x, float y) {
			m.translate(x, y);
		}

		public void scale(float x, float y) {
			m.scale(x, y);
		}

		/** Ekran düzleminde döndür (radyan, saat yönünde) */
		public void rotate(float radyan) {
			m.rotate(radyan);
		}
	}
}
