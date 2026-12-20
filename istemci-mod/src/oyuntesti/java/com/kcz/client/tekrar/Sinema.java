package com.kcz.client.tekrar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.kcz.client.KczClient;
import com.kcz.client.surum.Uyum;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;

/**
 * Geliştirici: sinematik çekim kumandası (-PoyunTesti=sinema). Oyun klasöründeki sinema-komut.txt'ye eklenen
 * satırları sırayla yapar; sonuçlar kayıtta "KCZ SINEMA:" satırları. Yayın jar'ına girmez.
 */
public final class Sinema {
	private Sinema() {
	}

	private static Path dosya;
	private static int okunan = 0;
	private static int bekleTik = 0;
	private static int ileriTik = 0;

	public static void baslat() {
		ClientTickEvents.END_CLIENT_TICK.register(Sinema::tik);
	}

	private static void log(String s, Object... a) {
		KczClient.LOG.info("KCZ SINEMA: " + s, a);
	}

	private static void tik(Minecraft mc) {
		if (dosya == null) {
			dosya = mc.gameDirectory.toPath().resolve("sinema-komut.txt");
			try {
				Files.writeString(dosya, "", StandardCharsets.UTF_8);
			} catch (Exception e) {
				log("dosya yazılamadı {}", e.toString());
			}
		}
		if (ileriTik > 0 && --ileriTik == 0) mc.options.keyUp.setDown(false);
		if (ileriTik > 0) mc.options.keyUp.setDown(true);
		if (bekleTik > 0) {
			bekleTik--;
			return;
		}
		List<String> l;
		try {
			l = Files.readAllLines(dosya, StandardCharsets.UTF_8);
		} catch (Exception e) {
			return;
		}
		while (okunan < l.size() && bekleTik == 0) {
			String k = l.get(okunan++).trim();
			if (k.isEmpty()) continue;
			log("> {}", k);
			try {
				yap(mc, k);
			} catch (Throwable t) {
				log("HATA {}: {}", k, t.toString());
			}
		}
	}

	private static double d(String s) {
		return Double.parseDouble(s);
	}

	private static void yap(Minecraft mc, String k) throws Exception {
		String[] p = k.split("\\s+");
		var o = mc.player;
		switch (p[0]) {
		case "bekle" -> bekleTik = (int) Math.round(d(p[1]) * 20);
		case "sohbet" -> o.connection.sendChat(k.substring(7));
		case "durum" -> durum(mc);
		case "foto" -> Screenshot.grab(mc.gameDirectory, p[1] + ".png", Uyum.anaHedef(mc), 1, m -> log("foto {}", m.getString()));
		case "slot" -> o.getInventory().setSelectedSlot(Integer.parseInt(p[1]));
		case "kullan" -> mc.gameMode.useItem(o, InteractionHand.MAIN_HAND);
		case "tikla" -> {
			if (Uyum.ekran() instanceof AbstractContainerScreen<?> s) {
				mc.gameMode.handleContainerInput(s.getMenu().containerId, Integer.parseInt(p[1]), 0, ContainerInput.PICKUP, o);
			} else log("kap ekranı açık değil");
		}
		case "kapat" -> Uyum.ekranAc(null);
		case "bak" -> {
			o.setYRot((float) d(p[1]));
			o.setXRot((float) d(p[2]));
		}
		case "ileri" -> ileriTik = (int) Math.round(d(p[1]) * 20);
		case "kayit" -> Tekrar.kayitTusu(mc);
		case "ac" -> log("tekrar açıldı, hata={}", Oynatici.ac(Path.of(k.substring(3).trim())));
		case "kam" -> {
			// İzlerken serbest kamera: oyuncuyu (izleyici) taşı
			o.setPos(d(p[1]), d(p[2]), d(p[3]));
			o.setYRot((float) d(p[4]));
			o.setXRot((float) d(p[5]));
			o.yRotO = o.getYRot();
			o.xRotO = o.getXRot();
		}
		case "git" -> Oynatici.aktif().git(Long.parseLong(p[1]));
		case "dur" -> Oynatici.aktif().durdur(true);
		case "oynat" -> Oynatici.aktif().durdur(false);
		case "video" -> {
			TekrarVideo.fps = p.length > 1 ? Integer.parseInt(p[1]) : 30;
			TekrarVideo.boyut = p.length > 2 ? Integer.parseInt(p[2]) : 0;
			TekrarVideo.kalite = 0;
			log("video: {}", TekrarVideo.baslat(mc));
		}
		case "uc" -> {
			o.getAbilities().flying = true;
			o.onUpdateAbilities();
		}
		case "parca" -> log("yüklü parça {}, görüş {}", mc.level.getChunkSource().getLoadedChunksCount(), mc.options.getEffectiveRenderDistance());
		case "hud" -> mc.gui.hud.toggle();
		case "cik" -> mc.stop();
		default -> {
			if (k.startsWith("/")) o.connection.sendCommand(k.substring(1));
			else log("bilinmeyen komut");
		}
		}
	}

	private static void durum(Minecraft mc) {
		var o = mc.player;
		if (o == null) {
			log("oyuncu yok, ekran={}", Uyum.ekran() == null ? "yok" : Uyum.ekran().getClass().getSimpleName());
			return;
		}
		log("konum {} {} {} bakış {} {} boyut={} mod={} fps={}", String.format(Locale.ROOT, "%.2f", o.getX()), String.format(Locale.ROOT, "%.2f", o.getY()),
				String.format(Locale.ROOT, "%.2f", o.getZ()), String.format(Locale.ROOT, "%.1f", o.getYRot()), String.format(Locale.ROOT, "%.1f", o.getXRot()),
				mc.level.dimension(), mc.gameMode.getPlayerMode(), mc.getFps());
		var e = Uyum.ekran();
		log("ekran={} başlık={}", e == null ? "yok" : e.getClass().getSimpleName(), e == null ? "" : e.getTitle().getString());
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < 9; i++) {
			var it = o.getInventory().getItem(i);
			if (!it.isEmpty()) b.append(i).append('=').append(it.getHoverName().getString()).append(' ');
		}
		log("elde: {} (seçili {})", b, o.getInventory().getSelectedSlot());
		if (e instanceof AbstractContainerScreen<?> s) {
			StringBuilder c = new StringBuilder();
			var sl = s.getMenu().slots;
			for (int i = 0; i < sl.size(); i++) {
				var it = sl.get(i).getItem();
				if (!it.isEmpty()) c.append(i).append('=').append(it.getHoverName().getString()).append(" | ");
			}
			log("kap: {}", c);
		}
		StringBuilder n = new StringBuilder();
		for (var pi : o.connection.getOnlinePlayers()) n.append(pi.getProfile().name()).append(' ');
		log("oyuncular: {}", n);
		Oynatici op = Oynatici.aktif();
		if (op != null) log("tekrar: zaman={} süre={} geçen={} yükleniyor={}", op.zaman(), op.sure(), op.gecen(), op.yukleniyor());
	}
}
