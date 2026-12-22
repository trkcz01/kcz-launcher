package com.kcz.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

/**
 * KCZ Client ayarları: config/kcz-client.json
 * Launcher oyunu açmadan önce bu dosyayı (tema renkleriyle) yazar,
 * oyun kapanınca da oyunda yapılan değişiklikleri geri okur.
 */
public class Ayar {
	// Oyun içi özellikler (hemen uygulanır)
	public boolean zoom = true;
	/** En fazla yakınlaşma (tekerlekle buraya kadar çıkılır) */
	public float zoomKat = 4f;
	/** C'ye basınca ilk yakınlaşma */
	public float zoomBaslangic = 3f;
	/** ESKİ (12-05 öncesi): 5 grup kutusunun yeri, ad -> {x, y} ekran oranı. Yeni yeri olmayan göstergeler buradan dizilir. */
	public java.util.Map<String, float[]> hudKonum = new java.util.HashMap<>();
	/** Her HUD göstergesinin yeri, boyutu ve arka planı (HUD'u düzenle). Yoksa varsayılan yerde. */
	public java.util.Map<String, HudYer> hudYer = new java.util.HashMap<>();
	/** Yön göstergesi (null: eskisi gibi koordinatla birlikte) */
	public Boolean yon = null;

	/** Bir göstergenin yeri: en yakın kenara/ortaya göre (pencere boyutu değişse de yerinde kalır) */
	public static class HudYer {
		/** 0 sol, 1 orta, 2 sağ */
		public int yatay = 0;
		/** 0 üst, 1 orta, 2 alt */
		public int dikey = 0;
		/** O kenardan uzaklık (GUI pikseli; ortadaysa merkezden kayma) */
		public float x = 0f, y = 0f;
		public float olcek = 1f;
		public boolean arkaplan = true;
	}

	public boolean yonAcik() {
		return yon != null ? yon : koordinat;
	}
	public boolean fps = true;
	public boolean ping = true;
	public boolean tuslar = false;
	public String konum = "sol-ust";
	public boolean koordinat = false;   // XYZ ve yön
	public boolean zirh = false;        // zırh dayanıklılığı
	public boolean iksir = false;       // iksir etkileri ve kalan süre
	public boolean cps = false;         // saniyedeki tıklama
	public boolean eldeki = false;      // eldeki eşyanın dayanıklılığı
	public boolean okSayisi = false;    // envanterdeki ok sayısı
	public boolean totem = false;       // envanterdeki totem sayısı
	public boolean hiz = false;         // hız (blok/saniye)
	public boolean saat = false;        // gerçek saat
	public boolean surekliKos = false;  // ileri giderken kendiliğinden koş
	public boolean egilmeTut = false;   // eğilme: bir kere bas, açık kalsın
	/** Komut çarkı: G basılı tutulunca açılır, fareyle seçilip bırakılınca komut gider */
	public boolean komutCarki = true;
	/** "G'yi basılı tut" ipucu bir kere gösterildi mi */
	public boolean carkIpucu = false;
	/** Çarkın dilimleri (saat 12'den başlayıp saat yönünde) */
	public java.util.List<CarkDilim> cark = varsayilanCark();
	/** Esc kamerası: "kus" kuş bakışı 10 blok yukarıdan (varsayılan), "f5" arkadan 5 blok, "kapali" normal Esc */
	public String escKamera = "kus";
	/**
	 * Eski ayarların geçişi: 1 = 0.0.106'da (kamera çalışmıyordu) kapatılan bir kereliğine açıldı;
	 * 2 = eski stiller yenilere çevrildi (360 → kuş bakışı, önden → F5)
	 */
	public int escKameraGocu = 0;
	/** Esc menüsü solda KCZ paneli olsun (her temada; kapalıysa oyunun kendi menüsü + KCZ düğmeleri) */
	public boolean escTasarim = true;
	/** Esc panelinde yeni yazı tipleri (başlık Exo 2, düğmeler Montserrat) */
	public boolean yaziTipi = true;
	public boolean nisangah = false;    // özel nişangah
	public String nisangahSekil = "arti";
	public String nisangahRenk = "beyaz";
	public int nisangahBoyut = 2;       // 1-3
	public boolean nisangahDinamik = true; // yaratığa bakınca renk değişsin
	// KCZ optimizasyonu: pencere arkadayken FPS'i düşür
	public boolean arkaplanFps = true;
	// Tam ekran (F11) çerçevesiz pencere olur: Alt-Tab'da kararma ve donma olmaz
	public boolean kenarliksiz = true;

	// Düşük sistem / Güçlü sistem (ikisi aynı anda açık olmaz). Ayrıntılar ⋮ ile seçilir.
	public boolean dusukSistem = false;
	public boolean gucluSistem = false;
	public Dusuk dusuk = new Dusuk();
	public Guclu guclu = new Guclu();
	/** Dinamik görüş mesafesinin hedeflediği FPS */
	public int hedefFps = 60;
	/** Akıllı FPS sınırı: "kapali", "hz" (ekranın Hz'i), "pil" (en çok 60). Menüde 60, AFK'de 30. */
	public String akilliFps = "kapali";
	/** Oyun sonu performans özeti için ölçüm */
	public boolean olcum = true;
	/** Oyun açılınca launcher: "acik" görünür kalır, "kucult", "kapat" uyur (launcher yazar; oyundan değişince köprüyle bildirilir) */
	public String oyunAcilinca = "acik";
	/** Menü dili: "tr", "en", "az", "de" (launcher'dan gelir) */
	public String dil = "tr";
	/** Aynı anda en çok kaç pet çizilir (en yakındakiler; kendi petin hep dahil). Düşük sistemde en çok 4 */
	public int petSiniri = 8;
	/** Petlerin üstünde adları yazsın mı */
	public boolean petAdlari = true;
	/** RAM'i bilgisayara göre launcher seçsin (oyunu açınca uygulanır) */
	public boolean otomatikRam = true;
	/** Launcher'ın bu açılışta verdiği RAM (GB, sadece gösterim) */
	public int ramGb = 0;
	/** Tek oyunculu dünyada daha hızlı chunk yükleme (C2ME, deneysel; oyunu açınca uygulanır) */
	public boolean hizliDunya = false;
	/** Akıllı görüş mesafesi: FPS hedefin altına uzun süre düşerse görüş bir kademe kısılır, düzelince geri gelir (herkes için) */
	public boolean akilliGorus = true;
	/** FPS modları (launcher kurar, oyunu yeniden açınca uygulanır): sandık/tabela (Enhanced Block Entities), arayüz (Exordium),
	 *  ışık (ScalableLux, deneysel), NVIDIA kartlar (Nvidium) */
	public boolean blokHizli = true;
	public boolean arayuzHizli = true;
	public boolean isikHizli = false;
	public boolean nvidium = true;

	/** Zayıf bilgisayarlar: FPS için kısılanlar */
	public static class Dusuk {
		public boolean animasyon = true;     // su, lav, ateş animasyonları durur
		public boolean uzakVarlik = true;    // uzaktaki yaratıklar ve eşya çerçeveleri çizilmez
		public boolean parcacik = true;      // parçacık sınırı
		public boolean menuFps = true;       // menüde / duraklatınca 30 FPS
		public boolean dinamikGorus = true;  // FPS düşerse görüş mesafesi kendiliğinden azalır
		public int gorusAlt = 6;             // dinamik görüşün inebileceği en düşük mesafe
		public boolean tabela = true;        // uzaktaki tabela yazıları gizlenir
		public boolean yagis = true;         // yağmur ve kar azalır
		public boolean gokyuzu = true;       // yıldızlar ve gün batımı renkleri kapanır
		public boolean isimEtiketi = true;   // uzaktaki isimler gizlenir
	}

	/** Güçlü bilgisayarlar: görüntü kalitesi */
	public static class Guclu {
		public boolean kenar = true;         // kenar yumuşatma (FXAA)
		public boolean keskin = true;        // keskinleştirme
		public boolean renk = false;         // renk canlılığı ve kontrast
		public boolean bulaniklik = false;   // hareket bulanıklığı
		public boolean hzFps = true;         // FPS sınırı ekranın Hz'i
	}

	// Eklentiler (launcher bir sonraki açılışta uygular)
	public boolean optimizasyon = true;
	public boolean shader = false;
	public boolean sesliSohbet = false;
	public boolean uzakGorus = false;
	/** KCZ yakınlık sesli sohbeti (sunucuda mod gerekmez, sadece KCZ kullananlar birbirini duyar) */
	public boolean yakinSes = false;
	/** Sesli sohbette sadece arkadaşlarla bağlan (IP adresi yabancılara gitmesin) */
	public boolean sesSadeceArkadas = true;
	// Ses ayarları ekranı (SesEkrani): launcher kcz-ses.json'dan okuyup sese uygular
	/** "bas" = bas-konuş, "ses" = sesle açılır (konuşunca kendiliğinden) */
	public String sesMod = "bas";
	/** Sesle açılma eşiği (0..1, -60 dB .. 0 dB) */
	public float sesEsik = 0.45f;
	/** Mikrofon sesi ve herkesin sesi (0..2 = %0..%200) */
	public float mikKazanc = 1f;
	public float genelSes = 1f;
	public boolean mikKapali = false;
	/** Kimseyi duymaz (ve konuşamaz), Discord'daki gibi */
	public boolean sagir = false;
	/** Kişi başı ses (Minecraft UUID -> 0..2) ve susturulanlar */
	public java.util.Map<String, Float> kisiSes = new java.util.HashMap<>();
	public java.util.List<String> kisiSustur = new java.util.ArrayList<>();
	/** Mikrofon / hoparlör ("" = Windows'un varsayılanı) */
	public String girisCihaz = "";
	public String cikisCihaz = "";
	/** Oyuncuların başının üstünde ses simgesi (kapalı, konuşuyor, susturdun) */
	public boolean sesSimge = true;
	/** Tab listesinde KÇZ kullananların önündeki K simgesi (kapatınca sadece sende gizlenir) */
	public boolean tabSimge = true;
	/** Arkadaş oyuna girince bildir */
	public boolean arkadasBildirim = true;
	/** Oyundaki petler: "herkes" (KCZ kullanan herkesinki), "ben" (sadece kendi petim), "kapali" */
	public String petler = "herkes";
	/** Oyundaki kıyafetler (şapka, maske, zırh, sırt, pelerin): "herkes", "ben", "kapali" */
	public String kiyafetler = "herkes";
	/** Sunucu şifresi (/login) hatırlansın ve aynı sunucuda otomatik girilsin (Sifreler) */
	public boolean sifreHatirla = true;
	/** Sessiz giriş: şifre kayıtlıysa sunucunun giriş mesajları giriş bitene kadar gizlenir (Sifreler) */
	public boolean sifreSessiz = true;
	public boolean kayit = false;
	/** KCZ Tekrar (3D tekrar): sürekli kayıt açık mı (son tekrarDakika dakika hep tutulur, F8 ile kaydedilir) */
	public boolean tekrarHalka = false;
	public int tekrarDakika = 5;
	/**
	 * Tekrar kayıt biçimi: "otomatik" (dünyaya girince kendiliğinden kaydeder, sınırı aşınca en eski otomatik
	 * kayıt silinir), "elle" (sadece F7), "halka" (son X dakika). Boşsa eski ayardan: tekrarHalka → halka, değilse otomatik.
	 */
	public String tekrarMod = null;
	/** Otomatik kayıtların toplam sınırı (GB) */
	public int tekrarSinirGb = 10;

	public Tema tema = new Tema();

	public static final int CARK_DILIM = 8;

	/** Çarkın bir dilimi. komut "/" ile başlarsa komut olarak, değilse sohbete mesaj olarak gider. */
	public static class CarkDilim {
		public String ad = "";
		public String komut = "";
		/** Eşya kimliği (ör. minecraft:compass) */
		public String simge = "";

		public CarkDilim() {
		}

		public CarkDilim(String ad, String komut, String simge) {
			this.ad = ad;
			this.komut = komut;
			this.simge = simge;
		}

		public boolean bos() {
			return komut == null || komut.isBlank();
		}
	}

	/** Varsayılan çark: OxeS'te en çok yazılan komutlar, son dilim oyuncuya boş bırakılır */
	public static java.util.List<CarkDilim> varsayilanCark() {
		return new java.util.ArrayList<>(java.util.List.of(
				new CarkDilim("Spawn", "/spawn", "minecraft:compass"),
				new CarkDilim("Ev", "/home", "minecraft:red_bed"),
				new CarkDilim("Market", "/market", "minecraft:emerald"),
				new CarkDilim("Açık Artırma", "/ah", "minecraft:gold_ingot"),
				new CarkDilim("Sipariş", "/siparis", "minecraft:chest"),
				new CarkDilim("Teslimat", "/teslimat", "minecraft:barrel"),
				new CarkDilim("Kazı yarışı", "/kazi", "minecraft:diamond_pickaxe"),
				new CarkDilim()));
	}

	public static class Tema {
		public String zemin = "#232328";
		public String zemin2 = "#0d0d10";
		public String vurgu = "#a1a1aa";
		/** Launcher teması (gri, siyah, end, nether, dunya, performans): menüdeki maskot ve süsler */
		public String ad = "gri";
		/** Launcher'da "Tema maskotu" açık mı */
		public boolean maskot = true;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Ayar mevcut = new Ayar();

	public static Ayar get() {
		return mevcut;
	}

	private static Path dosya() {
		return FabricLoader.getInstance().getConfigDir().resolve("kcz-client.json");
	}

	public static void yukle() {
		try {
			Path d = dosya();
			if (Files.exists(d)) {
				Ayar a = GSON.fromJson(Files.readString(d, StandardCharsets.UTF_8), Ayar.class);
				if (a != null) {
					if (a.tema == null) a.tema = new Tema();
					if (a.konum == null) a.konum = "sol-ust";
					if (a.zoomKat < 1.5f || a.zoomKat > 128f) a.zoomKat = 4f;
					if (a.zoomBaslangic < 1.5f || a.zoomBaslangic > 16f) a.zoomBaslangic = 3f;
					if (a.hudKonum == null) a.hudKonum = new java.util.HashMap<>();
					if (a.hudYer == null) a.hudYer = new java.util.HashMap<>();
					a.hudYer.values().removeIf(java.util.Objects::isNull);
					for (HudYer y : a.hudYer.values()) {
						y.yatay = Math.max(0, Math.min(2, y.yatay));
						y.dikey = Math.max(0, Math.min(2, y.dikey));
						if (!(y.olcek >= 0.5f && y.olcek <= 2f)) y.olcek = 1f;
						if (!Float.isFinite(y.x)) y.x = 0f;
						if (!Float.isFinite(y.y)) y.y = 0f;
					}
					if (a.nisangahSekil == null) a.nisangahSekil = "arti";
					if (a.nisangahRenk == null) a.nisangahRenk = "beyaz";
					if (a.dusuk == null) a.dusuk = new Dusuk();
					if (a.guclu == null) a.guclu = new Guclu();
					if (a.dusuk.gorusAlt < 2 || a.dusuk.gorusAlt > 32) a.dusuk.gorusAlt = 6;
					if (a.hedefFps != 30 && a.hedefFps != 60 && a.hedefFps != 100) a.hedefFps = 60;
					if (a.dusukSistem && a.gucluSistem) a.gucluSistem = false;
					if (!"hz".equals(a.akilliFps) && !"pil".equals(a.akilliFps)) a.akilliFps = "kapali";
					if (a.dil == null || !java.util.List.of("en", "az", "de").contains(a.dil)) a.dil = "tr";
					if (a.escKameraGocu < 1 && "kapali".equals(a.escKamera)) a.escKamera = "kus";
					if (a.escKameraGocu < 2) {
						if ("salinan".equals(a.escKamera)) a.escKamera = "f5";
						a.escKameraGocu = 2;
					}
					if (!"f5".equals(a.escKamera) && !"kapali".equals(a.escKamera)) a.escKamera = "kus";
					if (!"ses".equals(a.sesMod)) a.sesMod = "bas";
					a.sesEsik = sinir(a.sesEsik, 0.05f, 0.95f, 0.45f);
					a.mikKazanc = sinir(a.mikKazanc, 0f, 2f, 1f);
					a.genelSes = sinir(a.genelSes, 0f, 2f, 1f);
					if (a.kisiSes == null) a.kisiSes = new java.util.HashMap<>();
					a.kisiSes = new java.util.HashMap<>(a.kisiSes);
					a.kisiSes.entrySet().removeIf(e -> e.getKey() == null || e.getValue() == null || !Float.isFinite(e.getValue()));
					a.kisiSes.replaceAll((k, v) -> Math.max(0f, Math.min(2f, v)));
					if (a.kisiSustur == null) a.kisiSustur = new java.util.ArrayList<>();
					a.kisiSustur = new java.util.ArrayList<>(a.kisiSustur);
					a.kisiSustur.removeIf(java.util.Objects::isNull);
					if (a.girisCihaz == null) a.girisCihaz = "";
					if (a.cikisCihaz == null) a.cikisCihaz = "";
					if (!"kucult".equals(a.oyunAcilinca) && !"kapat".equals(a.oyunAcilinca)) a.oyunAcilinca = "acik";
					if (a.cark == null) a.cark = varsayilanCark();
					a.cark = new java.util.ArrayList<>(a.cark);
					a.cark.replaceAll(x -> x == null ? new CarkDilim() : x);
					for (CarkDilim x : a.cark) {
						if (x.ad == null) x.ad = "";
						if (x.komut == null) x.komut = "";
						if (x.simge == null) x.simge = "";
					}
					while (a.cark.size() < CARK_DILIM) a.cark.add(new CarkDilim());
					while (a.cark.size() > CARK_DILIM) a.cark.remove(a.cark.size() - 1);
					mevcut = a;
				}
			}
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ ayarları okunamadı: {}", e.toString());
		}
	}

	private static float sinir(float v, float en, float cok, float yedek) {
		return Float.isFinite(v) ? Math.max(en, Math.min(cok, v)) : yedek;
	}

	public static void kaydet() {
		try {
			Files.createDirectories(dosya().getParent());
			Files.writeString(dosya(), GSON.toJson(mevcut), StandardCharsets.UTF_8);
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ ayarları yazılamadı: {}", e.toString());
		}
	}

	/** "#rrggbb" -> 0xAARRGGBB */
	public static int renk(String hex, int alfa, int yedek) {
		try {
			String h = hex.startsWith("#") ? hex.substring(1) : hex;
			int rgb = Integer.parseInt(h, 16) & 0xFFFFFF;
			return (alfa & 0xFF) << 24 | rgb;
		} catch (Exception e) {
			return yedek;
		}
	}

	/** Rengi beyaza doğru açar (0..1) */
	public static int ac(int argb, float oran) {
		int a = argb >>> 24, r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
		r = (int) (r + (255 - r) * oran);
		g = (int) (g + (255 - g) * oran);
		b = (int) (b + (255 - b) * oran);
		return a << 24 | r << 16 | g << 8 | b;
	}

	/** Vurgu açık renkse üstüne koyu yazı */
	public static int ustYazi(int argb) {
		int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
		return 0.299 * r + 0.587 * g + 0.114 * b > 150 ? 0xFF0B0D10 : 0xFFFFFFFF;
	}
}
