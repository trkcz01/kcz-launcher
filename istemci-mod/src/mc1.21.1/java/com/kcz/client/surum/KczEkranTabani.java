package com.kcz.client.surum;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * KCZ ekranlarının tabanı: oyunun sürüme göre değişen çizim ve girdi yöntemlerini tek biçime çevirir.
 * Ortak ekranlar ciz / arkaplan / tikla / birak / surukle / tekerlek / tusBas'ı ezer. 1.21.1 katmanı.
 */
public abstract class KczEkranTabani extends Screen {
	protected KczEkranTabani(Component baslik) {
		super(baslik);
	}

	/* ---------- Ortak kancalar (varsayılan: oyunun kendi davranışı) ---------- */
	protected void ciz(Ciz g, int mx, int my, float d) {
		super.render(g.ham(), mx, my, d);
	}

	protected void arkaplan(Ciz g, int mx, int my, float d) {
		super.renderBackground(g.ham(), mx, my, d);
	}

	protected boolean tikla(Fare e, boolean cift) {
		return super.mouseClicked(e.x(), e.y(), e.button());
	}

	protected boolean birak(Fare e) {
		return super.mouseReleased(e.x(), e.y(), e.button());
	}

	protected boolean surukle(Fare e, double dx, double dy) {
		return super.mouseDragged(e.x(), e.y(), e.button(), dx, dy);
	}

	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		return super.mouseScrolled(x, y, yatay, dikey);
	}

	protected boolean tusBas(Tus t) {
		return super.keyPressed(t.key(), t.scancode(), t.mods());
	}

	/* ---------- Oyunun yöntemleri → ortak kancalar ---------- */
	private long sonTik = 0L;
	private int sonTus = -1;
	private double sonX, sonY;

	@Override
	public final void render(GuiGraphics g, int mx, int my, float d) {
		ciz(Ciz.of(g), mx, my, d);
	}

	@Override
	public final void renderBackground(GuiGraphics g, int mx, int my, float d) {
		arkaplan(Ciz.of(g), mx, my, d);
	}

	@Override
	public final boolean mouseClicked(double x, double y, int tus) {
		// Çift tık: aynı tuş, aynı yer, 250 ms içinde (26.x'te oyun kendisi söyler)
		long simdi = System.currentTimeMillis();
		boolean cift = tus == sonTus && simdi - sonTik < 250 && Math.abs(x - sonX) < 2 && Math.abs(y - sonY) < 2;
		sonTik = simdi;
		sonTus = tus;
		sonX = x;
		sonY = y;
		return tikla(new Fare(x, y, tus), cift);
	}

	@Override
	public final boolean mouseReleased(double x, double y, int tus) {
		return birak(new Fare(x, y, tus));
	}

	@Override
	public final boolean mouseDragged(double x, double y, int tus, double dx, double dy) {
		return surukle(new Fare(x, y, tus), dx, dy);
	}

	@Override
	public final boolean mouseScrolled(double x, double y, double yatay, double dikey) {
		return tekerlek(x, y, yatay, dikey);
	}

	@Override
	public final boolean keyPressed(int key, int scancode, int mods) {
		return tusBas(new Tus(key, scancode, mods));
	}
}
