package com.kcz.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import com.kcz.client.surum.Uyum;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Replay Mod yüklüyse kayıt düğmeleri (duraklat / devam, durdur / başlat) KCZ Esc panelinde satır olur.
 * Replay Mod kendi düğmelerini ekranın ortasına, "Kaydet ve çık"ın altına kendi çizimiyle koyar (Minecraft
 * düğmesi değil, panele taşınamaz): o paneli kaldırıp yerine onun düğmelerine basan Minecraft düğmeleri ekleriz.
 * Hepsi yansımayla: Replay Mod yoksa ya da iç yapısı değişirse hiçbir şey yapılmaz, Replay Mod'un kendi düğmeleri kalır.
 */
final class ReplayKontrol {
	private ReplayKontrol() {
	}

	private static final boolean YUKLU = FabricLoader.getInstance().isModLoaded("replaymod");
	private static final String LIB = "com.replaymod.lib.de.johni0702.minecraft.gui.";
	/** Son eklenen düğmeler (oyun testi basabilsin diye) */
	static final List<Button> SON = new java.util.ArrayList<>();

	/** EscTema.kur'un başında: düğmeleri ekranın parçalarına ekler (panel onları "başka modun düğmesi" diye dizer) */
	static void ekle(PauseScreen ekran, List<AbstractWidget> ws) {
		if (!YUKLU) return;
		SON.clear();
		try {
			Object rec = Class.forName("com.replaymod.recording.ReplayModRecording").getField("instance").get(null);
			if (rec == null) return;
			Object olay = rec.getClass().getMethod("getConnectionEventHandler").invoke(rec);
			Object kontrol = olay == null ? null : alan(olay, "guiControls");
			if (kontrol == null) return; // kayıt yok (ör. ana menüden açılan bir şey)
			Object panel = alan(kontrol, "panel");
			Object pd = alan(kontrol, "buttonPauseResume"), sd = alan(kontrol, "buttonStartStop");
			if (panel == null || pd == null || sd == null) return;

			// 1) Satırları hazırla (henüz eklenmez)
			Method tikla = Class.forName(LIB + "utils.Consumer").getMethod("consume", Object.class);
			List<Button> yeni = new java.util.ArrayList<>();
			for (Object d : new Object[] { pd, sd }) {
				if (!(boolean) metot(d, "isEnabled").invoke(d)) continue;
				String yazi = String.valueOf(metot(d, "getLabel").invoke(d));
				Object is = metot(d, "getOnClick").invoke(d);
				if (is == null) continue;
				yeni.add(Button.builder(Component.literal(yazi), b -> {
					try {
						tikla.invoke(is, (Object) null);
					} catch (Throwable t) {
						KczClient.LOG.warn("Replay Mod düğmesi çalışmadı: {}", t.toString());
					}
					// Yazılar değişti (Duraklat -> Devam et): menü yeniden kurulur
					Uyum.ekranAc(new PauseScreen(true));
				}).build());
			}
			if (yeni.isEmpty()) return;

			// 2) Replay Mod'un panelini kaldır (yerleşim panelsiz hâline döner). Olmazsa onun düğmeleri kalır, bizimkiler eklenmez.
			Object sarici = Class.forName(LIB + "container.VanillaGuiScreen").getMethod("wrap", Screen.class).invoke(null, ekran);
			Object yerlesim = metot(sarici, "getLayout").invoke(sarici);
			Class<?> ozel = Class.forName(LIB + "layout.CustomLayout");
			if (!ozel.isInstance(yerlesim)) return;
			Field ust = ozel.getDeclaredField("parent");
			ust.setAccessible(true);
			Class<?> layout = Class.forName(LIB + "layout.Layout");
			Class<?> eleman = Class.forName(LIB + "element.GuiElement");
			Method setLayout = bul(sarici.getClass(), "setLayout", layout);
			Method sil = bul(sarici.getClass(), "removeElement", eleman);
			if (setLayout == null || sil == null) return;
			setLayout.invoke(sarici, ust.get(yerlesim));
			sil.invoke(sarici, panel);

			// 3) Satırları ekle
			SON.addAll(yeni);
			ws.addAll(yeni);
		} catch (Throwable t) {
			KczClient.LOG.warn("Replay Mod düğmeleri panele alınamadı: {}", t.toString());
		}
	}

	private static Object alan(Object o, String ad) throws ReflectiveOperationException {
		for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
			try {
				Field f = c.getDeclaredField(ad);
				f.setAccessible(true);
				return f.get(o);
			} catch (NoSuchFieldException ignored) {
			}
		}
		return null;
	}

	private static Method metot(Object o, String ad) throws NoSuchMethodException {
		return o.getClass().getMethod(ad);
	}

	private static Method bul(Class<?> c, String ad, Class<?> parametre) {
		for (Method m : c.getMethods())
			if (m.getName().equals(ad) && m.getParameterCount() == 1 && m.getParameterTypes()[0].isAssignableFrom(parametre)) return m;
		return null;
	}
}
