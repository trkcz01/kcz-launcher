package com.kcz.client;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.surum.Doku;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * İsimle (çevrimdışı) hesabın skini. Launcher oyunu açarken config/kcz-skin-&lt;ad&gt;.json + .png yazar
 * (Dolap'ta bu hesaba giydirilen skin, yoksa aynı isimdeki Minecraft oyuncusunun skini; 64x64'e
 * çevrilmiş). Dosya hesap adına göre: aynı klasörden iki oyun (iki hesap) açılınca birbirini ezmez.
 * Sunucu oyuncuya skin vermediyse (tek oyunculu, skin eklentisi olmayan sunucu) oyuncu bu
 * skinle görünür. Sadece bu bilgisayarda: diğer oyuncular sunucunun verdiğini görür.
 */
public final class YerelSkin {
	private YerelSkin() {
	}

	private static boolean okundu, bozuk;
	private static String ad;
	private static boolean ince;
	private static Doku doku;
	private static Path png;

	private static Path klasor() {
		return FabricLoader.getInstance().getConfigDir();
	}

	private static void oku() {
		okundu = true;
		try {
			// Bu oyunun hesabına ait dosya; yoksa eski launcher'ın tek dosyası
			String kok = "kcz-skin-" + Minecraft.getInstance().getUser().getName().toLowerCase(java.util.Locale.ROOT);
			if (!Files.isRegularFile(klasor().resolve(kok + ".json"))) kok = "kcz-skin";
			Path j = klasor().resolve(kok + ".json");
			png = klasor().resolve(kok + ".png");
			if (!Files.isRegularFile(j) || !Files.isRegularFile(png)) return;
			JsonObject o = JsonParser.parseString(Files.readString(j, StandardCharsets.UTF_8)).getAsJsonObject();
			String a = o.has("ad") ? o.get("ad").getAsString() : "";
			ince = o.has("ince") && o.get("ince").getAsBoolean();
			ad = a.isEmpty() ? null : a;
		} catch (Throwable t) {
			ad = null;
			KczClient.LOG.warn("KCZ skin bilgisi okunamadı: {}", t.toString());
		}
	}

	/**
	 * Bu profil oyuncunun kendi isimle hesabıysa ve sunucu ona skin vermediyse skin dokusu, değilse null.
	 * PlayerInfo'dan her karede çağrılır: önce ucuz denetimler.
	 */
	public static Doku icin(String profilAdi, UUID profilId, boolean sunucuSkini) {
		if (bozuk || sunucuSkini) return null;
		if (!okundu) oku();
		if (ad == null || profilAdi == null || !ad.equalsIgnoreCase(profilAdi)) return null;
		Minecraft mc = Minecraft.getInstance();
		if (!ad.equalsIgnoreCase(mc.getUser().getName()) || profilId == null || !profilId.equals(mc.getUser().getProfileId())) return null;
		if (doku == null) {
			try (InputStream in = Files.newInputStream(png)) {
				NativeImage img = NativeImage.read(in);
				if (img.getWidth() != 64 || img.getHeight() != 64) {
					img.close();
					throw new IllegalStateException("skin 64x64 değil");
				}
				Doku d = new Doku("yerel_skin");
				d.yukle(img, "kcz-yerel-skin");
				doku = d;
			} catch (Throwable t) {
				bozuk = true;
				KczClient.LOG.warn("KCZ skin yüklenemedi: {}", t.toString());
				return null;
			}
		}
		return doku;
	}

	public static boolean ince() {
		return ince;
	}
}
