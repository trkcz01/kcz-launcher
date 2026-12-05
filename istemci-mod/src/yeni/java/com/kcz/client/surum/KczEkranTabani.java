package com.kcz.client.surum;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * KCZ ekranlarının tabanı: oyunun sürüme göre değişen çizim ve girdi yöntemlerini tek biçime çevirir.
 * Ortak ekranlar ciz / arkaplan / tikla / birak / surukle / tekerlek / tusBas'ı ezer; super çağrısı oyunun
 * kendi davranışıdır (düğmeler, metin kutuları). 26.x katmanı.
 */
public abstract class KczEkranTabani extends Screen {
	protected KczEkranTabani(Component baslik) {
		super(baslik);
	}

	/* ---------- Ortak kancalar (varsayılan: oyunun kendi davranışı) ---------- */
	protected void ciz(Ciz g, int mx, int my, float d) {
		super.extractRenderState(g.ham(), mx, my, d);
	}

	protected void arkaplan(Ciz g, int mx, int my, float d) {
		super.extractBackground(g.ham(), mx, my, d);
	}

	protected boolean tikla(Fare e, boolean cift) {
		return super.mouseClicked(e.ham(), cift);
	}

	protected boolean birak(Fare e) {
		return super.mouseReleased(e.ham());
	}

	protected boolean surukle(Fare e, double dx, double dy) {
		return super.mouseDragged(e.ham(), dx, dy);
	}

	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		return super.mouseScrolled(x, y, yatay, dikey);
	}

	protected boolean tusBas(Tus t) {
		return super.keyPressed(t.ham());
	}

	/* ---------- Oyunun yöntemleri → ortak kancalar ---------- */
	@Override
	public final void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
		ciz(Ciz.of(g), mx, my, d);
	}

	@Override
	public final void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {
		arkaplan(Ciz.of(g), mx, my, d);
	}

	@Override
	public final boolean mouseClicked(MouseButtonEvent e, boolean cift) {
		return tikla(new Fare(e), cift);
	}

	@Override
	public final boolean mouseReleased(MouseButtonEvent e) {
		return birak(new Fare(e));
	}

	@Override
	public final boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return surukle(new Fare(e), dx, dy);
	}

	@Override
	public final boolean mouseScrolled(double x, double y, double yatay, double dikey) {
		return tekerlek(x, y, yatay, dikey);
	}

	@Override
	public final boolean keyPressed(KeyEvent e) {
		return tusBas(new Tus(e));
	}
}
