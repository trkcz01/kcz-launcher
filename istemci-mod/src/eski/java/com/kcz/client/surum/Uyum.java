package com.kcz.client.surum;

import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;

/**
 * Sürüme göre değişen küçük işler (ekran açma, tuş kaydı, HUD kaydı, bildirim, yazı tipi...).
 * Eski sürümler (1.21.1 / 1.20.1) katmanı; ikisi arasındaki farklar SurumOzel'de.
 */
public final class Uyum {
	private Uyum() {
	}

	public static final String SURUM_AILESI = "eski";

	static ResourceLocation id(String yol) {
		return ResourceLocation.tryBuild("kcz-client", yol);
	}

	/* ---------- Ekranlar ---------- */
	public static void ekranAc(Screen s) {
		Minecraft.getInstance().setScreen(s);
	}

	public static Screen ekran() {
		return Minecraft.getInstance().screen;
	}

	/* ---------- Tuşlar ---------- */
	/** Kategori adı dil dosyasındaki "key.category.kcz-client.kategori" (26.x ile aynı yazı) */
	public static KeyMapping tus(String ad, int varsayilan) {
		return new KeyMapping(ad, InputConstants.Type.KEYSYM, varsayilan, "key.category.kcz-client.kategori");
	}

	public static void tusKaydet(KeyMapping k) {
		KeyBindingHelper.registerKeyBinding(k);
	}

	public static int tusYok() {
		return InputConstants.UNKNOWN.getValue();
	}

	/* ---------- HUD ---------- */
	/** Oyunun arayüzünün üstüne çizilen KCZ katmanı */
	public static void hudEkle(String ad, Consumer<Ciz> cizici) {
		HudRenderCallback.EVENT.register((g, d) -> cizici.accept(Ciz.of(g)));
	}

	/* ---------- Bildirim ---------- */
	public static void bildirim(Component baslik, Component metin) {
		SurumOzel.bildirim(Minecraft.getInstance(), baslik, metin);
	}

	/* ---------- Sohbet kutusu (şifre gizleme) ---------- */
	public static net.minecraft.client.gui.components.EditBox sohbetKutusu(net.minecraft.client.gui.screens.ChatScreen s) {
		return ((com.kcz.client.mixin.ChatScreenErisim) s).kcz$input();
	}

	/** Kutunun biçimlendiricisini sarar: önce bizimki, boş dönerse oyunun kendisi (komut renklendirmesi) */
	public static void yaziBicimiEkle(net.minecraft.client.gui.components.EditBox kutu, YaziBicimi b) {
		var onceki = ((com.kcz.client.mixin.EditBoxErisim) kutu).kcz$formatter();
		kutu.setFormatter((parca, bas) -> {
			var r = b.bicimle(parca, bas);
			return r != null ? r : onceki.apply(parca, bas);
		});
	}

	/* ---------- Yazı tipi ---------- */
	public static MutableComponent yaziTipi(MutableComponent c, String ad) {
		ResourceLocation f = id(ad);
		return c.withStyle(st -> st.withFont(f));
	}

	/* ---------- Ekran parçaları, bağlantı ---------- */
	public static java.util.List<net.minecraft.client.gui.components.AbstractWidget> ekranParcalari(Screen s) {
		return net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(s);
	}

	public static InputConstants.Key atananTus(KeyMapping k) {
		return KeyBindingHelper.getBoundKeyOf(k);
	}

	public static void dunyadanCik(Minecraft mc, Component sebep) {
		SurumOzel.dunyadanCik(mc);
	}

	public static void sunucuyaBaglan(Minecraft mc, String adres) {
		SurumOzel.sunucuyaBaglan(mc, adres);
	}

	public static boolean lanAc(net.minecraft.client.server.IntegratedServer dunya, int port) {
		return SurumOzel.lanAc(dunya, port);
	}

	public static boolean duraklatmaMenusu(net.minecraft.client.gui.screens.PauseScreen s) {
		return SurumOzel.duraklatmaMenusu(s);
	}

	public static boolean simgeDugmesi(net.minecraft.client.gui.components.AbstractWidget w) {
		return SurumOzel.simgeDugmesi(w);
	}

	public static void boyutVer(net.minecraft.client.gui.components.AbstractWidget w, int gen, int yuk) {
		SurumOzel.boyutVer(w, gen, yuk);
	}

	/** Esc menüsündeki "Bağlantıyı kes" (sunucu) ve "Ana menüye dön / Kaydet ve çık" (tek oyunculu) */
	public static String[] cikisAnahtarlari() {
		return new String[] { "menu.disconnect", "menu.returnToMenu" };
	}

	public static void maskotSesi() {
		Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
				.forUI(net.minecraft.sounds.SoundEvents.CAT_PURREOW, 1.4f));
	}

	public static String profilAdi(com.mojang.authlib.GameProfile p) {
		return p.getName();
	}

	public static com.mojang.blaze3d.pipeline.RenderTarget anaHedef(Minecraft mc) {
		return mc.getMainRenderTarget();
	}

	public static double ekranHz(com.mojang.blaze3d.platform.Window w) {
		var m = w.findBestMonitor();
		return m == null ? 60 : m.getCurrentMode().getRefreshRate();
	}

	/* ---------- Oyun bilgileri ---------- */
	public static String boyut(Level l) {
		return l.dimension().location().toString();
	}

	public static String etkiAdi(MobEffectInstance e) {
		return SurumOzel.etkiAdi(e);
	}

	public static Item esya(String kimlik) {
		ResourceLocation i = ResourceLocation.tryParse(kimlik);
		Item it = i == null ? Items.PAPER : BuiltInRegistries.ITEM.get(i);
		return it == null || it == Items.AIR ? Items.PAPER : it;
	}

	/** Ses çalar: "kcz-client:pet.tr.afk1" (KCZ sesleri) ya da oyunun sesi ("minecraft:entity.cat.ambient"). "a|b": ilk bulunan çalar; hiçbiri yoksa sessiz */
	public static void sesCal(String kimlikler, double x, double y, double z, float ses, float perde) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		for (String k : kimlikler.split("\\|")) {
			ResourceLocation i = ResourceLocation.tryParse(k);
			if (i == null) continue;
			net.minecraft.sounds.SoundEvent s = "kcz-client".equals(i.getNamespace()) ? net.minecraft.sounds.SoundEvent.createVariableRangeEvent(i)
					: BuiltInRegistries.SOUND_EVENT.get(i);
			if (s == null) continue;
			mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(s, net.minecraft.sounds.SoundSource.NEUTRAL, ses, perde,
					net.minecraft.util.RandomSource.create(), x, y, z));
			return;
		}
	}
}
