package com.kcz.client;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.Random;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.surum.Uyum;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.item.ItemStack;

/**
 * KCZ AFK: launcher oyunu "-Dkcz.afk=<klasör>" ile açınca çalışır, normal oyunda hiçbir şey yapmaz.
 *
 * Pencere gizlenir, oyun saniyede birkaç kare çizer, karakter seçili sunucuda bekler:
 * kopunca bekleyip yeniden bağlanır, ara sıra etrafa bakar/zıplar, ölünce yeniden doğar, acıkınca
 * hotbar'daki yiyeceği yer. Durumu her 2 sn'de <klasör>/durum.json'a yazar (launcher okur);
 * launcher'ın <klasör>/komut.txt'ye yazdığı komutları (sohbet, dur) uygular, ayarları <klasör>/ayar.json'dan alır.
 */
public final class Afk {
	private Afk() {
	}

	private static final String KLASOR = System.getProperty("kcz.afk");
	/** AFK modunda mı (launcher açtıysa) */
	public static final boolean AKTIF = KLASOR != null && !KLASOR.isBlank();
	/** AFK'da oyun saniyede bu kadar kare çizer (pencere gizli, kimse bakmıyor) */
	public static final int FPS = 4;

	private static final Gson GSON = new Gson();
	private static final Random RASTGELE = new Random();
	private static Path klasor;

	// Ayarlar (ayar.json; launcher yazar)
	private static boolean hareket = true, baglan = true, ye = true, dogus = true;
	/** Hasar alınca Discord'a haber ver / can 3 kalbe inerse sunucudan çık / bakılan şeye sürekli vur (mob farmı) */
	private static boolean hasarBildir = true, kacis = false, otoVur = false;
	/** Sunucuya her girişte sırayla çalışan komutlar (ör. /home farm) */
	private static String[] girisKomutlari = new String[0];
	private static long ayarZamani = -1;

	// Durum
	private static String adres;
	private static String baglanti = "baglaniyor";
	private static final long BASLANGIC = System.currentTimeMillis();
	private static long girisZamani = 0, sonHareket = 0, sonYazma = 0, sonKomutBakisi = 0;
	private static long sonrakiHareket = 0, yenidenBaglanmaZamani = 0;
	private static int yenidenBaglanma = 0, deneme = 0;
	private static String sonKopma = null;
	private static boolean gizlendi = false, bitti = false;
	private static int ziplaTik = 0, yemeTik = 0, olumTik = 0;
	private static String hedefIsim = null;
	// Girişte komutlar: sıradaki komut ve ne zaman; aynı girişte iki kez çalışmasın
	private static int komutSirasi = -1;
	private static long komutZamani = 0, sonKomutlar = 0;
	// Hasar takibi
	private static float sonCan = -1f;
	private static long sonHasarBildirimi = 0;
	private static int vurTik = 0;
	private static boolean egik = false;

	private static final ArrayDeque<JsonObject> OLAYLAR = new ArrayDeque<>();
	private static final ArrayDeque<JsonObject> SOHBET = new ArrayDeque<>();
	/** Launcher'ın henüz almadığı bildirimler (Discord'a gidecekler); her olay bir kez yazılır, sıra numarasıyla */
	private static long olaySirasi = 0;

	public static void baslat() {
		if (!AKTIF) return;
		klasor = Paths.get(KLASOR);
		try {
			Files.createDirectories(klasor);
			Files.deleteIfExists(klasor.resolve("komut.txt"));
		} catch (IOException ignored) {
		}
		adres = System.getProperty("kcz.afkSunucu", "");
		ayarOku();
		olay("basla", "KCZ AFK açıldı", false);
		KczClient.LOG.info("[KCZ AFK] AFK modu: {} ({})", adres, klasor);

		ClientPlayConnectionEvents.JOIN.register((d, g, mc) -> mc.execute(() -> girildi(mc)));
		ClientPlayConnectionEvents.DISCONNECT.register((d, mc) -> {
			if (baglanti.equals("bagli")) baglanti = "koptu";
		});
		ClientReceiveMessageEvents.CHAT.register((mesaj, imzali, gonderen, tip, zaman) -> sohbet(
				gonderen != null ? Uyum.profilAdi(gonderen) : null, mesaj));
		ClientReceiveMessageEvents.GAME.register((mesaj, ustYazi) -> {
			if (!ustYazi) sohbet(null, mesaj);
		});
		ScreenEvents.AFTER_INIT.register((mc, ekran, g, y) -> ekranAcildi(mc, ekran));
		ClientTickEvents.END_CLIENT_TICK.register(Afk::tik);
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			if (!bitti) baglanti = "kapandi";
			yaz(Minecraft.getInstance());
		}));
	}

	/* ---------------- Olaylar ---------------- */

	private static void girildi(Minecraft mc) {
		if (!baglanti.equals("bagli")) {
			boolean ilk = girisZamani == 0;
			girisZamani = System.currentTimeMillis();
			sonHareket = girisZamani;
			olay(ilk ? "giris" : "yeniden", ilk ? "Sunucuya girildi" : "Yeniden bağlandı (" + deneme + ". deneme)", !ilk);
			if (!ilk) yenidenBaglanma++;
		}
		baglanti = "bagli";
		deneme = 0;
		sonKopma = null;
		sonCan = -1f;
		planla();
		// Girince komutlar: 5 sn sonra başlar (sunucu şifre isterse girişten sonra). Velocity'de /warp sunucu
		// değiştirince tekrar "giriş" olur: 20 sn içinde ikinci kez çalışmaz.
		long simdi = System.currentTimeMillis();
		if (girisKomutlari.length > 0 && simdi - sonKomutlar > 20_000) {
			komutSirasi = 0;
			komutZamani = simdi + 5_000;
		}
		LocalPlayer p = mc.player;
		if (p != null) hedefIsim = Uyum.profilAdi(p.getGameProfile());
	}

	private static void ekranAcildi(Minecraft mc, Screen ekran) {
		if (ekran instanceof DisconnectedScreen) {
			String sebep = ekran.getNarrationMessage().getString().replaceAll("\\s+", " ").trim();
			if (sebep.length() > 200) sebep = sebep.substring(0, 200) + "…";
			sonKopma = sebep;
			baglanti = "koptu";
			String k = sebep.toLowerCase(Locale.ROOT);
			// Aynı hesapla başka yerden girildi (oyuncu oyuna girdi): AFK geri girerse oyuncuyu atar, bırak
			if (k.contains("another location") || k.contains("başka bir yerden") || k.contains("baska bir yerden")
					|| k.contains("logged in from") || k.contains("duplicate_login") || k.contains("duplicate login")) {
				olay("bitti", "Aynı hesapla başka yerden girildi, AFK durdu", true);
				kapat(mc, "baskaYerden");
				return;
			}
			// Discord'a sadece ilk kopuşta haber ver (her başarısız denemede değil)
			olay("koptu", "Bağlantı koptu: " + sebep, deneme == 0);
			yenidenPlanla();
		} else if (ekran instanceof TitleScreen && girisZamani > 0 && !bitti) {
			// Sunucudan ana menüye düşüldüyse (kopma ekranı olmadan)
			if (!baglanti.equals("baglaniyor")) {
				baglanti = "koptu";
				yenidenPlanla();
			}
		}
	}

	private static void yenidenPlanla() {
		if (!baglan) {
			olay("bitti", "Yeniden bağlanma kapalı, AFK durdu", true);
			kapat(Minecraft.getInstance(), "koptu");
			return;
		}
		deneme++;
		// 10 sn, 20, 40, 80, 160, en çok 5 dk
		long bekle = Math.min(300_000L, 10_000L << Math.min(5, deneme - 1));
		yenidenBaglanmaZamani = System.currentTimeMillis() + bekle;
	}

	private static void sohbet(String gonderen, Component mesaj) {
		String metin = mesaj.getString();
		if (metin.isBlank()) return;
		JsonObject o = new JsonObject();
		o.addProperty("z", System.currentTimeMillis());
		if (gonderen != null) o.addProperty("kim", gonderen);
		o.addProperty("yazi", metin.length() > 300 ? metin.substring(0, 300) : metin);
		ekle(SOHBET, o, 60);
		// Biri adını yazdı (kendi mesajın değil)
		if (hedefIsim != null && hedefIsim.length() >= 3 && (gonderen == null || !gonderen.equalsIgnoreCase(hedefIsim))
				&& adGeciyor(metin, hedefIsim)) {
			String kisa = metin.length() > 120 ? metin.substring(0, 120) + "…" : metin;
			olay("ad", (gonderen != null ? gonderen + ": " : "") + kisa, true);
		}
	}

	/**
	 * Mesajda biri adını yazdı mı. Sunucu mesajları ("Ad öldürüldü", "Ad oyuna katıldı") adla başlar;
	 * kendi sohbetin "[Rütbe] Ad: mesaj" / "<Ad> mesaj" diye gelir: bunlar sayılmaz.
	 */
	static boolean adGeciyor(String metin, String ad) {
		String m = metin.toLowerCase(Locale.ROOT), a = ad.toLowerCase(Locale.ROOT);
		for (int i = m.indexOf(a); i >= 0; i = m.indexOf(a, i + 1)) {
			int son = i + a.length();
			boolean basHarf = i > 0 && kelimeHarfi(m.charAt(i - 1));
			boolean sonHarf = son < m.length() && kelimeHarfi(m.charAt(son));
			if (basHarf || sonHarf) continue; // başka bir kelimenin parçası
			if (m.substring(0, i).isBlank()) continue; // mesaj adla başlıyor: sunucu mesajı
			String sonra = m.substring(son).stripLeading();
			if (sonra.startsWith(":") || sonra.startsWith(">") || sonra.startsWith("»") || sonra.startsWith("→")) continue; // konuşan sensin
			return true;
		}
		return false;
	}

	private static boolean kelimeHarfi(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	private static void olay(String tur, String yazi, boolean bildir) {
		JsonObject o = new JsonObject();
		o.addProperty("no", ++olaySirasi);
		o.addProperty("z", System.currentTimeMillis());
		o.addProperty("tur", tur);
		o.addProperty("yazi", yazi);
		if (bildir) o.addProperty("bildir", true);
		synchronized (OLAYLAR) {
			ekle(OLAYLAR, o, 40);
		}
		KczClient.LOG.info("[KCZ AFK] {}", yazi);
		sonYazma = 0;
	}

	private static void ekle(ArrayDeque<JsonObject> d, JsonObject o, int en) {
		d.addLast(o);
		while (d.size() > en) d.removeFirst();
	}

	/* ---------------- Her tik ---------------- */

	private static void tik(Minecraft mc) {
		if (bitti) return;
		long simdi = System.currentTimeMillis();
		if (!gizlendi) gizlendi = pencereyiGizle();
		Screen ekran = Uyum.ekran();
		// Pencere odakta değil: duraklatma menüsü açılırsa kapat (açıkken tuşlar ve hareket çalışmaz)
		if (ekran instanceof PauseScreen) Uyum.ekranAc(null);

		if (simdi - sonKomutBakisi > 1000) {
			sonKomutBakisi = simdi;
			komutlariOku(mc);
			ayarOku();
		}

		LocalPlayer p = mc.player;
		if (yenidenBaglanmaZamani > 0 && simdi >= yenidenBaglanmaZamani) {
			yenidenBaglanmaZamani = 0;
			if (p == null && !adres.isBlank()) {
				baglanti = "baglaniyor";
				olay("deneme", "Yeniden bağlanılıyor (" + deneme + ". deneme)", false);
				Uyum.sunucuyaBaglan(mc, adres);
			}
		}

		if (p != null && baglanti.equals("bagli")) {
			oyuncuTik(mc, p, ekran, simdi);
		}

		if (simdi - sonYazma > 2000) {
			sonYazma = simdi;
			yaz(mc);
		}
	}

	private static void oyuncuTik(Minecraft mc, LocalPlayer p, Screen ekran, long simdi) {
		// Ölüm: 2 sn sonra yeniden doğ
		if (ekran instanceof DeathScreen || p.isDeadOrDying()) {
			sonCan = -1f;
			if (++olumTik == 1) olay("olum", "Karakter öldü", true);
			if (dogus && olumTik == 40) {
				p.respawn();
				Uyum.ekranAc(null);
				olay("dogus", "Yeniden doğuldu", false);
			}
			return;
		}
		olumTik = 0;

		// Hasar: can azaldıysa haber ver (2 dk'da bir), çok azaldıysa ve "kaç" açıksa sunucudan çık
		float can = p.getHealth();
		if (sonCan >= 0f && can < sonCan - 0.01f) {
			if (kacis && can <= 6f) {
				olay("bitti", "Can " + kalp(can) + " kalbe indi, güvenlik için sunucudan çıkıldı", true);
				kapat(mc, "canAz");
				return;
			}
			if (hasarBildir && simdi - sonHasarBildirimi > 120_000) {
				sonHasarBildirimi = simdi;
				olay("hasar", "Hasar alıyor, can " + kalp(can) + "/" + kalp(p.getMaxHealth()) + " kalp", true);
			}
		}
		sonCan = can;

		// Girince komutlar: sırayla, 2 sn arayla. Sunucu şifre istediyse önce giriş bitsin (en fazla 30 sn bekler).
		if (komutSirasi >= 0 && simdi >= komutZamani && ekran == null) {
			if (Sifreler.girisBekliyor() && simdi - girisZamani < 30_000) {
				komutZamani = simdi + 1_000;
			} else if (komutSirasi >= girisKomutlari.length) {
				komutSirasi = -1;
				sonKomutlar = simdi;
			} else {
				String k = girisKomutlari[komutSirasi++].strip();
				komutZamani = simdi + 2_000;
				if (!k.isEmpty()) {
					if (k.startsWith("/")) p.connection.sendCommand(k.substring(1));
					else p.connection.sendChat(k);
					olay("komut", "Komut çalıştırıldı: " + gizle(k), false);
				}
			}
		}

		// Otomatik vur: bakılan şeye 1,2 sn'de bir sol tık (mob farmı)
		if (otoVur && ekran == null && ++vurTik >= 24) {
			vurTik = 0;
			KeyMapping.click(Uyum.atananTus(mc.options.keyAttack));
		}

		// Zıplama ve yeme: tuşu birkaç tik basılı tut
		if (ziplaTik > 0 && --ziplaTik == 0) mc.options.keyJump.setDown(false);
		if (yemeTik > 0) {
			if (--yemeTik == 0 || !p.isUsingItem() && yemeTik < 30) {
				mc.options.keyUse.setDown(false);
				yemeTik = 0;
			}
			return;
		}

		// Acıktıysa hotbar'daki yiyeceği ye
		if (ye && p.getFoodData().getFoodLevel() <= 14 && ekran == null) {
			int yuva = yiyecekYuvasi(p);
			if (yuva >= 0) {
				KeyMapping k = mc.options.keyHotbarSlots[yuva];
				KeyMapping.click(Uyum.atananTus(k));
				mc.options.keyUse.setDown(true);
				yemeTik = 60;
				olay("ye", "Acıktı, " + p.getInventory().getItem(yuva).getHoverName().getString() + " yendi", false);
				return;
			}
		}

		// Anti-AFK: 40-90 sn'de bir etrafa bak, ara sıra zıpla
		if (hareket && simdi >= sonrakiHareket) {
			planla();
			sonHareket = simdi;
			float yaw = p.getYRot() + (RASTGELE.nextFloat() * 120f - 60f);
			float pitch = Math.max(-30f, Math.min(30f, RASTGELE.nextFloat() * 40f - 20f));
			p.setYRot(yaw);
			p.setXRot(pitch);
			if (RASTGELE.nextInt(3) == 0 && p.onGround()) {
				mc.options.keyJump.setDown(true);
				ziplaTik = 3;
			}
		}
	}

	private static String kalp(float can) {
		float k = Math.round(can) / 2f;
		return k == Math.floor(k) ? String.valueOf((int) k) : String.valueOf(k);
	}

	/** Olaylarda şifre görünmesin: /login, /register gibi komutların gerisi gizlenir */
	private static String gizle(String komut) {
		String k = komut.startsWith("/") ? komut.substring(1) : komut;
		String ilk = k.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
		if (ilk.matches("l|log|login|giris|giriş|gir|reg|register|kayit|kayıt|kaydol|changepassword|cp")) return "/" + ilk + " ••••";
		return komut.length() > 60 ? komut.substring(0, 59) + "…" : komut;
	}

	/** Elindekini at (Q) ya da desteyi at (Ctrl+Q): oyunun gönderdiği paketin aynısı, sunucu eşyayı düşürür */
	private static void at(LocalPlayer p, boolean hepsi) {
		if (p.getMainHandItem().isEmpty()) return;
		p.connection.send(new ServerboundPlayerActionPacket(
			hepsi ? ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS : ServerboundPlayerActionPacket.Action.DROP_ITEM,
			BlockPos.ZERO, Direction.DOWN));
	}

	/** Launcher'ın AFK sayfasındaki hızlı işlemler */
	private static void eylem(Minecraft mc, String ad, String arg) {
		LocalPlayer p = mc.player;
		if (p == null || !baglanti.equals("bagli")) return;
		switch (ad) {
			case "at" -> at(p, false);
			case "hepsiniAt" -> at(p, true);
			case "zipla" -> { mc.options.keyJump.setDown(true); ziplaTik = 3; }
			case "egil" -> { egik = !egik; mc.options.keyShift.setDown(egik); }
			case "vur" -> KeyMapping.click(Uyum.atananTus(mc.options.keyAttack));
			case "kullan" -> KeyMapping.click(Uyum.atananTus(mc.options.keyUse));
			case "yuva" -> {
				try {
					int i = Integer.parseInt(arg.strip()) - 1;
					if (i >= 0 && i < 9) KeyMapping.click(Uyum.atananTus(mc.options.keyHotbarSlots[i]));
				} catch (NumberFormatException ignored) {
				}
			}
			default -> {
				return;
			}
		}
		sonHareket = System.currentTimeMillis();
	}

	private static void planla() {
		sonrakiHareket = System.currentTimeMillis() + 40_000L + RASTGELE.nextInt(50_000);
	}

	private static int yiyecekYuvasi(LocalPlayer p) {
		for (int i = 0; i < 9; i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!s.isEmpty() && Uyum.yiyecekMi(s)) return i;
		}
		return -1;
	}

	/* ---------------- Launcher ile dosyalar ---------------- */

	private static void ayarOku() {
		Path y = klasor.resolve("ayar.json");
		try {
			long z = Files.getLastModifiedTime(y).toMillis();
			if (z == ayarZamani) return;
			ayarZamani = z;
			JsonObject o = JsonParser.parseString(Files.readString(y, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.has("hareket")) hareket = o.get("hareket").getAsBoolean();
			if (o.has("baglan")) baglan = o.get("baglan").getAsBoolean();
			if (o.has("ye")) ye = o.get("ye").getAsBoolean();
			if (o.has("dogus")) dogus = o.get("dogus").getAsBoolean();
			if (o.has("hasarBildir")) hasarBildir = o.get("hasarBildir").getAsBoolean();
			if (o.has("kacis")) kacis = o.get("kacis").getAsBoolean();
			if (o.has("otoVur")) otoVur = o.get("otoVur").getAsBoolean();
			if (o.has("komutlar") && o.get("komutlar").isJsonArray()) {
				JsonArray l = o.getAsJsonArray("komutlar");
				String[] k = new String[Math.min(5, l.size())];
				for (int i = 0; i < k.length; i++) k[i] = l.get(i).getAsString();
				girisKomutlari = k;
			}
		} catch (Exception ignored) {
		}
	}

	private static void komutlariOku(Minecraft mc) {
		Path k = klasor.resolve("komut.txt");
		if (!Files.exists(k)) return;
		String icerik;
		try {
			icerik = Files.readString(k, StandardCharsets.UTF_8);
			Files.deleteIfExists(k);
		} catch (IOException e) {
			return;
		}
		for (String satir : icerik.split("\n")) {
			satir = satir.strip();
			if (satir.equals("dur")) {
				olay("bitti", "AFK durduruldu", false);
				kapat(mc, "durdu");
				return;
			}
			if (satir.startsWith("eylem ")) {
				String[] e = satir.substring(6).strip().split(" ", 2);
				eylem(mc, e[0], e.length > 1 ? e[1] : "");
				continue;
			}
			if (satir.startsWith("sohbet ") && mc.player != null && baglanti.equals("bagli")) {
				String m = satir.substring(7).strip();
				if (m.isEmpty()) continue;
				if (m.length() > 256) m = m.substring(0, 256);
				if (m.startsWith("/")) mc.player.connection.sendCommand(m.substring(1));
				else mc.player.connection.sendChat(m);
			}
		}
	}

	private static void kapat(Minecraft mc, String durum) {
		bitti = true;
		baglanti = durum;
		yaz(mc);
		mc.stop();
	}

	private static synchronized void yaz(Minecraft mc) {
		if (klasor == null) return;
		JsonObject o = new JsonObject();
		o.addProperty("surum", 1);
		o.addProperty("z", System.currentTimeMillis());
		o.addProperty("baglanti", baglanti);
		o.addProperty("sunucu", adres);
		o.addProperty("baslangic", BASLANGIC);
		o.addProperty("giris", girisZamani);
		o.addProperty("sonHareket", sonHareket);
		o.addProperty("yenidenBaglanma", yenidenBaglanma);
		o.addProperty("deneme", deneme);
		if (yenidenBaglanmaZamani > 0) o.addProperty("sonrakiDeneme", yenidenBaglanmaZamani);
		if (sonKopma != null) o.addProperty("sonKopma", sonKopma);
		Runtime r = Runtime.getRuntime();
		o.addProperty("ramMb", (r.totalMemory() - r.freeMemory()) / (1024 * 1024));
		try {
			LocalPlayer p = mc.player;
			if (p != null) {
				o.addProperty("ad", Uyum.profilAdi(p.getGameProfile()));
				o.addProperty("can", Math.round(p.getHealth() * 10f) / 10f);
				o.addProperty("canEnCok", p.getMaxHealth());
				o.addProperty("aclik", p.getFoodData().getFoodLevel());
				ItemStack el = p.getMainHandItem();
				o.addProperty("el", el.isEmpty() ? "" : el.getHoverName().getString());
				o.addProperty("egik", egik);
				o.addProperty("x", (int) Math.floor(p.getX()));
				o.addProperty("y", (int) Math.floor(p.getY()));
				o.addProperty("zk", (int) Math.floor(p.getZ()));
				o.addProperty("boyut", Uyum.boyut(p.level()));
				PlayerInfo b = p.connection.getPlayerInfo(p.getUUID());
				if (b != null) o.addProperty("ping", b.getLatency());
				o.addProperty("oyuncu", p.connection.getOnlinePlayers().size());
			}
		} catch (Throwable ignored) {
			// Oyun kapanırken ya da dünya değişirken: oyuncu bilgisi bu sefer yok
		}
		JsonArray olaylar = new JsonArray();
		synchronized (OLAYLAR) {
			OLAYLAR.forEach(olaylar::add);
		}
		o.add("olaylar", olaylar);
		JsonArray sohbet = new JsonArray();
		synchronized (SOHBET) {
			SOHBET.forEach(sohbet::add);
		}
		o.add("sohbet", sohbet);
		try {
			Path gecici = klasor.resolve("durum.json.tmp");
			Files.writeString(gecici, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(gecici, klasor.resolve("durum.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			try {
				Files.writeString(klasor.resolve("durum.json"), GSON.toJson(o), StandardCharsets.UTF_8);
			} catch (IOException ignored) {
			}
		}
	}

	/* ---------------- Pencere ---------------- */

	/**
	 * Oyun penceresini gizler: 26.x SDL3, eski sürümler GLFW kullanır; ikisi de çalışırken aranır.
	 * Gizlenemezse (bulunamazsa) pencere küçük ve sessiz açık kalır, AFK yine çalışır.
	 */
	private static boolean pencereyiGizle() {
		try {
			Class<?> sdl = Class.forName("org.lwjgl.sdl.SDLVideo");
			long w = (long) sdl.getMethod("SDL_GL_GetCurrentWindow").invoke(null);
			if (w == 0L) {
				// Vulkan çizimde GL penceresi yok: oyunun kendi penceresi
				w = pencereKimligi();
			}
			if (w != 0L) {
				sdl.getMethod("SDL_HideWindow", long.class).invoke(null, w);
				KczClient.LOG.info("[KCZ AFK] Pencere gizlendi (SDL)");
				return true;
			}
		} catch (Throwable ignored) {
		}
		try {
			Class<?> g = Class.forName("org.lwjgl.glfw.GLFW");
			long w = (long) g.getMethod("glfwGetCurrentContext").invoke(null);
			if (w != 0L) {
				g.getMethod("glfwHideWindow", long.class).invoke(null, w);
				KczClient.LOG.info("[KCZ AFK] Pencere gizlendi (GLFW)");
				return true;
			}
		} catch (Throwable ignored) {
		}
		KczClient.LOG.warn("[KCZ AFK] Pencere gizlenemedi");
		return true;
	}

	private static long pencereKimligi() {
		try {
			Object pencere = Minecraft.getInstance().getWindow();
			for (String ad : new String[] { "handle", "getWindow" }) {
				try {
					Method m = pencere.getClass().getMethod(ad);
					if (m.getReturnType() == long.class) return (long) m.invoke(pencere);
				} catch (NoSuchMethodException ignored) {
				}
			}
		} catch (Throwable ignored) {
		}
		return 0L;
	}
}
