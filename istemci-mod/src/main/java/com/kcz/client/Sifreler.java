package com.kcz.client;

import com.kcz.client.surum.Uyum;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HashSet;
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
 * Sunucu şifresi hatırlama (AuthMe gibi giriş isteyen sunucular).
 * <ul>
 * <li>Şifre üç yoldan yakalanır: sohbete yazılan /login, /register, /changepassword; sunucunun giriş penceresi
 * (26.x diyalog, surum.GirisPenceresi); pencereden giden komutlar (KomutMixin).</li>
 * <li>Yazılan şifre hemen kaydedilmez, bekler: sunucu "başarılı" deyince, Velocity giriş sunucusundan başka sunucuya
 * geçirince ya da sunucu 10 sn boyunca tekrar şifre istemeyince launcher'a gider. Böylece yanlış yazılan şifre
 * kayıtlı doğru şifrenin üstüne yazılmaz. Launcher Windows Kimlik Bilgisi Yöneticisi'nde sunucu + oyuncu adına göre saklar.</li>
 * <li>Aynı sunucuya aynı adla girince sunucu sohbette /login isteyince ya da giriş penceresi açılınca kayıtlı şifre
 * kendiliğinden yazılır. Başka sunucunun şifresi asla gönderilmez. "Sessiz giriş" açıksa giriş bitene kadar sunucunun
 * giriş mesajları gizlenir.</li>
 * <li>Kayıtlı şifre tutmazsa o oturumda bir daha denenmez, launcher'a "tutmadı" diye bildirilir; yeni şifre girilince
 * kayıt güncellenir.</li>
 * <li>Şifre yazılırken sohbette ve giriş penceresinde yıldızla gizlenir (klip/yayında görünmesin), "Göster" düğmesi
 * var. Kayıt olurken "Güçlü şifre" düğmesi rastgele güçlü bir şifre yazar.</li>
 * </ul>
 * Launcher'la iletişim: istek config/kcz-davet-istek.json (tur: sifre_kaydet / sifre_iste / sifre_yanlis), cevap tek
 * seferlik config/kcz-sifre.json (okununca silinir).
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
	/** Sohbette kayıt komutu yazılıyor mu ("Güçlü şifre" düğmesi için) */
	private static final Pattern KAYIT_YAZIYOR = Pattern.compile("^/(register|reg|kayit|kayıt|kaydol)(\\s.*)?$", Pattern.CASE_INSENSITIVE);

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
	/** Sunucudan ayrılınca son anahtar: Velocity'de sunucu değiştirmek de ayrılıp girmek sayılabilir */
	private static String oncekiAnahtar = null;
	private static long ayrilma = 0L;
	private static long girildiZaman = 0L; // bu sunucuya (ağa) ilk giriş
	private static long girisTamam = 0L;   // sunucu "giriş başarılı" dedi (0: henüz değil)
	private static boolean sessizBasladi = false; // bu girişte sessiz giriş mesaj gizledi
	private static long istendi = 0L;      // sunucu en son ne zaman /login istedi
	private static long gonderildi = 0L;   // en son ne zaman otomatik giriş yapıldı
	private static int gonderimSayisi = 0;
	private static boolean otomatikGonderiyor = false;
	private static int sayac = 0;

	/** Yazılan ama sunucunun henüz kabul ettiği belli olmayan şifre */
	private static String bekleyen = null;
	private static long bekleyenZaman = 0L;
	private static boolean bekleyenUretildi = false;
	/** "Güçlü şifre" ile en son üretilen şifre */
	private static String uretilen = null;

	/** Sohbetteki ve penceredeki düğmeler (bu oyun boyunca geçerli) */
	private static boolean goster = false;
	private static Boolean hatirla = null;

	private static final SecureRandom RASTGELE = new SecureRandom();
	/** Karışmayan harfler (l/1, O/0 yok) */
	private static final String HARFLER = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

	public static void baslat() {
		ClientPlayConnectionEvents.JOIN.register((dinleyici, gonderen, mc) -> girildi(mc, dinleyici));
		ClientPlayConnectionEvents.DISCONNECT.register((dinleyici, mc) -> {
			if (anahtar != null) {
				oncekiAnahtar = anahtar;
				ayrilma = System.currentTimeMillis();
			}
			anahtar = null;
			ipAnahtar = null;
		});
		ClientSendMessageEvents.COMMAND.register(Sifreler::komutGonderildi);
		// Gizlenebilsin diye ALLOW: mesaj burada işlenir, sessiz girişte false dönünce sohbete düşmez
		ClientReceiveMessageEvents.ALLOW_GAME.register((mesaj, ustYazi) -> ustYazi || mesajGeldi(mesaj));
		ScreenEvents.AFTER_INIT.register((mc, ekran, g, y) -> {
			if (ekran instanceof ChatScreen sohbet) sohbetAcildi(mc, sohbet, g, y);
		});
		// Sunucunun giriş penceresi (26.x diyalog; eski sürümlerde yok)
		com.kcz.client.surum.GirisPenceresi.baslat();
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

	/** Bir sunucudayız (tek oyunculu dünyada şifre işi yok) */
	public static boolean sunucudaMi() {
		return anahtar != null;
	}

	private static void girildi(Minecraft mc, ClientPacketListener dinleyici) {
		String s = sunucu(mc);
		String yeni = s == null ? null : anahtarOf(s, oyuncu(mc));
		long simdi = System.currentTimeMillis();
		// Velocity'de sunucu değiştirmek de "giriş" sayılır: aynı ağdaysa sayaçlar sıfırlanmasın
		boolean ayniAg = yeni != null && (yeni.equals(anahtar) || (yeni.equals(oncekiAnahtar) && simdi - ayrilma < 15_000));
		if (!ayniAg) {
			gonderimSayisi = 0;
			istendi = 0L;
			gonderildi = 0L;
			girisTamam = 0L;
			sessizBasladi = false;
			girildiZaman = simdi;
			bekleyenSil();
		} else {
			// Giriş sunucusundan başka sunucuya geçirildik: giriş tamam, yazılan şifre doğruymuş
			if (girisTamam == 0L) girisTamam = simdi;
			if (bekleyen != null) bekleyeniKaydet(mc);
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
		long simdi = System.currentTimeMillis();
		if (bekleyen != null) {
			if (simdi - bekleyenZaman > 60_000) {
				bekleyenSil();
			} else if (anahtar != null && simdi - bekleyenZaman > 10_000 && istendi < bekleyenZaman) {
				// Sunucu 10 sn boyunca ne "yanlış" dedi ne de tekrar şifre istedi: kabul etmiş say
				bekleyeniKaydet(mc);
			}
		}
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

	/* ---------------- Otomatik giriş ---------------- */

	/** Bu sunucunun kayıtlı şifresi (hatırlama kapalıysa ya da kayıtlı şifre tutmadıysa null) */
	public static String otomatikSifre() {
		if (!Ayar.get().sifreHatirla || anahtar == null || yanlis.contains(anahtar)) return null;
		String sifre = bilinen.get(anahtar);
		if (sifre == null && ipAnahtar != null) sifre = bilinen.get(ipAnahtar);
		return sifre;
	}

	/** Şu an otomatik giriş denenebilir mi (giriş bitmedi, en fazla 2 deneme, denemeler arası 8 sn) */
	/** Sunucu şifre istedi, giriş henüz bitmedi (KCZ AFK girince komutlarını girişten sonra çalıştırsın) */
	public static boolean girisBekliyor() {
		return istendi != 0L && girisTamam == 0L && System.currentTimeMillis() - istendi < 30_000;
	}

	public static boolean otomatikDenenebilir() {
		long simdi = System.currentTimeMillis();
		return otomatikSifre() != null && girisTamam == 0L && gonderimSayisi < 2 && simdi - gonderildi >= 8_000;
	}

	/** Otomatik giriş gönderildi (sohbetten ya da giriş penceresinden) */
	public static void otomatikGonderildi() {
		gonderildi = System.currentTimeMillis();
		gonderimSayisi++;
		Arkadaslar.bildir(Minecraft.getInstance(), "KCZ", Dil.t("Şifren otomatik girildi"));
	}

	/** Sunucu sohbette /login istediyse ve şifre biliniyorsa gönder */
	private static void dene(Minecraft mc) {
		if (!otomatikDenenebilir()) return;
		long simdi = System.currentTimeMillis();
		if (istendi == 0L || simdi - istendi > 30_000 || simdi - istendi < 400 || gonderildi > istendi) return;
		if (mc.player == null || mc.player.connection == null) return;
		String sifre = otomatikSifre();
		otomatikGonderiyor = true;
		try {
			mc.player.connection.sendCommand("login " + sifre);
		} finally {
			otomatikGonderiyor = false;
		}
		otomatikGonderildi();
	}

	/* ---------------- Sunucudan gelen mesajlar ---------------- */

	/** Küçük harfe, Türkçe harfleri ve küçük büyük harfleri (ɢɪʀɪꜱ) düz harfe çevirir */
	public static String sade(String s) {
		StringBuilder b = new StringBuilder(s.length());
		for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
			b.append(switch (c) {
				case 'ı', 'ɪ' -> 'i';
				case 'ş', 'ꜱ' -> 's';
				case 'ğ', 'ɢ' -> 'g';
				case 'ü', 'ᴜ' -> 'u';
				case 'ö', 'ᴏ' -> 'o';
				case 'ç', 'ᴄ' -> 'c';
				case 'ᴀ' -> 'a';
				case 'ʙ' -> 'b';
				case 'ᴅ' -> 'd';
				case 'ᴇ' -> 'e';
				case 'ꜰ' -> 'f';
				case 'ʜ' -> 'h';
				case 'ᴊ' -> 'j';
				case 'ᴋ' -> 'k';
				case 'ʟ' -> 'l';
				case 'ᴍ' -> 'm';
				case 'ɴ' -> 'n';
				case 'ᴘ' -> 'p';
				case 'ǫ' -> 'q';
				case 'ʀ' -> 'r';
				case 'ᴛ' -> 't';
				case 'ᴠ' -> 'v';
				case 'ᴡ' -> 'w';
				case 'ʏ' -> 'y';
				case 'ᴢ' -> 'z';
				default -> c;
			});
		}
		return b.toString();
	}

	private static boolean sifreKelimesi(String t) {
		return t.contains("sifre") || t.contains("password") || t.contains("parola");
	}

	private static boolean basariKelimesi(String t) {
		return t.contains("basarili") || t.contains("basariyla") || t.contains("success") || t.contains("logged in")
				|| t.contains("giris yapildi") || t.contains("giris yaptin") || t.contains("kayit oldun") || t.contains("registered")
				|| (sifreKelimesi(t) && (t.contains("degistirildi") || t.contains("changed")));
	}

	/** Sunucudan gelen mesaj; false dönerse sohbete düşmez (sessiz giriş) */
	private static boolean mesajGeldi(Component mesaj) {
		if (anahtar == null) return true;
		String t = sade(mesaj.getString());
		long simdi = System.currentTimeMillis();
		// Gizleme kararı mesaj işlenmeden önce: ilk elle girişte (şifre henüz kayıtlı değilken) hiçbir şey gizlenmez
		boolean gizli = gizle(simdi);
		if (sifreKelimesi(t) && (t.contains("yanlis") || t.contains("hatali") || t.contains("wrong") || t.contains("incorrect")
				|| t.contains("invalid") || t.contains("gecersiz") || t.contains("dogru degil"))) {
			// Az önce otomatik girdik ve sunucu "yanlış şifre" dedi: bir daha deneme, launcher'a bildir
			if (gonderildi > 0 && simdi - gonderildi < 10_000 && yanlis.add(anahtar)) {
				Minecraft mc = Minecraft.getInstance();
				Arkadaslar.bildir(mc, "KCZ", Dil.t("Kayıtlı şifre tutmadı. Yeni şifreni yaz, KCZ kaydı günceller."));
				String[] p = anahtar.split("\\|", 2);
				JsonObject o = new JsonObject();
				o.addProperty("tur", "sifre_yanlis");
				o.addProperty("sunucu", p[0]);
				o.addProperty("oyuncu", oyuncu(mc));
				Arkadaslar.istekBirak(mc, o);
			}
			// Elle yanlış yazılan şifre kaydedilmesin
			bekleyenSil();
			return true;
		}
		if (basariKelimesi(t)) {
			if (girisTamam == 0L) girisTamam = simdi;
			if (bekleyen != null) bekleyeniKaydet(Minecraft.getInstance());
		}
		if (t.contains("/login") || t.contains("/l <") || t.contains("/giris") || t.contains("/gir ") || t.contains("/register")) {
			istendi = simdi;
		}
		return !gizli;
	}

	/**
	 * Sessiz giriş: şifre girişten önce biliniyorsa girişten sonraki 20 sn içinde, giriş bitene kadar (ve bittiği anki
	 * "başarılı" kutusu) sunucunun mesajları gizlenir. Kayıtlı şifre tutmazsa ya da 2 deneme biterse hemen görünür olur.
	 * İlk elle girişte (şifre henüz kayıtlı değilken) hiçbir şey gizlenmez.
	 */
	private static boolean gizle(long simdi) {
		if (!Ayar.get().sifreSessiz || simdi - girildiZaman > 20_000) return false;
		if (girisTamam != 0L) return sessizBasladi && simdi - girisTamam < 600;
		boolean g = otomatikSifre() != null && gonderimSayisi < 2;
		if (g) sessizBasladi = true;
		return g;
	}

	/* ---------------- Yazılan şifre: bekle, sunucu kabul edince kaydet ---------------- */

	/** Oyuncunun yazdığı komut (sohbet ya da giriş penceresinin gönderdiği komut) */
	public static void komutGonderildi(String komut) {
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
		if (sifre != null) bekle(sifre, sifre.equals(uretilen));
	}

	/** Giriş penceresinden gönderilen şifre */
	public static void pencereGonderildi(String sifre, boolean uretildi) {
		if (anahtar == null || sifre == null || sifre.isEmpty()) return;
		bekle(sifre, uretildi || sifre.equals(uretilen));
	}

	private static void bekle(String sifre, boolean uretildi) {
		if (!Ayar.get().sifreHatirla || !hatirlaAcik() || sifre.length() > 200) return;
		// Zaten kayıtlı ve tutuyor: bir şey yapma
		if (sifre.equals(bilinen.get(anahtar)) && !yanlis.contains(anahtar)) return;
		bekleyen = sifre;
		bekleyenZaman = System.currentTimeMillis();
		bekleyenUretildi = uretildi;
	}

	private static void bekleyenSil() {
		bekleyen = null;
		bekleyenZaman = 0L;
		bekleyenUretildi = false;
	}

	/** Sunucu şifreyi kabul etti: launcher'a kaydettir */
	private static void bekleyeniKaydet(Minecraft mc) {
		String sifre = bekleyen;
		boolean uretildi = bekleyenUretildi;
		String k = anahtar != null ? anahtar : oncekiAnahtar;
		bekleyenSil();
		if (sifre == null || k == null) return;
		yanlis.remove(k);
		if (sifre.equals(bilinen.get(k))) return;
		bilinen.put(k, sifre);
		String[] p = k.split("\\|", 2);
		JsonObject o = new JsonObject();
		o.addProperty("tur", "sifre_kaydet");
		o.addProperty("sunucu", p[0]);
		o.addProperty("oyuncu", oyuncu(mc));
		o.addProperty("sifre", sifre);
		if (Arkadaslar.istekBirak(mc, o)) {
			Arkadaslar.bildir(mc, "KCZ", uretildi
					? Dil.t("Güçlü şifren kaydedildi. Launcher'da Ayarlar › Kayıtlı sunucu şifreleri'nden görebilirsin.")
					: Dil.t("Şifren hatırlandı, sonra otomatik girilir"));
		}
	}

	/* ---------------- Ortak: yıldız, Göster, güçlü şifre, etiketler ---------------- */

	public static boolean hatirlaAcik() {
		return hatirla == null || hatirla;
	}

	public static boolean gosteriliyor() {
		return goster;
	}

	public static void gosterDegistir() {
		goster = !goster;
	}

	public static String gosterYazi() {
		return goster ? Dil.t("Gizle") : Dil.t("Göster");
	}

	/** Yazının yerine aynı uzunlukta yıldız (boşluklar kalır) */
	public static FormattedCharSequence yildiz(String parca) {
		StringBuilder sb = new StringBuilder(parca);
		for (int i = 0; i < sb.length(); i++) {
			if (!Character.isWhitespace(sb.charAt(i))) sb.setCharAt(i, '*');
		}
		return FormattedCharSequence.forward(sb.toString(), Style.EMPTY);
	}

	/** 12 karakter, harf + rakam, karışan harfler yok (her sunucunun kabul ettiği karakterler) */
	public static String gucluSifre() {
		StringBuilder b = new StringBuilder();
		boolean rakam = false, buyuk = false, kucuk = false;
		while (b.length() < 12 || !rakam || !buyuk || !kucuk) {
			if (b.length() >= 12) {
				b.setLength(0);
				rakam = buyuk = kucuk = false;
			}
			char c = HARFLER.charAt(RASTGELE.nextInt(HARFLER.length()));
			rakam |= Character.isDigit(c);
			buyuk |= Character.isUpperCase(c);
			kucuk |= Character.isLowerCase(c);
			b.append(c);
		}
		uretilen = b.toString();
		return uretilen;
	}

	/** Giriş penceresindeki kutunun etiketi şifre mi (sade() ile sadeleştirilmiş) */
	public static boolean sifreEtiketi(String e) {
		return (sifreKelimesi(e) || e.contains("pass") || e.contains("parol")) && !baskaAlan(e);
	}

	/** Şifre olmayan alanlar: e-posta, kullanıcı adı, doğrulama kodu */
	public static boolean baskaAlan(String e) {
		return e.contains("mail") || e.contains("kullanici") || e.contains("nick") || e.contains("isim") || e.contains("kod")
				|| e.contains("code") || e.contains("captcha") || e.contains("discord");
	}

	/** Pencere başlığı giriş/kayıt penceresine mi benziyor */
	public static boolean girisYazisi(String t) {
		return t.contains("giris") || t.contains("login") || t.contains("kayit") || t.contains("register") || t.contains("kaydol")
				|| sifreKelimesi(t) || t.contains("dogrula") || t.contains("auth");
	}

	public static boolean kayitYazisi(String t) {
		return t.contains("kayit") || t.contains("register") || t.contains("kaydol") || t.contains("hesap olustur");
	}

	/* ---------------- Sohbet: şifreyi gizle, Göster / Hatırla / Güçlü şifre düğmeleri ---------------- */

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
		// Oyunun komut ipucu satırının (yukseklik - 26) üstünde
		int y = yukseklik - 14 - 22 - 14;
		Button gosterDugme = Button.builder(Component.literal(gosterYazi()), b -> {
			goster = !goster;
			b.setMessage(Component.literal(gosterYazi()));
		}).bounds(genislik - 2 - 64, y, 64, 20).build();
		Button hatirlaDugme = Button.builder(Component.literal(hatirlaYazi()), b -> {
			hatirla = !hatirlaAcik();
			b.setMessage(Component.literal(hatirlaYazi()));
		}).bounds(genislik - 2 - 64 - 4 - 110, y, 110, 20).build();
		// Kayıt olurken: rastgele güçlü şifreyi iki kere yazar ("/register şifre şifre")
		Button gucluDugme = Button.builder(Component.literal(Dil.t("Güçlü şifre")), b -> {
			Matcher m = KAYIT_YAZIYOR.matcher(kutu.getValue().trim());
			String komut = m.matches() ? m.group(1) : "register";
			String p = gucluSifre();
			kutu.setValue("/" + komut + " " + p + " " + p);
		}).bounds(genislik - 2 - 64 - 4 - 110 - 4 - 90, y, 90, 20).build();
		gosterDugme.visible = false;
		hatirlaDugme.visible = false;
		gucluDugme.visible = false;
		Uyum.ekranParcalari(sohbet).add(gosterDugme);
		Uyum.ekranParcalari(sohbet).add(hatirlaDugme);
		Uyum.ekranParcalari(sohbet).add(gucluDugme);
		// Sadece şifre yazarken görünsünler
		ScreenEvents.afterTick(sohbet).register(e -> {
			String deger = kutu.getValue();
			boolean sifreYaziyor = gizliAralik(deger) != null;
			boolean sunucuda = Ayar.get().sifreHatirla && anahtar != null;
			gosterDugme.visible = sifreYaziyor;
			gosterDugme.setMessage(Component.literal(gosterYazi()));
			hatirlaDugme.visible = sifreYaziyor && sunucuda;
			gucluDugme.visible = sunucuda && KAYIT_YAZIYOR.matcher(deger.trim()).matches();
			// Göster düğmesi yokken "Güçlü şifre" sağa kaysın
			gucluDugme.setX(hatirlaDugme.visible ? genislik - 2 - 64 - 4 - 110 - 4 - 90 : genislik - 2 - 64 - 4 - 90);
		});
	}

	private static String hatirlaYazi() {
		return hatirlaAcik() ? Dil.t("Hatırla: açık") : Dil.t("Hatırla: kapalı");
	}
}
