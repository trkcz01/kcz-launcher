package com.kcz.client.surum;

import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

/**
 * Sürüme göre değişen küçük işler (ekran açma, tuş kaydı, HUD kaydı, bildirim, yazı tipi...).
 * Her sürüm katmanında aynı adlı yöntemler vardır; ortak kod yalnızca bunları çağırır. 26.x katmanı.
 */
public final class Uyum {
	private Uyum() {
	}

	public static final String SURUM_AILESI = "26";

	private static Identifier id(String yol) {
		return Identifier.fromNamespaceAndPath("kcz-client", yol);
	}

	/* ---------- Ekranlar ---------- */
	public static void ekranAc(Screen s) {
		Minecraft.getInstance().gui.setScreen(s);
	}

	public static Screen ekran() {
		return Minecraft.getInstance().gui.screen();
	}

	/* ---------- Tuşlar ---------- */
	private static KeyMapping.Category kategori;

	public static KeyMapping tus(String ad, int varsayilan) {
		if (kategori == null) kategori = KeyMapping.Category.register(id("kategori"));
		return new KeyMapping(ad, varsayilan, kategori);
	}

	public static void tusKaydet(KeyMapping k) {
		KeyMappingHelper.registerKeyMapping(k);
	}

	public static int tusYok() {
		return InputConstants.UNKNOWN.getValue();
	}

	/* ---------- HUD ---------- */
	/** Sohbetin altına (önce) çizilen KCZ katmanı */
	public static void hudEkle(String ad, Consumer<Ciz> cizici) {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id(ad), (g, d) -> cizici.accept(Ciz.of(g)));
	}

	/* ---------- Bildirim (sağ üstteki kutu) ---------- */
	private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId(6000L);

	public static void bildirim(Component baslik, Component metin) {
		Minecraft mc = Minecraft.getInstance();
		SystemToast.addOrUpdate(mc.gui.toastManager(), TOAST, baslik, metin);
	}

	/* ---------- Sohbet kutusu (şifre gizleme) ---------- */
	public static net.minecraft.client.gui.components.EditBox sohbetKutusu(net.minecraft.client.gui.screens.ChatScreen s) {
		return ((com.kcz.client.mixin.ChatScreenErisim) s).kcz$input();
	}

	/** Biçimi en başa ekler: komut renklendirmesinden önce çalışır (ilk boş olmayan sonuç kullanılır) */
	public static void yaziBicimiEkle(net.minecraft.client.gui.components.EditBox kutu, YaziBicimi b) {
		((com.kcz.client.mixin.EditBoxErisim) kutu).kcz$formatters().add(0, b::bicimle);
	}

	/* ---------- Yazı tipi ---------- */
	/** Yazıya KCZ yazı tipini uygula (assets/kcz-client/font/<ad>.json) */
	public static MutableComponent yaziTipi(MutableComponent c, String ad) {
		FontDescription f = new FontDescription.Resource(id(ad));
		return c.withStyle(st -> st.withFont(f));
	}

	/* ---------- Ekran parçaları, bağlantı ---------- */
	/** Ekrandaki düğmeler ve diğer parçalar (değiştirilebilir liste) */
	public static java.util.List<net.minecraft.client.gui.components.AbstractWidget> ekranParcalari(Screen s) {
		return net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(s);
	}

	/** Tuş atamasına şu an bağlı tuş */
	public static InputConstants.Key atananTus(KeyMapping k) {
		return KeyMappingHelper.getBoundKeyOf(k);
	}

	/** Bulunduğun dünyadan/sunucudan çık */
	public static void dunyadanCik(Minecraft mc, Component sebep) {
		mc.disconnectFromWorld(sebep);
	}

	/** Adrese bağlan (sunucu listesine eklemeden) */
	public static void sunucuyaBaglan(Minecraft mc, String adres) {
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
				net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(adres),
				new net.minecraft.client.multiplayer.ServerData(adres, adres, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
	}

	/** Tek oyunculu dünyayı ağa aç (e4mc adresi alır); komut izni olduğu gibi kalır */
	public static boolean lanAc(net.minecraft.client.server.IntegratedServer dunya, int port) {
		return dunya.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, port);
	}

	/** Esc menüsü düğmeleriyle mi açık (F3+Esc ile açılan boş duraklatmada false) */
	public static boolean duraklatmaMenusu(net.minecraft.client.gui.screens.PauseScreen s) {
		return s.showsPauseMenu();
	}

	/** Yazısız, sadece simgeli küçük düğme mi (geri bildirim, oyuncu bildir) */
	public static boolean simgeDugmesi(net.minecraft.client.gui.components.AbstractWidget w) {
		return w instanceof net.minecraft.client.gui.components.SpriteIconButton;
	}

	public static void boyutVer(net.minecraft.client.gui.components.AbstractWidget w, int gen, int yuk) {
		w.setWidth(gen);
		w.setHeight(yuk);
	}

	/** Esc menüsündeki "Bağlantıyı kes / Kaydet ve çık" düğmesinin dil anahtarları */
	public static String[] cikisAnahtarlari() {
		return new String[] { anahtar(net.minecraft.network.chat.CommonComponents.disconnectButtonLabel(true)),
				anahtar(net.minecraft.network.chat.CommonComponents.disconnectButtonLabel(false)) };
	}

	private static String anahtar(Component c) {
		return c != null && c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : null;
	}

	/** Maskota dokununca çıkan ses */
	public static void maskotSesi() {
		Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
				.forUI(net.minecraft.sounds.SoundEvents.CAT_PURREOW_BABY, 1f));
	}

	public static String profilAdi(com.mojang.authlib.GameProfile p) {
		return p.name();
	}

	/** Oyunun ana çizim hedefi (ekran görüntüsü için) */
	public static com.mojang.blaze3d.pipeline.RenderTarget anaHedef(Minecraft mc) {
		return mc.gameRenderer.mainRenderTarget();
	}

	/** Monitörün yenileme hızı (Hz) */
	public static double ekranHz(com.mojang.blaze3d.platform.Window w) {
		return w.findBestMonitor().currentMode().getRefreshRate();
	}

	/* ---------- Oyun bilgileri ---------- */
	/** "minecraft:overworld" gibi boyut adı */
	public static String boyut(Level l) {
		return l.dimension().identifier().toString();
	}

	public static String etkiAdi(MobEffectInstance e) {
		return e.getEffect().value().getDisplayName().getString();
	}

	/** "minecraft:paper" gibi kimlikten eşya (bulunamazsa kâğıt) */
	public static Item esya(String kimlik) {
		Identifier i = Identifier.tryParse(kimlik);
		Item it = i == null ? Items.PAPER : BuiltInRegistries.ITEM.getValue(i);
		return it == null || it == Items.AIR ? Items.PAPER : it;
	}

	/** Ses çalar: "kcz-client:pet.tr.afk1" (KCZ sesleri) ya da oyunun sesi ("minecraft:entity.cat.ambient"). "a|b": ilk bulunan çalar; hiçbiri yoksa sessiz */
	public static void sesCal(String kimlikler, double x, double y, double z, float ses, float perde) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		for (String k : kimlikler.split("\\|")) {
			Identifier i = Identifier.tryParse(k);
			if (i == null) continue;
			net.minecraft.sounds.SoundEvent s = "kcz-client".equals(i.getNamespace()) ? net.minecraft.sounds.SoundEvent.createVariableRangeEvent(i)
					: BuiltInRegistries.SOUND_EVENT.getValue(i);
			if (s == null) continue;
			mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(s, net.minecraft.sounds.SoundSource.NEUTRAL, ses, perde,
					net.minecraft.util.RandomSource.create(), x, y, z));
			return;
		}
	}
}
