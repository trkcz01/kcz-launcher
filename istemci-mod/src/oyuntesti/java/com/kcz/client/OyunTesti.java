package com.kcz.client;

import java.util.ArrayList;
import java.util.List;

import com.kcz.client.surum.Uyum;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;

/**
 * Geliştirici oyun testi: sadece `gradlew runClient -PoyunTesti=<senaryo> -Pdunya=<dünya>` ile derlenir ve çalışır.
 * Dünyaya girince senaryodaki adımları sırayla yapar (ekran aç/kapa, ekran görüntüsü), sonunda oyunu kapatır.
 * Ekran görüntüleri run/<sürüm>/screenshots, adımlar kayıtta "KCZ TEST" satırlarında.
 */
public final class OyunTesti {
	private OyunTesti() {
	}

	private record Adim(double sn, String ad, Runnable is) {
	}

	private static final List<Adim> ADIMLAR = new ArrayList<>();
	private static long basla = 0L;
	private static int sira = 0;

	public static void baslat(String senaryo) {
		KczClient.LOG.info("KCZ TEST: senaryo {}", senaryo);
		Minecraft mc = Minecraft.getInstance();
		if (senaryo.contains("esc")) {
			adim(3, "once", () -> foto(mc));
			adim(4, "esc-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			adim(5, "esc-1sn", () -> foto(mc));
			adim(8, "esc-4sn", () -> foto(mc));
			adim(8.5, "esc-kapat", () -> Uyum.ekranAc(null));
			adim(10, "sonra", () -> foto(mc));
		}
		if (senaryo.contains("eschover")) {
			// Esc paneli: açılışta satırların sırayla gelişi, üstüne gelme animasyonu (yarıda ve bitince)
			adim(4.15, "giris-yarida", () -> foto(mc));
			adim(5.5, "ust-kcz", () -> dugmeUstune(mc, 1));
			adim(5.62, "ust-kcz-yarida", () -> foto(mc));
			adim(6.2, "ust-kcz-tam", () -> foto(mc));
			adim(6.4, "ust-don", () -> dugmeUstune(mc, 0));
			adim(6.62, "ust-don-isik", () -> foto(mc));
			adim(6.9, "ust-basarim", () -> dugmeUstune(mc, 6));
			adim(7.1, "ust-basarim-tam", () -> foto(mc));
			adim(7.2, "ust-kes", () -> dugmeUstune(mc, -1));
			adim(7.7, "ust-kes-tam", () -> foto(mc));
		}
		if (senaryo.contains("poz")) {
			// Karakter pozları: Esc açılınca kendiliğinden selam (iki an), sonra normal; uzun bekleme pozları
			// (otur, dans) 1 dk beklememek için elle verilir; en sonda yine kendiliğinden (normal)
			adim(3, "poz-esc-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			// Kamera öne dönsün ve yaklaşsın (yüz ve kollar net görünsün)
			adim(3.6, "poz-one-don", () -> {
				// F5 arkadan bakar: 180° döndür (kuş bakışı zaten önden)
				if ("f5".equals(EscKamera.stil())) EscKamera.surukleIs(720, 30);
				for (int i = 0; i < 4; i++) EscKamera.tekerlekIs(1);
			});
			adim(4.6, "poz-selam-1", () -> foto(mc));
			adim(4.75, "poz-selam-2", () -> foto(mc));
			adim(6.9, "poz-normal", () -> foto(mc));
			adim(7.0, "poz-otur", () -> Poz.zorla("otur"));
			adim(8.0, "poz-otur-foto", () -> foto(mc));
			adim(8.2, "poz-dans", () -> Poz.zorla("dans"));
			adim(9.1, "poz-dans-1", () -> foto(mc));
			adim(9.35, "poz-dans-2", () -> foto(mc));
			adim(9.6, "poz-dans-3", () -> foto(mc));
			adim(13.6, "poz-dans-disko", () -> foto(mc));
			adim(13.9, "poz-dans-disko-2", () -> foto(mc));
			adim(14.2, "poz-kapat", () -> Poz.zorla(null));
			adim(15.0, "poz-kapali", () -> foto(mc));
			adim(15.2, "poz-esc-kapat", () -> Uyum.ekranAc(null));
		}
		if (senaryo.equals("hud")) {
			adim(3, "hud-ac", () -> Uyum.ekranAc(new HudDuzenleEkrani(null)));
			adim(4, "hud-1sn", () -> foto(mc));
			adim(6, "hud-3sn", () -> foto(mc));
			adim(6.5, "hud-kapat", () -> Uyum.ekranAc(null));
		} else if (senaryo.contains("hud")) {
			adim(11, "hud-ac", () -> Uyum.ekranAc(new HudDuzenleEkrani(null)));
			adim(12.5, "hud", () -> foto(mc));
			adim(13, "hud-kapat", () -> Uyum.ekranAc(null));
		}
		if (senaryo.contains("escmenu")) {
			// KCZ Menü'yü Esc sekmesinde aç (sekme alanı özel: yansımayla)
			adim(14, "escmenu-ac", () -> {
				try {
					var f = KczEkrani.class.getDeclaredField("sekme");
					f.setAccessible(true);
					f.setInt(null, 2);
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(15.5, "escmenu", () -> foto(mc));
			adim(16, "escmenu-kapat", () -> Uyum.ekranAc(null));
		} else if (senaryo.contains("menu")) {
			adim(14, "menu-ac", () -> Uyum.ekranAc(KczEkrani.sekmeyle(null, false)));
			adim(15.5, "menu", () -> foto(mc));
			adim(16, "menu-kapat", () -> Uyum.ekranAc(null));
		}
		double son = 17;
		if (senaryo.contains("ses")) {
			// Ses: baş üstü simgeler (mankenler, isme göre simge), ses ayarları ekranı (bas-konuş / sesle aç),
			// KCZ Menü'de yeni satırlar. Launcher yok: sahte durum dosyası yazılır.
			adim(2.5, "ses-hazirla", () -> {
				Ses.testSimge = true;
				Ayar.get().yakinSes = true;
				sesDurumu();
				var s = mc.getSingleplayerServer();
				if (s == null || mc.player == null) return;
				double yaw = Math.toRadians(mc.player.getYRot());
				double fx = -Math.sin(yaw), fz = Math.cos(yaw), yx = Math.cos(yaw), yz = Math.sin(yaw);
				String[] adlar = { "Kapali", "Konusuyor", "Sustur", "Kilit" };
				for (int i = 0; i < adlar.length; i++) {
					double yan = (i - 1.5) * 1.7;
					String k = String.format(java.util.Locale.ROOT, "summon minecraft:mannequin %.2f %.2f %.2f {CustomName:\"%s\",CustomNameVisible:1b}",
							mc.player.getX() + fx * 5 + yx * yan, mc.player.getY(), mc.player.getZ() + fz * 5 + yz * yan, adlar[i]);
					s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), k));
				}
			});
			adim(4.6, "ses-simgeler", () -> foto(mc));
			adim(4.8, "ses-ekran-ac", () -> {
				sesDurumu();
				Uyum.ekranAc(new SesEkrani(null));
			});
			adim(6.3, "ses-ekran-bas", () -> foto(mc));
			adim(6.4, "ses-mod-ses", () -> {
				Ayar.get().sesMod = "ses";
				sesDurumu();
			});
			adim(7.4, "ses-ekran-sesle", () -> foto(mc));
			adim(7.5, "ses-ekran-kapat", () -> {
				Ayar.get().sesMod = "bas";
				Uyum.ekranAc(null);
			});
			adim(8.0, "ses-menu-eklenti", () -> {
				sekme(6);
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(9.2, "ses-menu-eklenti-foto", () -> foto(mc));
			adim(9.4, "ses-menu-ekran", () -> {
				sekme(0);
				Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
			});
			adim(10.6, "ses-menu-ekran-foto", () -> foto(mc));
			adim(10.8, "ses-kapat", () -> Uyum.ekranAc(null));
			son = 12;
		}
		if (senaryo.contains("yuzme")) {
			// Petler: ön iki sıra havuzda (yüzer, kuşlar üstünde uçar), arka sıra karada; sonra sahipler dönünce petler yerinde kalır mı,
			// sahipler AFK'yken petler 1.5-3 blok etrafta gezinir mi
			adim(0.5, "yuzme-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a", "fill ~-20 200 ~-20 ~20 200 ~20 minecraft:grass_block",
					"fill ~-20 201 ~-20 ~20 212 ~20 minecraft:air", "tp @a ~ 201 ~-9 0 22"));
			adim(2.5, "yuzme-havuz", () -> komutlar(mc, "fill ~-14 197 ~5 ~14 197 ~13 minecraft:stone", "fill ~-14 198 ~5 ~14 200 ~13 minecraft:water"));
			adim(5, "yuzme-kur", () -> { petOyuncular(mc, false); Foto.gizle = true; });
			adim(7.5, "yuzme-kur-2", () -> petOyuncular(mc, false));
			adim(11, "yuzme-suda", () -> foto(mc));
			adim(11.2, "yuzme-git", () -> { petYuru = true; petYan = 0.12; });
			adim(13.4, "yuzme-giderken", () -> foto(mc));
			adim(13.6, "yuzme-dur", () -> petYuru = false);
			adim(17, "yuzme-once", () -> Petler.testYaz("donmeden once"));
			adim(17.1, "yuzme-don", () -> { for (var o : PET_OYUNCU) { o.setYRot(0); o.setYBodyRot(0); o.yBodyRotO = 0; o.setYHeadRot(0); } });
			adim(19, "yuzme-sonra", () -> { Petler.testYaz("dondukten sonra"); foto(mc); });
			adim(30, "yuzme-afk-1", () -> { Petler.testYaz("afk 30sn"); foto(mc); });
			adim(40, "yuzme-afk-2", () -> { Petler.testYaz("afk 40sn"); foto(mc); });
			son = 42;
		} else if (senaryo.contains("giysi")) {
			// Kıyafetler: 22 oyuncu; önden, arkadan, yürürken, eğilirken, gerçek zırhla; kendi karakterimiz F5'te ve envanterde
			adim(0.5, "giysi-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 6000", "weather clear", "gamemode creative @a", "fill ~-30 200 ~-30 ~30 200 ~30 minecraft:grass_block",
					"fill ~-30 201 ~-30 ~30 212 ~30 minecraft:air", "tp @a ~ 201 ~ 0 8"));
			adim(5, "giysi-kur", () -> { giysi = true; petOyuncular(mc, true); Foto.gizle = true; });
			adim(7.5, "giysi-kur-2", () -> petOyuncular(mc, true));
			adim(9, "giysi-on", () -> foto(mc));
			adim(9.2, "giysi-yakin-git", () -> komutlar(mc, "tp @a ~ 201 ~4.2 0 10"));
			adim(10.4, "giysi-yakin", () -> foto(mc));
			adim(10.6, "giysi-don", () -> { for (var o : PET_OYUNCU) { o.setYRot(0); o.setYBodyRot(0); o.yBodyRotO = 0; o.setYHeadRot(0); o.yHeadRotO = 0; } });
			adim(11.4, "giysi-arka", () -> foto(mc));
			adim(11.6, "giysi-yuru", () -> { petYuru = true; petYan = 0.216; komutlar(mc, "tp @a ~ 201 ~-2.5 0 8"); });
			adim(13.6, "giysi-yuruyor", () -> foto(mc));
			adim(13.8, "giysi-zirh", () -> { petYuru = false; for (int i = 0; i < PET_OYUNCU.size(); i++) { var o = PET_OYUNCU.get(i); o.setYRot(180); o.setYBodyRot(180); o.setYHeadRot(180);
				o.setPos(mc.player.getX() + (i % 8 - 3.5) * -1.6, 201, mc.player.getZ() + 6 + i / 8 * 3.2);
				o.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
				if (i % 2 == 0) o.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(i % 4 == 0 ? net.minecraft.world.item.Items.ELYTRA : net.minecraft.world.item.Items.DIAMOND_CHESTPLATE)); } });
			adim(15.2, "giysi-zirhli", () -> foto(mc));
			adim(15.4, "giysi-f5", () -> { for (var o : PET_OYUNCU) o.discard(); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); });
			adim(17, "giysi-ben", () -> foto(mc));
			adim(17.2, "giysi-f5-arka", () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			adim(18, "giysi-ben-arka", () -> foto(mc));
			adim(18.2, "giysi-env", () -> Uyum.ekranAc(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			adim(19.4, "giysi-envanter", () -> foto(mc));
			son = 21;
		} else if (senaryo.contains("hareket")) {
			// Pet hareketleri: zıplama, dönme, sevinme
			adim(0.5, "hareket-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 6000", "weather clear", "gamemode creative @a", "fill ~-30 200 ~-30 ~30 200 ~30 minecraft:grass_block",
					"fill ~-30 201 ~-30 ~30 212 ~30 minecraft:air", "tp @a ~ 201 ~2 0 10"));
			adim(5, "hareket-kur", () -> { petOyuncular(mc, false); Foto.gizle = true; });
			adim(7.5, "hareket-kur-2", () -> petOyuncular(mc, false));
			// "yakin": ön sıraya 3 blok kalana dek yaklaş (isimler ve hareketler büyük görünsün)
			if (senaryo.contains("yakin")) adim(8.5, "hareket-yaklas", () -> komutlar(mc, "tp @a ~1 201 ~5.2 0 18"));
			// 0 zıpla, 1 dön, 2 sevin, 3 takla, 4 sarıl, 5 uyu
			for (int i = 0; i < 6; i++) {
				int t = i;
				adim(10 + i * 4, "hareket-bas-" + i, () -> { for (var o : PET_OYUNCU) { Petler.oyunBitir(o.getId()); Petler.oynat(o.getId(), t); } });
				adim(10.4 + i * 4, "hareket-" + i + "-a", () -> foto(mc));
				adim(10.8 + i * 4, "hareket-" + i + "-b", () -> foto(mc));
				adim(12.6 + i * 4, "hareket-" + i + "-c", () -> foto(mc));
			}
			int k = 12;
			// Tuşun kendisi: basılı tut (bekle), uzaklaş, kısa bas (hareket), basılı tut (gel)
			Runnable bas = () -> { net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.h")); KczClient.PET.setDown(true); };
			adim(21 + k, "tus-tut", () -> { for (var o : PET_OYUNCU) o.discard(); bas.run(); });
			adim(22 + k, "tus-birak", () -> KczClient.PET.setDown(false));
			adim(22.2 + k, "tus-uzaklas", () -> komutlar(mc, "tp @a ~ 201 ~-5 0 10"));
			adim(24.2 + k, "tus-bekliyor", () -> foto(mc));
			adim(24.4 + k, "tus-kisa", bas);
			adim(24.6 + k, "tus-kisa-birak", () -> KczClient.PET.setDown(false));
			adim(25.1 + k, "tus-hareket", () -> foto(mc));
			adim(27 + k, "tus-cagir", bas);
			adim(28 + k, "tus-cagir-birak", () -> KczClient.PET.setDown(false));
			adim(28.3 + k, "tus-geliyor", () -> foto(mc));
			son = 30 + k;
		} else if (senaryo.contains("kosu")) {
			// Yürüme / koşma: oyuncular yandan, art arda kareler
			adim(0.5, "kosu-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a", "fill ~-30 200 ~-30 ~30 200 ~30 minecraft:grass_block",
					"fill ~-30 201 ~-30 ~30 212 ~30 minecraft:air", "tp @a ~ 201 ~-3 0 12"));
			adim(5, "kosu-kur", () -> { petOyuncular(mc, false); Foto.gizle = true; });
			adim(7.5, "kosu-kur-2", () -> petOyuncular(mc, false));
			adim(11, "kosu-basla", () -> { petYuru = true; petYan = 0.216; });
			for (int i = 0; i < 6; i++) adim(12.6 + i * 0.35, "kosu-" + i, () -> foto(mc));
			adim(14.8, "kosu-dur", () -> petYuru = false);
			for (int i = 0; i < 4; i++) adim(15.1 + i * 0.4, "dur-" + i, () -> foto(mc));
			son = 18;
		} else if (senaryo.contains("duvar")) {
			// Duvarlı koridor: petler duvara girmemeli, durunca hemen oturmamalı
			adim(0.5, "dv-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a", "fill ~-30 200 ~-30 ~30 200 ~30 minecraft:grass_block",
					"fill ~-30 201 ~-30 ~30 212 ~30 minecraft:air", "fill ~-30 201 ~1 ~30 203 ~1 minecraft:stone", "fill ~-30 201 ~4 ~30 203 ~4 minecraft:stone", "fill ~-30 201 ~7 ~30 203 ~7 minecraft:stone",
					"fill ~3 201 ~2 ~3 201 ~3 minecraft:oak_planks", "tp @a ~ 201 ~-6 0 30"));
			adim(5, "dv-kur", () -> { petOyuncular(mc, false); Foto.gizle = true; });
			adim(7.5, "dv-kur-2", () -> petOyuncular(mc, false));
			adim(9, "dv-basla", () -> { petYuru = true; petYan = 0.216; });
			adim(11, "dv-log1", () -> Petler.testYaz("yururken"));
			adim(12, "dv-foto1", () -> foto(mc));
			adim(13.5, "dv-dur", () -> petYuru = false);
			adim(17.5, "dv-log2", () -> Petler.testYaz("durunca"));
			adim(17.7, "dv-foto2", () -> foto(mc));
			son = 19;
		} else if (senaryo.contains("replayesc")) {
			// Replay Mod: oyundaki kayıt yazısı ve Esc menüsündeki düğmeler
			adim(6, "re-oyun", () -> foto(mc));
			adim(7, "re-esc", () -> mc.pauseGame(false));
			adim(8, "re-esc-foto", () -> foto(mc));
			adim(7.6, "re-esc-yaz", () -> { var e = Uyum.ekran(); if (e != null) for (var w : e.children()) KczClient.LOG.info("KCZ TEST: parca {} {}", w.getClass().getName(), w instanceof net.minecraft.client.gui.components.AbstractWidget x ? x.getMessage().getString() + " gorunur=" + x.visible + " x=" + x.getX() + " y=" + x.getY() : ""); });
			adim(8.5, "re-duraklat", () -> { if (!ReplayKontrol.SON.isEmpty()) { var x = ReplayKontrol.SON.get(0);
				for (var m : x.getClass().getMethods()) if (m.getName().equals("onPress")) { try { m.invoke(x, new Object[m.getParameterCount()]); } catch (Exception ex) { KczClient.LOG.info("KCZ TEST: basilamadi {}", ex.toString()); } break; }
				KczClient.LOG.info("KCZ TEST: duraklat basildi"); } });
			adim(9.5, "re-esc-foto2", () -> foto(mc));
			adim(10, "re-esc-yaz2", () -> { for (var x : ReplayKontrol.SON) KczClient.LOG.info("KCZ TEST: rm {}", x.getMessage().getString()); });
			son = 12;
		} else if (senaryo.contains("uzak")) {
			// Uzak bloklar pikselli mi (mipmap karşılaştırması): yüksekten ufka bak, parçalar yüklensin, çek
			adim(0.5, "uzak-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 5000", "weather clear", "gamemode spectator @a", "tp @a ~ 115 ~ 30 14"));
			adim(30, "uzak-1", () -> foto(mc));
			adim(31, "uzak-don", () -> komutlar(mc, "tp @a ~0.4 115 ~0.4 31 14"));
			adim(33, "uzak-2", () -> foto(mc));
			son = 35;
		} else if (senaryo.contains("fpstest")) {
			// Yeni menü sekmeleri ve FPS testi
			adim(0.5, "ft-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a"));
			adim(5, "ft-kur", () -> petOyuncular(mc, false));
			for (int[] t : new int[][] { { 8, 8 }, { 5, 5 }, { 6, 6 } }) {
				int sk = t[0];
				adim(6 + t[1] * 0.6, "ft-menu-" + sk, () -> {
					try {
						var f = KczEkrani.class.getDeclaredField("sekme");
						f.setAccessible(true);
						f.setInt(null, sk);
					} catch (Exception e) {
						throw new RuntimeException(e);
					}
					Uyum.ekranAc(KczEkrani.sekmeyle(null, false));
				});
				adim(6.4 + t[1] * 0.6, "ft-menu-foto-" + sk, () -> foto(mc));
			}
			adim(10.2, "ft-fpsayar", () -> Uyum.ekranAc(SistemEkrani.fpsAyarlari(null)));
			adim(10.8, "ft-fpsayar-foto", () -> foto(mc));
			adim(11.4, "ft-kapat", () -> Uyum.ekranAc(null));
			adim(12, "ft-bas", () -> FpsTesti.baslat());
			adim(22, "ft-foto-1", () -> foto(mc));
			adim(38, "ft-foto-2", () -> foto(mc));
			adim(47, "ft-sonuc", () -> foto(mc));
			adim(48, "ft-menu-sonra", () -> { try { var f = KczEkrani.class.getDeclaredField("sekme"); f.setAccessible(true); f.setInt(null, 5); } catch (Exception e) { throw new RuntimeException(e); } Uyum.ekranAc(KczEkrani.sekmeyle(null, false)); });
			adim(48.6, "ft-menu-sonra-foto", () -> foto(mc));
			son = 50;
		} else if (senaryo.contains("pet")) {
			// Petler: sahte 22 oyuncu, her birinde başka pet; yerde (durunca oturur), yürürken, omuzda; sonra kendi petimiz F5'te
			adim(0.5, "pet-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a", "fill ~-20 200 ~-20 ~20 200 ~20 minecraft:grass_block",
					"fill ~-20 201 ~-20 ~20 212 ~20 minecraft:air", "tp @a ~ 201 ~-9 0 22"));
			adim(5, "pet-kur", () -> { petOyuncular(mc, false); Foto.gizle = true; });
			adim(7.5, "pet-kur-2", () -> petOyuncular(mc, false));
			adim(11, "pet-yerde", () -> foto(mc));
			adim(11.2, "pet-yuru", () -> petYuru = true);
			adim(13.2, "pet-yururken", () -> foto(mc));
			adim(13.7, "pet-yururken-2", () -> foto(mc));
			adim(14, "pet-dur", () -> petYuru = false);
			adim(14.1, "pet-omuz", () -> petOyuncular(mc, true));
			adim(18, "pet-omuz-foto", () -> foto(mc));
			adim(18.2, "pet-yakin", () -> komutlar(mc, "tp @a ~-3 201 ~2.5 0 5"));
			adim(20, "pet-yakin-foto", () -> foto(mc));
			adim(20.2, "pet-kendi", () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			adim(22, "pet-kendi-foto", () -> foto(mc));
			adim(22.2, "pet-kendi-yan", () -> petOyuncular(mc, false));
			adim(28, "pet-kendi-yan-foto", () -> foto(mc));
			son = 30;
		}
		if (senaryo.contains("kayit")) {
			// Kayıt menüsü (F9): launcher yerine sahte köprü (klip durumu + son klipler); Yüksek, mikrofon açık, Düşük kilitli
			adim(2.5, "kayit-hazirla", () -> kayitKoprusu("yuksek", true, true));
			adim(5.0, "kayit-ac", () -> Uyum.ekranAc(new KayitEkrani(null)));
			adim(6.0, "kayit-yuksek", () -> foto(mc));
			adim(6.2, "kayit-sure-degis", () -> Klip.yerel("sure", new com.google.gson.JsonPrimitive(120)));
			adim(6.3, "kayit-imlec", () -> imlec(mc, 0.30, 0.42));
			adim(7.0, "kayit-yuksek-120", () -> foto(mc));
			adim(7.2, "kayit-orta-kapali", () -> kayitKoprusu("orta", false, false));
			adim(9.8, "kayit-orta", () -> foto(mc));
			adim(10.0, "kayit-dusuk", () -> kayitKoprusu("dusuk", false, false));
			adim(12.6, "kayit-dusuk-foto", () -> foto(mc));
			adim(12.8, "kayit-kapat", () -> Uyum.ekranAc(null));
			adim(13.0, "kayit-f8-dusuk", () -> KczClient.klipKaydet(mc));
			adim(13.6, "kayit-f8-dusuk-foto", () -> foto(mc));
			son = Math.max(son, 15);
		}
		if (senaryo.contains("vitrin")) {
			// Karakter vitrini: imleç takibi, sürükleme, tekerlekle uzaklaşma (harita yok), fotoğraf düğmesi
			adim(3, "vitrin-ac", () -> Uyum.ekranAc(new PauseScreen(true)));
			adim(4.6, "vitrin-acildi", () -> foto(mc));
			adim(4.7, "foto-onden", EscKamera::fotoCek);
			adim(5.0, "imlec-sag-ust", () -> imlec(mc, 0.88, 0.12));
			adim(5.8, "imlec", () -> foto(mc));
			adim(6.0, "surukle", () -> EscKamera.surukleIs(420, 160));
			adim(7.2, "surukle-sonra", () -> foto(mc));
			adim(7.4, "uzaklas", () -> {
				for (int i = 0; i < 9; i++) EscKamera.tekerlekIs(-1);
			});
			adim(9.2, "en-uzak", () -> foto(mc));
			adim(9.4, "yaklas", () -> {
				for (int i = 0; i < 9; i++) EscKamera.tekerlekIs(1);
			});
			adim(12.4, "vitrine-dondu", () -> foto(mc));
			adim(12.6, "foto-dugmesi", EscKamera::fotoCek);
			adim(13.4, "foto-sonra", () -> foto(mc));
			adim(14.0, "vitrin-kapat", () -> Uyum.ekranAc(null));
			son = 15.5;
		}
		if (senaryo.contains("efekt")) {
			// Güçlü sistem ekran efektleri: hepsi kapalı, tek tek, hareket bulanıklığı dönerken, hepsi açık
			adim(3.0, "efekt-yok", () -> efekt(false, false, false, false));
			adim(3.8, "efekt-yok-foto", () -> foto(mc));
			adim(4.0, "efekt-kenar", () -> efekt(true, false, false, false));
			adim(4.8, "efekt-kenar-foto", () -> foto(mc));
			adim(5.0, "efekt-keskin", () -> efekt(false, true, false, false));
			adim(5.8, "efekt-keskin-foto", () -> foto(mc));
			adim(6.0, "efekt-renk", () -> efekt(false, false, true, false));
			adim(6.8, "efekt-renk-foto", () -> foto(mc));
			adim(7.0, "efekt-bulanik", () -> efekt(false, false, false, true));
			for (int i = 0; i < 24; i++) adim(7.2 + i * 0.05, "don", () -> mc.player.setYRot(mc.player.getYRot() + 6));
			adim(8.1, "efekt-bulanik-foto", () -> foto(mc));
			adim(8.6, "efekt-hepsi", () -> efekt(true, true, true, true));
			adim(9.6, "efekt-hepsi-foto", () -> foto(mc));
			adim(9.8, "efekt-geri", () -> efekt(false, false, false, false));
			son = Math.max(son, 11);
		}
		if (senaryo.contains("tekrar")) {
			tekrarSenaryosu(mc);
			son = -1;
		}
		if (senaryo.contains("sifre")) {
			sifreSenaryosu(mc);
			son = 15;
		}
		if (senaryo.contains("paket")) {
			// Yerel test sunucusunda (PAKET-TESTI.ps1): kendi adımlarıyla ilerler, sonunda oyunu kapatır
			paketBasla = System.currentTimeMillis();
			ClientTickEvents.END_CLIENT_TICK.register(OyunTesti::paketTik);
			son = -1;
		}
		if (senaryo.contains("fps")) {
			// FPS karşılaştırması: sabit yer, 25 sn yükleme, 40 sn ölçüm (saniyede bir mc.getFps()), kamera yavaşça döner
			adim(0.5, "fps-alan", () -> komutlar(mc, "gamerule advance_time false", "time set 1000", "weather clear", "gamemode spectator @a", "tp @a 0 110 0 0 15"));
			adim(25, "fps-don", () -> fpsDon = true);
			for (int i = 0; i < 40; i++) {
				final int n = i;
				adim(25.5 + i, "fps-olc-" + i, () -> KczClient.LOG.info("KCZ TEST: FPSOLC {} {}", n, mc.getFps()));
			}
			son = 66;
		}
		if (senaryo.contains("sinema")) {
			// Sinematik çekim: sinema-komut.txt ile elle yönetilir (com.kcz.client.tekrar.Sinema)
			com.kcz.client.tekrar.Sinema.baslat();
			son = -1;
		}
		if (son > 0) adim(son, "bitir", mc::stop);
		// Senaryolar birleşebilir: adımlar zamana göre (aynı zamandakiler eklendiği sırayla)
		ADIMLAR.sort(java.util.Comparator.comparingDouble(Adim::sn));
		ClientTickEvents.END_CLIENT_TICK.register(OyunTesti::tik);
	}

	/** İmleci Esc panelindeki düğmelerden birinin ortasına koy (yukarıdan sıra; -1 = en alttaki) */
	private static void dugmeUstune(Minecraft mc, int sira) {
		var ekran = Uyum.ekran();
		if (ekran == null) return;
		List<net.minecraft.client.gui.components.AbstractWidget> l = new ArrayList<>();
		for (var w : Uyum.ekranParcalari(ekran)) {
			if (w instanceof net.minecraft.client.gui.components.AbstractButton && w.visible && w.getWidth() > 60) l.add(w);
		}
		l.sort(java.util.Comparator.comparingInt(net.minecraft.client.gui.components.AbstractWidget::getY));
		if (l.isEmpty()) return;
		var w = l.get(sira < 0 ? l.size() - 1 : Math.min(sira, l.size() - 1));
		var p = mc.getWindow();
		double gx = w.getX() + w.getWidth() / 2.0, gy = w.getY() + w.getHeight() / 2.0;
		imlec(mc, gx / p.getGuiScaledWidth(), gy / p.getGuiScaledHeight());
		KczClient.LOG.info("KCZ TEST: imlec dugme {} ({}, {})", sira, (int) gx, (int) gy);
	}

	/** İmleci pencerenin bu oranına koy (gerçek fare oynatılmaz; sadece oyunun bildiği konum) */
	private static void imlec(Minecraft mc, double ox, double oy) {
		try {
			var w = mc.getWindow();
			for (String ad : new String[] { "xpos", "ypos" }) {
				var f = net.minecraft.client.MouseHandler.class.getDeclaredField(ad);
				f.setAccessible(true);
				f.setDouble(mc.mouseHandler, ad.equals("xpos") ? w.getScreenWidth() * ox : w.getScreenHeight() * oy);
			}
		} catch (ReflectiveOperationException e) {
			KczClient.LOG.error("KCZ TEST: imleç konamadı", e);
		}
	}

	/** Güçlü sistem ekran efektlerini aç/kapat (Performans.tick bir sonraki tikte uygular) */
	private static void efekt(boolean kenar, boolean keskin, boolean renk, boolean bulanik) {
		Ayar a = Ayar.get();
		a.dusukSistem = false;
		a.gucluSistem = kenar || keskin || renk || bulanik;
		a.guclu.kenar = kenar;
		a.guclu.keskin = keskin;
		a.guclu.renk = renk;
		a.guclu.bulaniklik = bulanik;
		KczClient.LOG.info("KCZ TEST: efekt kenar={} keskin={} renk={} bulanik={}", kenar, keskin, renk, bulanik);
	}

	/** KCZ Menü'nün açılacağı sekme (alan özel: yansımayla) */
	private static void sekme(int s) {
		try {
			var f = KczEkrani.class.getDeclaredField("sekme");
			f.setAccessible(true);
			f.setInt(null, s);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** Launcher yerine sahte ses durumu: odadasın, mikrofon seviyesi, cihazlar, Ayse konuşuyor */
	private static void sesDurumu() {
		try {
			var d = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("kcz-ses-durum.json");
			java.nio.file.Files.writeString(d, "{\"bagli\":2,\"konusanlar\":[\"Ayse\"],\"hata\":null,\"oda\":true,\"odada\":[],\"mik\":0.62,"
					+ "\"acik\":true,\"mikVar\":true,\"aktarma\":true,\"girisler\":[{\"id\":\"a\",\"ad\":\"Mikrofon (Realtek(R) Audio)\"}],"
					+ "\"cikislar\":[{\"id\":\"b\",\"ad\":\"Hoparlör (Realtek(R) Audio)\"}]}", java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception e) {
			KczClient.LOG.error("KCZ TEST: ses durumu yazılamadı", e);
		}
	}

	/** Launcher yerine sahte köprü: klip durumu (seviye, açık mı, mikrofon) + 3 son klip; Arkadaslar 2 sn içinde okur */
	private static void kayitKoprusu(String seviye, boolean acik, boolean mik) {
		try {
			var d = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("kcz-arkadaslar.json");
			long t = System.currentTimeMillis();
			String son = "[{\"ad\":\"KCZ-2026-12-08_01-12-40.mp4\",\"zaman\":" + (t - 60_000) + ",\"sure\":30.0,\"boyut\":48234496},"
					+ "{\"ad\":\"KCZ-2026-12-08_00-55-02.mp4\",\"zaman\":" + (t - 1_200_000) + ",\"sure\":60.2,\"boyut\":101711872},"
					+ "{\"ad\":\"KCZ-2026-12-07_22-10-11.mp4\",\"zaman\":" + (t - 86_400_000L - 3_600_000) + ",\"sure\":15.1,\"boyut\":21495808}]";
			String klip = "{\"destek\":true,\"seviye\":\"" + seviye + "\",\"acik\":" + acik + ",\"calisiyor\":" + acik
					+ ",\"kodlayici\":\"NVIDIA (NVENC)\",\"boyut\":\"1920×1080\",\"hata\":null,\"indiriliyor\":false,\"yuzde\":0,"
					+ "\"sure\":30,\"kalite\":\"normal\",\"fps\":60,\"boyutAyar\":\"ekran\",\"oyunSes\":true,\"oyunSeviye\":1.0,"
					+ "\"mikAcik\":" + mik + ",\"mikSeviye\":0.8,\"mikCihaz\":\"\",\"arkadas\":true,"
					+ "\"mikler\":[{\"id\":\"m1\",\"ad\":\"Mikrofon (HyperX Cloud II)\"},{\"id\":\"m2\",\"ad\":\"Mikrofon (Realtek(R) Audio)\"}],"
					+ "\"son\":" + (seviye.equals("dusuk") ? "[]" : son) + "}";
			java.nio.file.Files.writeString(d, "{\"arkadaslar\":[],\"davetler\":[],\"klip\":" + klip + "}", java.nio.charset.StandardCharsets.UTF_8);
			KczClient.LOG.info("KCZ TEST: kayit koprusu {} acik={} mik={}", seviye, acik, mik);
		} catch (Exception e) {
			KczClient.LOG.error("KCZ TEST: kayit koprusu yazilamadi", e);
		}
	}

	private static boolean petYuru = false, giysi = false;
	private static String sec(String l, int i) {
		String[] a = l.split(" ");
		return a[i % a.length];
	}

	private static String giysiler(int i) {
		return !giysi ? "" : ",\"sapka\":\"" + sec("kovboy tac kulaklik bere migfer komando viking sovalye buyucu korsan samuray silindir fes kep boynuz hale astronot parti noel takke balkabak", i) + "\",\"maske\":\""
				+ sec("yok gunes vizor ninjam gaz karmaske kurukafa yok oni pilot yok gecegorus hokey tilki", i) + "\",\"zirh\":\"" + sec("serif plaka siber yok asker samurayz ejder uzay kurk", i) + "\",\""
				+ (i % 2 == 0 ? "pelerin\":\"" + sec("kral ayyildiz kor gece kamuflaj buz simsek galaksi kuru neon karpel albayrak", i / 2) : "sirt\":\"" + sec("kanat melek jet canta mekanik kilic kalkan gitar sadak askercanta balonlar hediye sekerlik bayrakli yarasa", i / 2)) + "\"";
	}

	/** Yandan çekimde oyuncuların tick başına sola gittiği yol */
	private static double petYan = 0;
	private static final List<net.minecraft.client.player.RemotePlayer> PET_OYUNCU = new ArrayList<>();

	private static void komutlar(Minecraft mc, String... l) {
		var s = mc.getSingleplayerServer();
		s.execute(() -> {
			var o = s.getPlayerList().getPlayers().get(0);
			for (String k : l) s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withPosition(o.position()).withEntity(o), k);
		});
	}

	/** Sahte oyuncular ve köprü dosyası (launcher yerine) */
	private static void petOyuncular(Minecraft mc, boolean omuz) {
		String[] p = { "komur", "pamuk", "karabas", "marti", "boncuk", "tik", "tavsan", "muhabbet", "papagan", "baykus", "penguen", "panda", "tilkicik", "sincap", "kaplumbaga", "mini",
				"yildirim", "kuzgun", "ayaz", "pars", "celik", "kor2" };
		StringBuilder b = new StringBuilder("{\"arkadaslar\":[],\"davetler\":[],\"dolabim\":{\"pet\":\"tilkicik\",\"petRenk\":\"#d62f2f\",\"sv\":30,\"yer\":\"" + (omuz ? "omuz" : "yan") + "\"" + (giysi ? ",\"sapka\":\"sovalye\",\"zirh\":\"plaka\",\"pelerin\":\"kral\"" : "") + "},\"kczOyuncular\":[");
		for (int i = 0; i < p.length; i++) b.append(i > 0 ? "," : "").append("{\"ad\":\"Oyuncu" + i + "\",\"uuid\":\"\",\"dolap\":{\"pet\":\"" + p[i] + "\",\"petRenk\":\"" + (i % 5 == 4 ? "#8a4fd8" : "") + "\",\"yer\":\"" + (omuz ? "omuz" : "yan") + "\",\"pet_adi\":\"" + (i % 3 == 0 ? "Boncuk " + i : i % 3 == 1 ? "Şeker" : "") + "\"" + giysiler(i) + "}}");
		try {
			java.nio.file.Files.writeString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("kcz-arkadaslar.json"), b + "]}");
		} catch (java.io.IOException e) {
			KczClient.LOG.error("KCZ TEST: köprü yazılamadı", e);
		}
		if (!PET_OYUNCU.isEmpty()) return;
		for (int i = 0; i < p.length; i++) {
			var o = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Oyuncu" + i));
			o.setId(900000 + i);
			double x = mc.player.getX() + (i % 8 - 3.5) * -2.4, z = mc.player.getZ() + 8 + i / 8 * 3.2;
			o.setPos(x, 201, z);
			o.xo = o.xOld = x;
			o.yo = o.yOld = 201;
			o.zo = o.zOld = z;
			o.setYRot(180);
			o.setYBodyRot(180);
			o.yBodyRotO = 180;
			o.setYHeadRot(180);
			mc.level.addEntity(o);
			PET_OYUNCU.add(o);
		}
	}

	private static void adim(double sn, String ad, Runnable is) {
		ADIMLAR.add(new Adim(sn, ad, is));
	}

	/* ---------- Sunucu şifresi: giriş penceresi (yıldız, Göster, kaydetme, otomatik doldurma), sessiz giriş, yanlış şifre ---------- */

	private static final String GIRIS_PENCERESI = "{\"type\":\"minecraft:notice\",\"title\":\"Giriş Yap\",\"body\":{\"type\":\"minecraft:plain_message\","
			+ "\"contents\":\"Lütfen şifreni yaz\"},\"inputs\":[{\"type\":\"minecraft:text\",\"key\":\"sifre\",\"label\":\"Şifre\"}],"
			+ "\"action\":{\"label\":\"Giriş Yap\",\"action\":{\"type\":\"minecraft:dynamic/run_command\",\"template\":\"login $(sifre)\"}}}";
	private static final String KAYIT_PENCERESI = "{\"type\":\"minecraft:notice\",\"title\":\"Kayıt Ol\",\"inputs\":["
			+ "{\"type\":\"minecraft:text\",\"key\":\"s1\",\"label\":\"Şifre\"},{\"type\":\"minecraft:text\",\"key\":\"s2\",\"label\":\"Şifre (tekrar)\"}],"
			+ "\"action\":{\"label\":\"Kayıt Ol\",\"action\":{\"type\":\"minecraft:dynamic/run_command\",\"template\":\"register $(s1) $(s2)\"}}}";

	private static java.lang.reflect.Field sifreAlan(String ad) throws ReflectiveOperationException {
		var f = Sifreler.class.getDeclaredField(ad);
		f.setAccessible(true);
		return f;
	}

	private static void sifreYaz(String ad, Object deger) {
		try {
			sifreAlan(ad).set(null, deger);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static Object sifreOku(String ad) {
		try {
			return sifreAlan(ad).get(null);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** Sunucudan mesaj gelmiş gibi; dönen: sohbete düşer mi (false = sessiz girişte gizlendi) */
	private static boolean sifreMesaj(String m) {
		try {
			var me = Sifreler.class.getDeclaredMethod("mesajGeldi", net.minecraft.network.chat.Component.class);
			me.setAccessible(true);
			return (boolean) me.invoke(null, net.minecraft.network.chat.Component.literal(m));
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static java.nio.file.Path ayarDosyasi(String ad) {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(ad);
	}

	/** Launcher'a giden istekler (şifre yerine uzunluğu yazılır) */
	private static String istekler() {
		try {
			var p = ayarDosyasi("kcz-davet-istek.json");
			if (!java.nio.file.Files.exists(p)) return "yok";
			return java.nio.file.Files.readString(p).replaceAll("\"sifre\":\"([^\"]*)\"", "\"sifre\":\"<uzunluk>\"");
		} catch (Exception e) {
			return "okunamadi " + e;
		}
	}

	/** Ekrandaki parçalar (kaydırmalı alanların içi dahil) */
	private static void parcalar(List<? extends net.minecraft.client.gui.components.events.GuiEventListener> l,
			List<net.minecraft.client.gui.components.events.GuiEventListener> cikti) {
		for (var g : l) {
			cikti.add(g);
			if (g instanceof net.minecraft.client.gui.components.events.ContainerEventHandler c) parcalar(c.children(), cikti);
		}
	}

	private static List<net.minecraft.client.gui.components.events.GuiEventListener> ekranParcalari() {
		List<net.minecraft.client.gui.components.events.GuiEventListener> l = new ArrayList<>();
		var e = Uyum.ekran();
		if (e != null) parcalar(e.children(), l);
		return l;
	}

	private static List<net.minecraft.client.gui.components.EditBox> kutular() {
		List<net.minecraft.client.gui.components.EditBox> l = new ArrayList<>();
		for (var g : ekranParcalari()) if (g instanceof net.minecraft.client.gui.components.EditBox k) l.add(k);
		return l;
	}

	/** Yazısı bu olan düğmeye bas (26.x: onPress(KeyEvent), yansımayla) */
	private static boolean dugmeBas(String yazi) {
		if (dugmeBas(b -> b.getMessage().getString().equals(yazi))) return true;
		KczClient.LOG.warn("KCZ TEST: düğme bulunamadı: {}", yazi);
		return false;
	}

	/** Koşula uyan ilk görünür düğmeye bas (26.x: onPress(KeyEvent); eski sürümler: onPress()) */
	private static boolean dugmeBas(java.util.function.Predicate<net.minecraft.client.gui.components.Button> kosul) {
		for (var g : ekranParcalari()) {
			if (g instanceof net.minecraft.client.gui.components.Button b && b.visible && kosul.test(b)) {
				try {
					for (var m : net.minecraft.client.gui.components.AbstractButton.class.getMethods()) {
						if (!m.getName().equals("onPress")) continue;
						if (m.getParameterCount() == 0) {
							m.invoke(b);
							return true;
						}
						if (m.getParameterCount() == 1) {
							Class<?> k = Class.forName("net.minecraft.client.input.KeyEvent");
							m.invoke(b, k.getConstructor(int.class, int.class, int.class)
									.newInstance(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0));
							return true;
						}
					}
				} catch (ReflectiveOperationException e) {
					throw new RuntimeException(e);
				}
			}
		}
		return false;
	}

	private static String dugmeler() {
		StringBuilder b = new StringBuilder();
		for (var g : ekranParcalari()) {
			if (g instanceof net.minecraft.client.gui.components.Button d && d.visible) b.append('[').append(d.getMessage().getString()).append("] ");
		}
		return b.toString();
	}

	private static void sifreSenaryosu(Minecraft mc) {
		String oyuncu = mc.getUser().getName();
		adim(2.0, "sifre-hazirla", () -> {
			Ayar.get().sifreHatirla = true;
			Ayar.get().sifreSessiz = true;
			sifreYaz("anahtar", "test.kcz|" + oyuncu.toLowerCase(java.util.Locale.ROOT));
			sifreYaz("girildiZaman", System.currentTimeMillis());
			sifreYaz("girisTamam", 0L);
			try {
				java.nio.file.Files.deleteIfExists(ayarDosyasi("kcz-davet-istek.json"));
				// Launcher yerine sahte köprü (Arkadaslar 2 sn içinde okur → launcher açık sayılır)
				java.nio.file.Files.writeString(ayarDosyasi("kcz-arkadaslar.json"), "{\"arkadaslar\":[],\"davetler\":[]}");
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		// 1) Giriş penceresi: şifre kutusu yıldızlı, yanında Göster
		adim(4.5, "sifre-pencere-ac", () -> com.kcz.client.surum.GirisPenceresi.testAc(GIRIS_PENCERESI));
		adim(5.0, "sifre-yaz", () -> {
			var k = kutular();
			KczClient.LOG.info("KCZ TEST: sifre kutu sayisi {}, dugmeler {}", k.size(), dugmeler());
			if (!k.isEmpty()) k.get(0).setValue("Deneme1234");
		});
		adim(5.4, "sifre-yildizli", () -> foto(mc));
		adim(5.6, "sifre-goster", () -> dugmeBas(Sifreler.gosterYazi()));
		adim(6.0, "sifre-acik", () -> foto(mc));
		adim(6.2, "sifre-gizle", () -> dugmeBas(Sifreler.gosterYazi()));
		// 2) Giriş düğmesi: şifre beklemeye alınır (sunucu kabul edince kaydedilir)
		adim(6.5, "sifre-gonder", () -> {
			dugmeBas("Giriş Yap");
			KczClient.LOG.info("KCZ TEST: gonderince bekleyen={} istek={}", sifreOku("bekleyen") != null, istekler());
		});
		adim(7.0, "sifre-ekran-kapat", () -> Uyum.ekranAc(null));
		adim(7.2, "sifre-basari", () -> {
			boolean gorunur = sifreMesaj("Başarıyla giriş yaptın.");
			KczClient.LOG.info("KCZ TEST: basari sonrasi bekleyen={} gorunur={} (ilk elle giriste true olmali) istek={}", sifreOku("bekleyen") != null,
					gorunur, istekler());
		});
		// 3) Otomatik: launcher şifreyi verir, pencere açılınca doldurulup gönderilir
		adim(7.6, "sifre-otomatik-hazirla", () -> {
			((java.util.Map<?, ?>) sifreOku("bilinen")).clear();
			((java.util.Set<?>) sifreOku("soruldu")).clear();
			sifreYaz("girisTamam", 0L);
			sifreYaz("gonderimSayisi", 0);
			sifreYaz("gonderildi", 0L);
			sifreYaz("girildiZaman", System.currentTimeMillis());
			try {
				java.nio.file.Files.deleteIfExists(ayarDosyasi("kcz-davet-istek.json"));
				java.nio.file.Files.writeString(ayarDosyasi("kcz-sifre.json"),
						"{\"sunucu\":\"test.kcz\",\"oyuncu\":\"" + oyuncu + "\",\"sifre\":\"Deneme1234\"}");
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
		adim(8.4, "sifre-pencere-2", () -> {
			KczClient.LOG.info("KCZ TEST: launcher cevabi okundu mu: kayitli={}", Sifreler.otomatikSifre() != null);
			com.kcz.client.surum.GirisPenceresi.testAc(GIRIS_PENCERESI);
		});
		adim(9.0, "sifre-otomatik-sonuc", () -> {
			var e = Uyum.ekran();
			KczClient.LOG.info("KCZ TEST: otomatik gonderim sayisi={} ekran={}", sifreOku("gonderimSayisi"),
					e == null ? "yok" : e.getClass().getSimpleName());
			foto(mc);
		});
		adim(9.3, "sifre-ekran-kapat-2", () -> Uyum.ekranAc(null));
		// 4) Sessiz giriş: giriş mesajları gizlenir; kayıtlı şifre tutmazsa görünür ve bir daha denenmez
		adim(9.6, "sifre-sessiz", () -> {
			boolean m1 = sifreMesaj("ɪᴘ ᴀᴅʀᴇꜱɪɴ ᴅᴏɢʀᴜʟᴀɴᴀᴍᴀᴅɪ");
			boolean m2 = sifreMesaj("ʟᴜᴛꜰᴇɴ ꜱᴜɴᴜᴄᴜʏᴀ ɢɪʀɪꜱ ʏᴀᴘɪɴ! /Login <şifre>");
			boolean m3 = sifreMesaj("Başarıyla giriş yaptın.");
			boolean m4 = sifreMesaj("[✔] ɢɪʀɪꜱ ʙᴀꜱᴀʀɪʟɪ");
			KczClient.LOG.info("KCZ TEST: sessiz giris: mesajlar gorunur mu {} {} {} {} (hepsi false olmali)", m1, m2, m3, m4);
		});
		adim(9.8, "sifre-yanlis", () -> {
			sifreYaz("girisTamam", 0L);
			try {
				java.nio.file.Files.deleteIfExists(ayarDosyasi("kcz-davet-istek.json"));
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			sifreYaz("gonderildi", System.currentTimeMillis());
			boolean m = sifreMesaj("Yanlış şifre! Tekrar dene.");
			boolean sonra = sifreMesaj("ʟᴜᴛꜰᴇɴ ꜱᴜɴᴜᴄᴜʏᴀ ɢɪʀɪꜱ ʏᴀᴘɪɴ! /Login <şifre>");
			KczClient.LOG.info("KCZ TEST: yanlis: mesaj gorunur={} kayitli artik={} sonraki istem gorunur={} istek={}", m,
					Sifreler.otomatikSifre() != null, sonra, istekler());
		});
		// 5) Kayıt penceresi: iki kutu, Güçlü şifre
		adim(10.2, "sifre-kayit-ac", () -> com.kcz.client.surum.GirisPenceresi.testAc(KAYIT_PENCERESI));
		adim(10.8, "sifre-kayit", () -> {
			KczClient.LOG.info("KCZ TEST: kayit dugmeler {}", dugmeler());
			foto(mc);
		});
		adim(11.0, "sifre-guclu", () -> {
			dugmeBas(Dil.t("Güçlü şifre"));
			var k = kutular();
			KczClient.LOG.info("KCZ TEST: guclu sifre: kutular ayni={} uzunluk={}", k.size() == 2 && k.get(0).getValue().equals(k.get(1).getValue()),
					k.isEmpty() ? 0 : k.get(0).getValue().length());
		});
		adim(11.4, "sifre-guclu-foto", () -> foto(mc));
		adim(11.6, "sifre-kayit-kapat", () -> Uyum.ekranAc(null));
		// 6) Sohbette /register: Güçlü şifre düğmesi
		adim(12.0, "sifre-sohbet-ac", () -> {
			// 26.x: ChatScreen(String, boolean); eski sürümler: ChatScreen(String)
			try {
				var c = net.minecraft.client.gui.screens.ChatScreen.class;
				try {
					Uyum.ekranAc(c.getConstructor(String.class, boolean.class).newInstance("/register ", false));
				} catch (NoSuchMethodException e) {
					Uyum.ekranAc(c.getConstructor(String.class).newInstance("/register "));
				}
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
		adim(12.6, "sifre-sohbet-guclu", () -> {
			KczClient.LOG.info("KCZ TEST: sohbet dugmeler {}", dugmeler());
			dugmeBas(Dil.t("Güçlü şifre"));
		});
		adim(13.0, "sifre-sohbet-foto", () -> foto(mc));
		adim(13.4, "sifre-sohbet-kapat", () -> Uyum.ekranAc(null));
	}

	/* ---------- 3D tekrar testi: kaydet → bitir → izle (kamera modları, menü, geri sarma, hız) ---------- */

	/** Tekrar sınıflarına yansımayla (eski sürümlerde tekrar yok, test yine derlensin) */
	private static Object cagir(String sinif, Object hedef, String metod, Object... arg) {
		try {
			Class<?> c = Class.forName("com.kcz.client.tekrar." + sinif);
			for (var m : c.getDeclaredMethods()) {
				if (m.getName().equals(metod) && m.getParameterCount() == arg.length) {
					m.setAccessible(true);
					return m.invoke(hedef, arg);
				}
			}
			throw new NoSuchMethodException(sinif + "." + metod);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static Object oynatici() {
		return cagir("Oynatici", null, "aktif");
	}

	private static void kameraSec(String mod) {
		try {
			Class<?> e = Class.forName("com.kcz.client.tekrar.Kamera$Mod");
			for (Object o : e.getEnumConstants()) if (((Enum<?>) o).name().equals(mod)) cagir("Kamera", null, "sec", o);
		} catch (ReflectiveOperationException ex) {
			throw new RuntimeException(ex);
		}
	}

	/** Kol sallama: 26.2 swing(el), 26.3 swing(el, saldırı animasyonu, bool) — yansımayla, test iki sürümde de derlensin */
	private static void kolSalla(net.minecraft.world.entity.player.Player p) {
		var el = net.minecraft.world.InteractionHand.MAIN_HAND;
		try {
			for (var m : p.getClass().getMethods()) {
				if (!m.getName().equals("swing")) continue;
				var t = m.getParameterTypes();
				if (t.length == 1 && t[0] == net.minecraft.world.InteractionHand.class) {
					m.invoke(p, el);
					return;
				}
				if (t.length == 3 && t[0] == net.minecraft.world.InteractionHand.class) {
					var esya = p.getMainHandItem();
					m.invoke(p, el, esya.getClass().getMethod("getAttackAnimation").invoke(esya), false);
					return;
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static void komut(Minecraft mc, String k) {
		var s = mc.getSingleplayerServer();
		if (s != null) s.execute(() -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), k));
	}

	private record TekrarAdim(int tik, String ad, Runnable is) {
	}

	private static final List<TekrarAdim> TEKRAR = new ArrayList<>();
	private static int tekrarTik = 0, tekrarSira = 0, bekleTik = 0;
	private static boolean izlemede = false;

	private static void tekrarSenaryosu(Minecraft mc) {
		// 1) Dünyada: hazırlık, kayıt, hareket, kaydı bitir
		adim(2.0, "tekrar-hazirla", () -> {
			komut(mc, "time set day");
			komut(mc, "weather clear");
			komut(mc, "gamemode creative @p");
			komut(mc, "item replace entity @p weapon.mainhand with minecraft:diamond_sword");
			double yaw = Math.toRadians(mc.player.getYRot());
			double fx = -Math.sin(yaw), fz = Math.cos(yaw);
			for (int i = 0; i < 3; i++) {
				komut(mc, String.format(java.util.Locale.ROOT, "summon minecraft:pig %.2f %.2f %.2f", mc.player.getX() + fx * (6 + i * 2),
						mc.player.getY(), mc.player.getZ() + fz * (6 + i * 2)));
			}
		});
		adim(3.0, "tekrar-kayit-basla", () -> cagir("Tekrar", null, "kayitTusu", mc));
		adim(3.6, "tekrar-kayit-gosterge", () -> foto(mc));
		for (int i = 0; i < 28; i++) {
			int n = i;
			adim(4.0 + i * 0.25, "yuru", () -> {
				var p = mc.player;
				double yaw = Math.toRadians(p.getYRot());
				p.setPos(p.getX() - Math.sin(yaw) * 0.45, p.getY(), p.getZ() + Math.cos(yaw) * 0.45);
				p.setYRot(p.getYRot() + 4f);
				if (n % 4 == 0) kolSalla(p);
			});
		}
		adim(6.0, "tekrar-blok", () -> komut(mc, "setblock ~2 ~ ~2 minecraft:gold_block"));
		adim(7.5, "tekrar-esya", () -> komut(mc, "item replace entity @p weapon.mainhand with minecraft:golden_axe"));
		adim(11.5, "tekrar-kayit-bitir", () -> cagir("Tekrar", null, "kayitTusu", mc));
		adim(13.0, "tekrar-ac", () -> {
			try (var s = java.nio.file.Files.list(mc.gameDirectory.toPath().resolve("kcz-tekrarlar"))) {
				var son = s.filter(p -> p.toString().endsWith(".kcztekrar")).max(java.util.Comparator.comparingLong(p -> p.toFile().lastModified()))
						.orElseThrow();
				KczClient.LOG.info("KCZ TEST: tekrar dosyası {} ({} bayt)", son.getFileName(), java.nio.file.Files.size(son));
				izlemede = true;
				Object h = cagir("Oynatici", null, "ac", son);
				KczClient.LOG.info("KCZ TEST: tekrar açıldı, hata={}", h);
			} catch (Exception e) {
				KczClient.LOG.error("KCZ TEST: tekrar açılamadı", e);
				mc.stop();
			}
		});
		// 2) İzlerken (tik: tekrar oynarken sayılır; yüklenirken / sararken durur)
		tadim(20, "izle-serbest", () -> foto(mc));
		tadim(30, "kamera-arka", () -> kameraSec("ARKA"));
		tadim(50, "izle-arka", () -> foto(mc));
		tadim(60, "kamera-goz", () -> kameraSec("GOZ"));
		tadim(80, "izle-goz", () -> foto(mc));
		tadim(90, "kamera-etraf", () -> kameraSec("ETRAF"));
		tadim(110, "izle-etraf-1", () -> foto(mc));
		tadim(130, "izle-etraf-2", () -> foto(mc));
		tadim(140, "kamera-sinema", () -> kameraSec("SINEMA"));
		tadim(170, "izle-sinema", () -> foto(mc));
		tadim(175, "menu-ac", () -> cagir("Tekrar", null, "menuAc"));
		tadim(195, "izle-menu", () -> foto(mc));
		tadim(200, "menu-kapat", () -> Uyum.ekranAc(null));
		tadim(205, "kamera-serbest", () -> kameraSec("SERBEST"));
		tadim(210, "geri-sar", () -> cagir("Oynatici", oynatici(), "git", 500L));
		tadim(230, "izle-geri-sarildi", () -> foto(mc));
		tadim(235, "hiz-4", () -> cagir("Oynatici", oynatici(), "hizAyarla", 4f));
		tadim(260, "izle-hiz-4", () -> foto(mc));
		tadim(265, "liste-ac", () -> Uyum.ekranAc((net.minecraft.client.gui.screens.Screen) yeniListe()));
		tadim(290, "izle-liste", () -> foto(mc));
		tadim(300, "bitir", mc::stop);
		ClientTickEvents.END_CLIENT_TICK.register(OyunTesti::tekrarTik);
	}

	private static Object yeniListe() {
		try {
			return Class.forName("com.kcz.client.tekrar.TekrarlarEkrani").getConstructor(net.minecraft.client.gui.screens.Screen.class).newInstance((Object) null);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	private static void tadim(int tik, String ad, Runnable is) {
		TEKRAR.add(new TekrarAdim(tik, ad, is));
	}

	private static void tekrarTik(Minecraft mc) {
		if (!izlemede) return;
		// Güvenlik: 90 sn içinde bitmezse kapat
		if (++bekleTik > 20 * 90) {
			KczClient.LOG.error("KCZ TEST: tekrar zaman aşımı");
			mc.stop();
			return;
		}
		Object o = oynatici();
		if (o == null || mc.player == null || mc.level == null) return;
		boolean yukleniyor = (Boolean) cagir("Oynatici", o, "yukleniyor");
		var e = Uyum.ekran();
		boolean ekranSerbest = e == null || !(e instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
				|| e instanceof net.minecraft.client.gui.screens.GenericMessageScreen);
		if (yukleniyor || !ekranSerbest) return;
		tekrarTik++;
		while (tekrarSira < TEKRAR.size() && tekrarTik >= TEKRAR.get(tekrarSira).tik()) {
			TekrarAdim a = TEKRAR.get(tekrarSira++);
			KczClient.LOG.info("KCZ TEST: {} (zaman={} ms, kamera={}, ekran={})", a.ad(), cagir("Oynatici", o, "gecen"), cagir("Kamera", null, "mod"),
					e == null ? "yok" : e.getClass().getSimpleName());
			try {
				a.is().run();
			} catch (Throwable t) {
				KczClient.LOG.error("KCZ TEST: {} HATA", a.ad(), t);
			}
		}
	}

	/* ---------- Hesap geçişinde sunucu doku paketi: yerel sunucu + zorunlu test paketi (PAKET-TESTI.ps1) ----------
	   1) ilk giriş (paket 1 kez yüklenir)  2) eski yol: normal çık + aynı sunucuya gir (2 yükleme beklenir)
	   3) KCZ hesap geçişi ×2 (0 yükleme beklenir, sunucu zorunlu paketi kabul etmiş sayıp içeri almalı)
	   4) normal çıkış (paket kalkar: 1 yükleme)
	   5-7) sunucunun göndermediği ek paket: hesap geçişinden 20 sn sonra kaldırılır (1 yükleme), sunucunun paketi kalır
	   8) sunucuya dönülemeyen geçiş (kapalı adres): menüde tutulan paket kaldırılır (1 yükleme)
	   Sürümden bağımsız derlensin diye oyunun iç alanları yansımayla okunur. */
	private static final java.util.Set<Integer> MENU_ASAMALARI = java.util.Set.of(4, 8);
	private static final java.util.Set<Integer> CIKIS_ASAMALARI = java.util.Set.of(1, 2, 3, 5, 7);
	private static int paketAsama = 0, yuklemeSayisi = 0;
	private static long paketBasla = 0, paketZaman = 0;
	private static boolean sunucudanCikti = false;
	private static Object oncekiKatman = null;
	private static net.minecraft.client.multiplayer.ServerData testSunucu;

	private static void paketTik(Minecraft mc) {
		long simdi = System.currentTimeMillis();
		// Her yükleme yeni bir LoadingOverlay açar; arka arkaya iki yükleme arada boşluk bırakmayabilir: nesneye bakılır
		Object katman = yuklemeKatmani(mc);
		boolean yukleme = katman != null;
		if (yukleme && katman != oncekiKatman) KczClient.LOG.info("KCZ TEST: doku yüklemesi başladı (bu adımda #{})", ++yuklemeSayisi);
		oncekiKatman = katman;
		var e = Uyum.ekran();
		if (e != null && e.getClass().getSimpleName().equals("PackConfirmScreen")) {
			boolean b = dugmeBas(d -> d.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
					&& (t.getKey().equals("gui.yes") || t.getKey().equals("gui.proceed")));
			KczClient.LOG.info("KCZ TEST: sunucunun paket sorusu kabul edildi={}", b);
		}
		if (mc.level == null) sunucudanCikti = true;
		if (simdi - paketBasla > 300_000) {
			KczClient.LOG.error("KCZ TEST: paket testi zaman aşımı (aşama {}, ekran {})", paketAsama, e == null ? "yok" : e.getClass().getSimpleName());
			mc.stop();
			return;
		}
		boolean hazir;
		if (MENU_ASAMALARI.contains(paketAsama)) hazir = mc.level == null && e != null;
		else hazir = mc.player != null && mc.level != null && e == null && (!CIKIS_ASAMALARI.contains(paketAsama) || sunucudanCikti);
		if (!hazir || yukleme) {
			paketZaman = 0;
			return;
		}
		// Yerleşsin: 4 sn boyunca yükleme başlamasın (7: sunucunun göndermediği paketin 20 sn'lik süresi de dolsun)
		if (paketZaman == 0) paketZaman = simdi;
		if (simdi - paketZaman < (paketAsama == 7 ? 24_000 : 4000)) return;
		String ad = mc.getUser().getName();
		switch (paketAsama) {
		case 0 -> {
			testSunucu = mc.getCurrentServer();
			KczClient.LOG.info("KCZ TEST: ilk giriş ad={} sunucu={} paket=[{}] yükleme={} (oyun açılışı + paket = 2 olmalı)", ad,
					testSunucu == null ? null : testSunucu.ip, paketDurumu(mc), yuklemeSayisi);
			foto(mc);
			paketAdim(1);
			sunucudanCiktir(mc);
			com.kcz.client.surum.HesapKatmani.baglan(mc, testSunucu);
		}
		case 1 -> {
			KczClient.LOG.info("KCZ TEST: eski yol (normal çık + gir) ad={} paket=[{}] yükleme={} (2 olmalı)", ad, paketDurumu(mc), yuklemeSayisi);
			paketAdim(2);
			Hesaplar.cevrimdisiGec(mc, "KczIkinci");
		}
		case 2 -> {
			KczClient.LOG.info("KCZ TEST: hesap geçişi 1 ad={} (KczIkinci olmalı) paket=[{}] yükleme={} (0 olmalı) bekleyen={}", ad,
					paketDurumu(mc), yuklemeSayisi, tutulanPaket());
			foto(mc);
			paketAdim(3);
			Hesaplar.cevrimdisiGec(mc, "KczUcuncu");
		}
		case 3 -> {
			KczClient.LOG.info("KCZ TEST: hesap geçişi 2 ad={} (KczUcuncu olmalı) paket=[{}] yükleme={} (0 olmalı) bekleyen={}", ad,
					paketDurumu(mc), yuklemeSayisi, tutulanPaket());
			paketAdim(4);
			sunucudanCiktir(mc);
		}
		case 4 -> {
			KczClient.LOG.info("KCZ TEST: normal çıkış paket=[{}] (aktif kalmamalı) yükleme={} (1 olmalı) bekleyen={}", paketDurumu(mc),
					yuklemeSayisi, tutulanPaket());
			paketAdim(5);
			com.kcz.client.surum.HesapKatmani.baglan(mc, testSunucu);
		}
		case 5 -> {
			KczClient.LOG.info("KCZ TEST: yeniden girildi ad={} paket=[{}]", ad, paketDurumu(mc));
			paketAdim(6);
			ekPaketYukle(mc);
		}
		case 6 -> {
			KczClient.LOG.info("KCZ TEST: ek paket yüklendi paket=[{}] (2 ACTIVE olmalı) yükleme={} (1 olmalı)", paketDurumu(mc), yuklemeSayisi);
			paketAdim(7);
			Hesaplar.cevrimdisiGec(mc, "KczDorduncu");
		}
		case 7 -> {
			KczClient.LOG.info("KCZ TEST: göndermediği paket ad={} paket=[{}] (1 ACTIVE olmalı) yükleme={} (1 olmalı) bekleyen={} (0 olmalı)", ad,
					paketDurumu(mc), yuklemeSayisi, tutulanPaket());
			paketAdim(8);
			// Sunucu kapanmış gibi: geçişten sonra bağlanılamasın
			mc.getCurrentServer().ip = "127.0.0.1:25598";
			Hesaplar.cevrimdisiGec(mc, "KczBesinci");
		}
		case 8 -> {
			KczClient.LOG.info("KCZ TEST: dönülemeyen geçiş ekran={} paket=[{}] (aktif kalmamalı) yükleme={} (1 olmalı) bekleyen={} (0 olmalı)",
					e.getClass().getSimpleName(), paketDurumu(mc), yuklemeSayisi, tutulanPaket());
			testSunucu.ip = "127.0.0.1:25599";
			paketAsama = 9;
			mc.stop();
		}
		default -> {
		}
		}
	}

	/** Sunucunun hiç göndermediği bir paketi yerelden yükle (hesap geçişinde tutulur, sunucu göndermeyince kalkmalı) */
	private static void ekPaketYukle(Minecraft mc) {
		try {
			Object kaynak = Minecraft.class.getMethod("getDownloadedPackSource").invoke(mc);
			java.nio.file.Path oyun = mc.gameDirectory.toPath().toAbsolutePath().normalize();
			java.nio.file.Path zip = oyun.resolveSibling(oyun.getFileName() + "-paket").resolve("kcz-test-paket.zip");
			kaynak.getClass().getMethod("pushLocalPack", java.util.UUID.class, java.nio.file.Path.class).invoke(kaynak,
					java.util.UUID.fromString("6b637a00-7465-4573-b400-706161657402"), zip);
			KczClient.LOG.info("KCZ TEST: sunucunun göndermediği ek paket eklendi ({}, var={})", zip.getFileName(), java.nio.file.Files.exists(zip));
		} catch (ReflectiveOperationException ex) {
			throw new RuntimeException(ex);
		}
	}

	private static void paketAdim(int a) {
		paketAsama = a;
		paketZaman = 0;
		yuklemeSayisi = 0;
		sunucudanCikti = false;
		KczClient.LOG.info("KCZ TEST: paket aşama {}", a);
	}

	/** Oyunun kendi "Bağlantıyı kes" yolu (paketleri kaldırır) */
	private static void sunucudanCiktir(Minecraft mc) {
		try {
			Minecraft.class.getMethod("disconnectFromWorld", net.minecraft.network.chat.Component.class).invoke(mc,
					net.minecraft.network.chat.Component.literal("test"));
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** Açık doku yükleme ekranı (LoadingOverlay) ya da null: 26.x gui.overlay(), eski sürümler getOverlay() */
	private static Object yuklemeKatmani(Minecraft mc) {
		try {
			Object o = null;
			boolean bulundu = false;
			for (var m : Minecraft.class.getMethods()) {
				if (m.getName().equals("getOverlay") && m.getParameterCount() == 0) {
					o = m.invoke(mc);
					bulundu = true;
				}
			}
			if (!bulundu) {
				Object gui = Minecraft.class.getField("gui").get(mc);
				o = gui.getClass().getMethod("overlay").invoke(gui);
			}
			return o instanceof net.minecraft.client.gui.screens.LoadingOverlay ? o : null;
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static Object alan(Object o, String ad) throws ReflectiveOperationException {
		var f = o.getClass().getDeclaredField(ad);
		f.setAccessible(true);
		return f.get(o);
	}

	/** Sunucu paketleri: durum (ACTIVE/INACTIVE/PENDING) + kaldırılma sebebi */
	private static String paketDurumu(Minecraft mc) {
		try {
			Object kaynak = Minecraft.class.getMethod("getDownloadedPackSource").invoke(mc);
			StringBuilder b = new StringBuilder();
			for (Object p : (List<?>) alan(alan(kaynak, "manager"), "packs")) {
				Object neden = alan(p, "removalReason");
				b.append(alan(p, "activationStatus")).append(neden == null ? "" : "/" + neden).append(' ');
			}
			return b.toString().trim();
		} catch (ReflectiveOperationException e) {
			return "okunamadı: " + e;
		}
	}

	private static String tutulanPaket() {
		try {
			return String.valueOf(Class.forName("com.kcz.client.surum.PaketKoruma").getMethod("tutulanSayisi").invoke(null));
		} catch (ReflectiveOperationException e) {
			return "yok";
		}
	}

	private static boolean fpsDon = false;
	private static int dunyaAdimi = 0, bekle = 0;

	/** Dünya verilmediyse (eski sürümler): ana menüden yeni bir dünya oluşturur, "Yeni dünya oluştur"a basar */
	private static void dunyaKur(Minecraft mc) {
		if (System.getProperty("kcz.yeniDunya") == null || mc.level != null) return;
		var ekran = Uyum.ekran();
		if (++bekle < 40) return;
		try {
			if (dunyaAdimi == 0 && ekran instanceof net.minecraft.client.gui.screens.TitleScreen) {
				dunyaAdimi = 1;
				bekle = 0;
				Class<?> c = Class.forName("net.minecraft.client.gui.screens.worldselection.CreateWorldScreen");
				for (var m : c.getMethods()) {
					if (m.getName().equals("openFresh") && m.getParameterCount() == 2) {
						// Eski sürümler: (Minecraft, Screen); 26.x: (Minecraft, Runnable geri dönüş)
						Object geri = m.getParameterTypes()[1] == Runnable.class ? (Runnable) () -> Uyum.ekranAc(ekran) : ekran;
						m.invoke(null, mc, geri);
						KczClient.LOG.info("KCZ TEST: yeni dünya ekranı açıldı");
						break;
					}
				}
			} else if (dunyaAdimi == 1 && ekran != null && ekran.getClass().getSimpleName().equals("CreateWorldScreen")) {
				for (var w : Uyum.ekranParcalari(ekran)) {
					if (w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
							&& t.getKey().equals("selectWorld.create")) {
						dunyaAdimi = 2;
						// Eski sürümler: onPress(); 26.x: onPress(InputWithModifiers) — girdi kullanılmıyor, null verilir
						for (var m : net.minecraft.client.gui.components.AbstractButton.class.getMethods()) {
							if (!m.getName().equals("onPress")) continue;
							if (m.getParameterCount() == 0) m.invoke(w);
							else if (m.getParameterCount() == 1) m.invoke(w, (Object) null);
							else continue;
							break;
						}
						KczClient.LOG.info("KCZ TEST: yeni dünya oluşturuluyor");
						break;
					}
				}
			}
		} catch (ReflectiveOperationException e) {
			KczClient.LOG.error("KCZ TEST: dünya kurulamadı", e);
			dunyaAdimi = 9;
		}
	}

	private static String sonEkran = "";

	private static void tik(Minecraft mc) {
		dunyaKur(mc);
		if (fpsDon && mc.player != null) mc.player.setYRot(mc.player.getYRot() + 0.9f);
		if (petYuru) for (var o : PET_OYUNCU) {
			o.setPos(o.getX() + petYan, o.getY(), o.getZ() - (petYan > 0 ? 0 : 0.1));
			o.setYBodyRot(petYan > 0 ? -90 : 180);
		}
		var e = Uyum.ekran();
		String ad = e == null ? "yok" : e.getClass().getSimpleName();
		if (!ad.equals(sonEkran)) {
			KczClient.LOG.info("KCZ TEST: ekran değişti {} -> {}", sonEkran, ad);
			sonEkran = ad;
		}
		if (mc.player == null || mc.level == null) return;
		long simdi = System.nanoTime();
		if (basla == 0L) {
			// Yükleme ekranı kapanmadan sayma
			if (Uyum.ekran() != null) return;
			basla = simdi;
			KczClient.LOG.info("KCZ TEST: dünyaya girildi, escKamera={}", Ayar.get().escKamera);
			for (var m : net.minecraft.client.Camera.class.getDeclaredMethods()) {
				if (m.getName().contains("kcz")) KczClient.LOG.info("KCZ TEST: Camera mixin metodu {}", m.getName());
			}
		}
		double gecen = (simdi - basla) / 1e9;
		while (sira < ADIMLAR.size() && gecen >= ADIMLAR.get(sira).sn()) {
			Adim a = ADIMLAR.get(sira++);
			KczClient.LOG.info("KCZ TEST: {} (ekran={}, kamera disarida={}, hesapla cagri={})", a.ad(),
					Uyum.ekran() == null ? "yok" : Uyum.ekran().getClass().getSimpleName(), EscKamera.disarida(), EscKamera.cagri);
			try {
				a.is().run();
			} catch (Throwable t) {
				KczClient.LOG.error("KCZ TEST: {} HATA", a.ad(), t);
			}
		}
	}

	private static void foto(Minecraft mc) {
		Screenshot.grab(mc.gameDirectory, Uyum.anaHedef(mc),m -> KczClient.LOG.info("KCZ TEST: foto {}", m.getString()));
	}
}
