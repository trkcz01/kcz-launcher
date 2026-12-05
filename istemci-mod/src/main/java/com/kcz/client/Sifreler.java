package com.kcz.client;

import com.kcz.client.surum.Uyum;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Sunucu şifresi hatırlama (AuthMe gibi /login isteyen sunucular).
 * <ul>
 * <li>Sohbete /login, /register ya da /changepassword yazarken şifre yıldızla gizlenir (klip/yayında görünmesin);
 * üstte "Göster" ve "Hatırla" düğmeleri çıkar.</li>
 * <li>Gönderilince (Hatırla açıksa) şifre launcher'a gider; launcher Windows Kimlik Bilgisi Yöneticisi'nde
 * sunucu + oyuncu adına göre saklar.</li>
 * <li>Aynı sunucuya aynı adla girince sunucu "/login" isteyince kayıtlı şifre kendiliğinden yazılır. Başka sunucunun
 * şifresi asla gönderilmez. Sunucu şifreyi kabul etmezse o oturumda tekrar denenmez.</li>
 * </ul>
 * Launcher'la iletişim: istek config/kcz-davet-istek.json (tur: sifre_kaydet / sifre_iste), cevap tek seferlik
 * config/kcz-sifre.json (okununca silinir).
 */
public final class Sifreler {
	private Sifreler() {
	}

	/** Komutun adı ve şifre olan kısımları */
	private static final Pattern GIRIS = Pattern.compile("^(login|log|l|giris|giriş|gir)\\s+(\\S+)\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern KAYIT = Pattern.compile("^(register|reg|kayit|kayıt|kaydol)\\s+(\\S+)(?:\\s+(\\S+))?\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern DEGISTIR = Pattern.compile("^(changepassword|changepass|cp|sifredegistir|şifredeğiştir)\\s+(\\S+)\\s+(\\S+)\\s*$",
			Pattern.CASE_INSENSITIVE);
	/** Sohbette gizlenecek komutlar (komut adından sonraki her şey yıldız olur) */
	private static final Pattern GIZLE = Pattern.compile("^/(login|log|l|giris|giriş|gir|register|reg|kayit|kayıt|kaydol|changepassword|changepass|cp|sifredegistir|şifredeğiştir)\\s",
			Pattern.CASE_INSENSITIVE);

	/** Bu oturumda bilinen şifreler: sunucu|oyuncu → şifre */
	private static final Map<String, String> bilinen = new HashMap<>();
	/** Launcher'a sorulmuş anahtarlar (cevap gelmese de bir daha sorulmaz) */
	private static final Set<String> soruldu = new HashSet<>();
	/** Kayıtlı şifresi bu sunucuda kabul edilmeyenler: yeni şifre girilene kadar otomatik giriş yok */
	private static final Set<String> yanlis = new HashSet<>();

	private static String anahtar = null;
	/**
	 * Alan adıyla girildiyse sunucunun IP'siyle anahtar (ör. play.oxesnetwork.com → 95.70.222.124): IP ile girerken
	 * kaydedilen şifre alan adıyla girince de bulunsun. Sadece okurken kullanılır; kaydetme hep yazılan adrese.
	 */
	private static String ipAnahtar = null;
	private static long istendi = 0L;   // sunucu en son ne zaman /login istedi
	private static long gonderildi = 0L; // en son ne zaman otomatik giriş yapıldı
	private static int gonderimSayisi = 0;
	private static boolean otomatikGonderiyor = false;
	private static int sayac = 0;

	/** Sohbetteki düğmeler (bu oyun boyunca geçerli) */
	private static boolean goster = false;
	private static Boolean hatirla = null;

	public static void baslat() {
		ClientPlayConnectionEvents.JOIN.register((dinleyici, gonderen, mc) -> girildi(mc, dinleyici));
		ClientPlayConnectionEvents.DISCONNECT.register((dinleyici, mc) -> {
			anahtar = null;
			ipAnahtar = null;
		});
		ClientSendMessageEvents.COMMAND.register(Sifreler::komutGonderildi);
		ClientReceiveMessageEvents.GAME.register((mesaj, ustYazi) -> mesajGeldi(mesaj));
		ScreenEvents.AFTER_INIT.register((mc, ekran, g, y) -> {
			if (ekran instanceof ChatScreen sohbet) sohbetAcildi(mc, sohbet, g, y);
		});
	}

	/* ---------------- Sunucu + oyuncu ---------------- */

	/** "oxesnetwork.com:25565" ile "OxeS.network.com." aynı sayılsın */
	static String adresSade(String ip) {
		String a = ip == null ? "" : ip.trim().toLowerCase(Locale.ROOT);
		if (a.endsWith(":25565")) a = a.substring(0, a.length() - 6);
		while (a.endsWith(".")) a = a.substring(0, a.length() - 1);
		return a;
	}

	private static String sunucu(Minecraft mc) {
		if (mc.isLocalServer()) return null;
		ServerData s = mc.getCurrentServer();
		if (s == null || s.ip == null || s.ip.isBlank()) return null;
		return adresSade(s.ip);
	}

	private static String oyuncu(Minecraft mc) {
		return mc.getUser().getName();
	}

	private static String anahtarOf(String sunucu, String oyuncu) {
		return sunucu + "|" + oyuncu.toLowerCase(Locale.ROOT);
	}

	private static void girildi(Minecraft mc, ClientPacketListener dinleyici) {
		String s = sunucu(mc);
		String yeni = s == null ? null : anahtarOf(s, oyuncu(mc));
		// Velocity'de sunucu değiştirmek de "giriş" sayılır: aynı ağdaysa sayaçlar sıfırlanmasın
		if (yeni == null || !yeni.equals(anahtar)) {
			gonderimSayisi = 0;
			istendi = 0L;
			gonderildi = 0L;
		}
		anahtar = yeni;
		ipAnahtar = null;
		if (s == null) return;
		try {
			if (dinleyici.getConnection().getRemoteAddress() instanceof InetSocketAddress a && a.getAddress() != null) {
				String ip = adresSade(a.getAddress().getHostAddress() + ":" + a.getPort());
				if (!ip.isEmpty() && !ip.equals(s)) ipAnahtar = anahtarOf(ip, oyuncu(mc));
			}
		} catch (Exception ignored) {
		}
	}

	/* ---------------- Her tick ---------------- */

	public static void tick(Minecraft mc) {
		if (++sayac % 10 != 0) return;
		if (anahtar == null || mc.player == null) return;
		// Launcher'a bu sunucunun şifresini sor (bir kere; alan adıyla girildiyse IP'sininkini de)
		if (Ayar.get().sifreHatirla && Arkadaslar.launcherAcik()) {
			sor(mc, anahtar);
			if (ipAnahtar != null) sor(mc, ipAnahtar);
		}
		cevapOku(mc);
		dene(mc);
	}

	private static void sor(Minecraft mc, String k) {
		if (bilinen.containsKey(k) || !soruldu.add(k)) return;
		String[] p = k.split("\\|", 2);
		JsonObject o = new JsonObject();
		o.addProperty("tur", "sifre_iste");
		o.addProperty("sunucu", p[0]);
		o.addProperty("oyuncu", oyuncu(mc));
		Arkadaslar.istekBirak(mc, o);
	}

	private static Path dosya(String ad) {
		return FabricLoader.getInstance().getConfigDir().resolve(ad);
	}

	/** Launcher'ın cevabı: config/kcz-sifre.json (okununca hemen silinir) */
	private static void cevapOku(Minecraft mc) {
		Path p = dosya("kcz-sifre.json");
		if (!Files.exists(p)) return;
		try {
			JsonObject o = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
			String s = o.has("sunucu") ? adresSade(o.get("sunucu").getAsString()) : "";
			String a = o.has("oyuncu") ? o.get("oyuncu").getAsString() : "";
			String sifre = o.has("sifre") ? o.get("sifre").getAsString() : "";
			if (!s.isEmpty() && !a.isEmpty() && !sifre.isEmpty()) bilinen.put(anahtarOf(s, a), sifre);
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ şifre cevabı okunamadı: {}", e.toString());
		} finally {
			try {
				Files.deleteIfExists(p);
			} catch (Exception ignored) {
			}
		}
	}

	/** Sunucu /login istediyse ve şifre biliniyorsa gönder */
	private static void dene(Minecraft mc) {
		if (!Ayar.get().sifreHatirla || anahtar == null || yanlis.contains(anahtar)) return;
		String sifre = bilinen.get(anahtar);
		if (sifre == null && ipAnahtar != null) sifre = bilinen.get(ipAnahtar);
		if (sifre == null) return;
		long simdi = System.currentTimeMillis();
		if (istendi == 0L || simdi - istendi > 30_000 || simdi - istendi < 400) return;
		if (gonderildi > istendi || simdi - gonderildi < 8_000 || gonderimSayisi >= 2) return;
		if (mc.player == null || mc.player.connection == null) return;
		gonderildi = simdi;
		gonderimSayisi++;
		otomatikGonderiyor = true;
		try {
			mc.player.connection.sendCommand("login " + sifre);
		} finally {
			otomatikGonderiyor = false;
		}
		Arkadaslar.bildir(mc, "KCZ", Dil.t("Şifren otomatik girildi"));
	}

	/* ---------------- Sunucudan gelen mesajlar ---------------- */

	private static String sade(String s) {
		return s.toLowerCase(Locale.ROOT)
				.replace('ı', 'i').replace('ş', 's').replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('ç', 'c')
				.replace('İ', 'i');
	}

	private static void mesajGeldi(Component mesaj) {
		if (anahtar == null) return;
		String t = sade(mesaj.getString());
		long simdi = System.currentTimeMillis();
		boolean sifreKelimesi = t.contains("sifre") || t.contains("password") || t.contains("parola");
		// Az önce otomatik girdik ve sunucu "yanlış şifre" dedi: bir daha deneme
		if (gonderildi > 0 && simdi - gonderildi < 10_000 && sifreKelimesi
				&& (t.contains("yanlis") || t.contains("hatali") || t.contains("wrong") || t.contains("incorrect") || t.contains("invalid")
						|| t.contains("gecersiz"))) {
			if (yanlis.add(anahtar)) {
				Arkadaslar.bildir(Minecraft.getInstance(), "KCZ",
						Dil.t("Kayıtlı şifre yanlış. /login ile yeniden gir."));
			}
			return;
		}
		if (t.contains("/login") || t.contains("/l <") || t.contains("/giris") || t.contains("/gir ")) {
			istendi = simdi;
		}
	}

	/* ---------------- Oyuncunun yazdığı komut ---------------- */

	private static void komutGonderildi(String komut) {
		if (otomatikGonderiyor || anahtar == null || komut == null) return;
		String k = komut.trim();
		String sifre = null;
		Matcher m;
		if ((m = GIRIS.matcher(k)).matches()) {
			// "/l", "/gir" gibi kısa adlar başka komut da olabilir (ör. /l lobi): sadece sunucu giriş istediyse say
			boolean tamAd = m.group(1).equalsIgnoreCase("login");
			if (tamAd || (istendi > 0 && System.currentTimeMillis() - istendi < 120_000)) sifre = m.group(2);
		} else if ((m = KAYIT.matcher(k)).matches()) {
			// "/register şifre şifre": iki şifre aynı değilse sunucu zaten reddeder
			if (m.group(3) == null || m.group(3).equals(m.group(2))) sifre = m.group(2);
		} else if ((m = DEGISTIR.matcher(k)).matches()) {
			sifre = m.group(3);
		}
		if (sifre == null) return;
		// Elle girilen yeni şifreyle otomatik giriş tekrar açılır
		yanlis.remove(anahtar);
		if (!Ayar.get().sifreHatirla || !hatirlaAcik()) return;
		if (sifre.equals(bilinen.get(anahtar))) return;
		bilinen.put(anahtar, sifre);
		Minecraft mc = Minecraft.getInstance();
		String[] p = anahtar.split("\\|", 2);
		JsonObject o = new JsonObject();
		o.addProperty("tur", "sifre_kaydet");
		o.addProperty("sunucu", p[0]);
		o.addProperty("oyuncu", oyuncu(mc));
		o.addProperty("sifre", sifre);
		if (Arkadaslar.istekBirak(mc, o)) {
			Arkadaslar.bildir(mc, "KCZ", Dil.t("Şifren hatırlandı, sonra otomatik girilir"));
		}
	}

	private static boolean hatirlaAcik() {
		return hatirla == null || hatirla;
	}

	/* ---------------- Sohbet: şifreyi gizle, Göster / Hatırla düğmeleri ---------------- */

	/** Sohbet kutusunda komut adından sonraki şifre kısmı [bas, son) */
	private static int[] gizliAralik(String deger) {
		if (deger == null) return null;
		Matcher m = GIZLE.matcher(deger);
		if (!m.find()) return null;
		return new int[] { m.end(), deger.length() };
	}

	private static void sohbetAcildi(Minecraft mc, ChatScreen sohbet, int genislik, int yukseklik) {
		EditBox kutu = Uyum.sohbetKutusu(sohbet);
		if (kutu == null) return;
		try {
			// Komut renklendirmesinden önce çalışır; null: oyunun kendi biçimi
			Uyum.yaziBicimiEkle(kutu, (parca, bas) -> {
				if (goster) return null;
				int[] r = gizliAralik(kutu.getValue());
				if (r == null) return null;
				StringBuilder sb = new StringBuilder(parca);
				for (int i = 0; i < parca.length(); i++) {
					int j = bas + i;
					if (j >= r[0] && j < r[1] && !Character.isWhitespace(parca.charAt(i))) sb.setCharAt(i, '*');
				}
				return FormattedCharSequence.forward(sb.toString(), Style.EMPTY);
			});
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ şifre gizleme eklenemedi: {}", e.toString());
		}
		int y = yukseklik - 14 - 22;
		Button gosterDugme = Button.builder(Component.literal(gosterYazi()), b -> {
			goster = !goster;
			b.setMessage(Component.literal(gosterYazi()));
		}).bounds(genislik - 2 - 64, y, 64, 20).build();
		Button hatirlaDugme = Button.builder(Component.literal(hatirlaYazi()), b -> {
			hatirla = !hatirlaAcik();
			b.setMessage(Component.literal(hatirlaYazi()));
		}).bounds(genislik - 2 - 64 - 4 - 110, y, 110, 20).build();
		gosterDugme.visible = false;
		hatirlaDugme.visible = false;
		Uyum.ekranParcalari(sohbet).add(gosterDugme);
		Uyum.ekranParcalari(sohbet).add(hatirlaDugme);
		// Sadece şifre yazarken görünsünler
		ScreenEvents.afterTick(sohbet).register(e -> {
			boolean sifreYaziyor = gizliAralik(kutu.getValue()) != null;
			gosterDugme.visible = sifreYaziyor;
			hatirlaDugme.visible = sifreYaziyor && Ayar.get().sifreHatirla && sunucu(mc) != null;
		});
	}

	private static String gosterYazi() {
		return goster ? Dil.t("Gizle") : Dil.t("Göster");
	}

	private static String hatirlaYazi() {
		return hatirlaAcik() ? Dil.t("Hatırla: açık") : Dil.t("Hatırla: kapalı");
	}
}
