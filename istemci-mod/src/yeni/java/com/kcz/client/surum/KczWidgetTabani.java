package com.kcz.client.surum;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Sadece çizen (tıklanmayan) ekran parçası: KCZ Esc panelinin görünüşü. 26.x katmanı. */
public abstract class KczWidgetTabani extends AbstractWidget {
	protected KczWidgetTabani(int x, int y, int w, int h) {
		super(x, y, w, h, Component.empty());
	}

	protected abstract void ciz(Ciz g, int mx, int my, float d);

	@Override
	protected final void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
		ciz(Ciz.of(g), mx, my, d);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput o) {
	}
}
