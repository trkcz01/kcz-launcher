package com.kcz.client.surum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

/** 1.20.1'e özel küçük farklar (1.21.1'de aynı adlı sınıf var) */
final class SurumOzel {
	private SurumOzel() {
	}

	static void bildirim(Minecraft mc, Component baslik, Component metin) {
		SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastIds.PERIODIC_NOTIFICATION, baslik, metin);
	}

	static String etkiAdi(MobEffectInstance e) {
		return e.getEffect().getDisplayName().getString();
	}

	static boolean yiyecekMi(net.minecraft.world.item.ItemStack s) {
		return s.isEdible();
	}

	static void dunyadanCik(Minecraft mc) {
		if (mc.level != null) mc.level.disconnect();
		mc.clearLevel();
	}

	static void sunucuyaBaglan(Minecraft mc, String adres) {
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
				net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(adres),
				new net.minecraft.client.multiplayer.ServerData(adres, adres, false), false);
	}

	static boolean duraklatmaMenusu(net.minecraft.client.gui.screens.PauseScreen s) {
		return ((com.kcz.client.mixin.PauseScreenErisim) s).kcz$menuVar();
	}

	/** 1.20.1 Esc menüsünde simgeli küçük düğme yok */
	static boolean simgeDugmesi(net.minecraft.client.gui.components.AbstractWidget w) {
		return false;
	}

	static void boyutVer(net.minecraft.client.gui.components.AbstractWidget w, int gen, int yuk) {
		w.setWidth(gen);
		((com.kcz.client.mixin.AbstractWidgetErisim) w).kcz$yukseklikYaz(yuk);
	}

	static boolean lanAc(net.minecraft.client.server.IntegratedServer dunya, int port) {
		return dunya.publishServer(null, dunya.getWorldData().getAllowCommands(), port);
	}
}
