package com.kcz.client.surum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

/** 1.21.1'e özel küçük farklar (1.20.1'de aynı adlı sınıf var) */
final class SurumOzel {
	private SurumOzel() {
	}

	static void bildirim(Minecraft mc, Component baslik, Component metin) {
		SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, baslik, metin);
	}

	static String etkiAdi(MobEffectInstance e) {
		return e.getEffect().value().getDisplayName().getString();
	}

	static boolean yiyecekMi(net.minecraft.world.item.ItemStack s) {
		return s.has(net.minecraft.core.component.DataComponents.FOOD);
	}

	static void dunyadanCik(Minecraft mc) {
		if (mc.level != null) mc.level.disconnect();
		mc.disconnect();
	}

	static void sunucuyaBaglan(Minecraft mc, String adres) {
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
				net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(adres),
				new net.minecraft.client.multiplayer.ServerData(adres, adres, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
	}

	static boolean duraklatmaMenusu(net.minecraft.client.gui.screens.PauseScreen s) {
		return s.showsPauseMenu();
	}

	static boolean simgeDugmesi(net.minecraft.client.gui.components.AbstractWidget w) {
		return w instanceof net.minecraft.client.gui.components.SpriteIconButton;
	}

	static void boyutVer(net.minecraft.client.gui.components.AbstractWidget w, int gen, int yuk) {
		w.setWidth(gen);
		w.setHeight(yuk);
	}

	/** Komut izni dünyanın kendi ayarında kalır (false verilirse kurucunun komutları kapanırdı) */
	static boolean lanAc(net.minecraft.client.server.IntegratedServer dunya, int port) {
		return dunya.publishServer(null, dunya.getWorldData().isAllowCommands(), port);
	}
}
