package com.kcz.client;

import com.kcz.client.surum.HesapKatmani;
import com.kcz.client.surum.Uyum;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;


/**
 * Oyun içinde hesap değiştirme ve ekleme.
 *
 * Hesaplar launcher'da durur (giriş anahtarları Windows kasasında); oyun hiçbir anahtarı saklamaz.
 * - Launcher hesap listesini (sadece ad + uuid) köprü dosyasına (kcz-arkadaslar.json) yazar.
 * - Oyun "hesap_gec" / "hesap_ekle" isteğini kcz-davet-istek.json ile bırakır.
 * - Launcher o hesabın oturumunu tek seferlik kcz-hesap-oturum.json'a yazar; oyun okur, hemen siler
 *   ve Minecraft'ın hesaba bağlı nesnelerini yeni hesapla yeniden kurar.
 */
public final class Hesaplar {
	public record Hesap(String uuid, String ad) {
	}

	private static final long GECIS_ZAMAN_ASIMI = 45_000;

	private static List<Hesap> liste = List.of();
	/** Oyundan başlatılan "hesap ekle" girişi: "", "bekliyor", "kod", "hata", "tamam" */
	private static String girisDurum = "";
	private static String girisKod = "";
	private static String girisHata = "";
	private static long girisId = 0;

	/** Cevabı beklenen geçiş isteği (0: yok) */
	private static long gecisId = 0;
	private static long gecisZamani = 0;
	private static String gecisAd = "";
	/** Hesap ekranında gösterilen durum yazısı */
	private static String durum = "";
	private static boolean durumHata = false;
	private static boolean degistiriliyor = false;
	/** Ekran yenilensin diye her değişiklikte artar */
	private static int surum = 0;

	private Hesaplar() {
	}

	public static List<Hesap> liste() {
		return liste;
	}

	public static String girisDurum() {
		return girisDurum;
	}

	public static String girisKod() {
		return girisKod;
	}

	public static String girisHata() {
		return girisHata;
	}

	public static String durum() {
		return durum;
	}

	public static boolean durumHata() {
		return durumHata;
	}

	public static boolean mesgul() {
		return gecisId != 0 || degistiriliyor;
	}

	public static int surum() {
		return surum;
	}

	/** Oyunda şu an açık hesap mı? (uuid tiresiz gelir) */
	public static boolean oyundakiMi(Minecraft mc, Hesap h) {
		return tiresiz(mc.getUser().getProfileId()).equalsIgnoreCase(h.uuid().replace("-", ""));
	}

	private static String tiresiz(UUID u) {
		return u.toString().replace("-", "");
	}

	private static UUID uuidCoz(String s) {
		String t = s.replace("-", "");
		if (t.length() != 32) {
			throw new IllegalArgumentException(Dil.t("Geçersiz uuid: ") + s);
		}
		return UUID.fromString(t.substring(0, 8) + "-" + t.substring(8, 12) + "-" + t.substring(12, 16) + "-"
				+ t.substring(16, 20) + "-" + t.substring(20));
	}

	private static void durumYaz(String yazi, boolean hata) {
		durum = yazi;
		durumHata = hata;
		surum++;
	}

	private static String yazi(JsonObject o, String k) {
		JsonElement e = o == null ? null : o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	private static long sayi(JsonObject o, String k) {
		JsonElement e = o == null ? null : o.get(k);
		return e == null || e.isJsonNull() ? 0 : e.getAsLong();
	}

	/** Köprü dosyası her değiştiğinde Arkadaslar.tick içinden çağrılır. */
	static void oku(JsonObject k) {
		List<Hesap> l = new ArrayList<>();
		if (k.has("hesaplar") && k.get("hesaplar").isJsonObject()) {
			JsonArray a = k.getAsJsonObject("hesaplar").has("liste") ? k.getAsJsonObject("hesaplar").getAsJsonArray("liste") : new JsonArray();
			for (JsonElement e : a) {
				JsonObject o = e.getAsJsonObject();
				String ad = yazi(o, "ad");
				// Launcher'da isimle eklenen hesap: Microsoft listesinde değil, "isimle" bölümünde (bir kez) görünür
				if (o.has("cevrimdisi") && o.get("cevrimdisi").isJsonPrimitive() && o.get("cevrimdisi").getAsBoolean()) {
					if (gecerliAd(ad) && cevrimdisiAdlar().stream().noneMatch(x -> x.equalsIgnoreCase(ad))) {
						cevrimdisiAdlar().add(ad);
						cevrimdisiKaydet();
						surum++;
					}
					continue;
				}
				l.add(new Hesap(yazi(o, "uuid"), ad));
			}
		}
		if (!l.equals(liste)) {
			liste = List.copyOf(l);
			surum++;
		}
		// Oyundan başlatılan "hesap ekle" girişinin durumu
		if (k.has("hesapGiris") && k.get("hesapGiris").isJsonObject()) {
			JsonObject g = k.getAsJsonObject("hesapGiris");
			if (sayi(g, "id") == girisId && girisId != 0) {
				String d = yazi(g, "durum");
				if (!d.equals(girisDurum) || !yazi(g, "kod").equals(girisKod)) {
					girisDurum = d;
					girisKod = yazi(g, "kod");
					girisHata = yazi(g, "hata");
					if (d.equals("tamam")) {
						// Oturum dosyası geliyor: geçiş olarak bekle
						gecisId = girisId;
						gecisZamani = System.currentTimeMillis();
						gecisAd = yazi(g, "ad");
						durumYaz(gecisAd + Dil.t(" eklendi, hesaba geçiliyor…"), false);
					}
					surum++;
				}
			}
		}
		// Geçiş isteğine launcher'ın cevabı (hata varsa)
		if (k.has("hesapSonuc") && k.get("hesapSonuc").isJsonObject()) {
			JsonObject s = k.getAsJsonObject("hesapSonuc");
			if (gecisId != 0 && sayi(s, "id") == gecisId && !yazi(s, "hata").isEmpty()) {
				gecisId = 0;
				durumYaz(yazi(s, "hata"), true);
			}
		}
	}

	/** Başka bir kayıtlı hesaba geç (launcher oturumu yeniler ve gönderir). */
	public static void gec(Minecraft mc, Hesap h) {
		if (mesgul()) {
			return;
		}
		long id = System.currentTimeMillis();
		JsonObject o = new JsonObject();
		o.addProperty("tur", "hesap_gec");
		o.addProperty("uuid", h.uuid());
		o.addProperty("id", id);
		if (Arkadaslar.istekBirak(mc, o)) {
			gecisId = id;
			gecisZamani = System.currentTimeMillis();
			gecisAd = h.ad();
			durumYaz(h.ad() + Dil.t(" hesabına geçiliyor…"), false);
		}
	}

	/** Yeni Microsoft hesabı ekle: launcher tarayıcıda giriş sayfasını açar, kod burada gösterilir. */
	public static void ekle(Minecraft mc) {
		long id = System.currentTimeMillis();
		JsonObject o = new JsonObject();
		o.addProperty("tur", "hesap_ekle");
		o.addProperty("id", id);
		if (Arkadaslar.istekBirak(mc, o)) {
			girisId = id;
			girisDurum = "bekliyor";
			girisKod = "";
			girisHata = "";
			durumYaz("", false);
		}
	}

	public static void tarayiciAc(Minecraft mc) {
		JsonObject o = new JsonObject();
		o.addProperty("tur", "hesap_tarayici");
		Arkadaslar.istekBirak(mc, o);
	}

	public static void girisIptal(Minecraft mc) {
		JsonObject o = new JsonObject();
		o.addProperty("tur", "hesap_iptal");
		Arkadaslar.istekBirak(mc, o);
		girisId = 0;
		girisDurum = "";
		girisKod = "";
		surum++;
	}

	private static Path oturumDosyasi() {
		return FabricLoader.getInstance().getConfigDir().resolve("kcz-hesap-oturum.json");
	}

	/** Her tick: bekleyen geçiş varsa launcher'ın yazdığı oturum dosyasına bak. */
	public static void tick(Minecraft mc) {
		if (gecisId == 0) {
			return;
		}
		if (System.currentTimeMillis() - gecisZamani > GECIS_ZAMAN_ASIMI) {
			gecisId = 0;
			durumYaz(Dil.t("Launcher cevap vermedi. KÇZ Launcher açık mı?"), true);
			return;
		}
		Path p = oturumDosyasi();
		if (!Files.exists(p)) {
			return;
		}
		JsonObject o;
		try {
			o = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			return; // launcher yazarken denk geldi; sonraki tick'te tekrar
		} finally {
			// Anahtar diskte kalmasın: okur okumaz sil (başkasına aitse de eskimiştir)
			try {
				Files.deleteIfExists(p);
			} catch (Exception ignored) {
			}
		}
		if (sayi(o, "id") != gecisId) {
			return;
		}
		gecisId = 0;
		String ad = yazi(o, "ad");
		String erisim = yazi(o, "erisim");
		UUID uuid;
		try {
			uuid = uuidCoz(yazi(o, "uuid"));
		} catch (Exception e) {
			durumYaz(Dil.t("Launcher'dan gelen hesap bilgisi bozuk."), true);
			return;
		}
		degistir(mc, ad, uuid, erisim, false);
	}

	/* ---------- İsimle giriş (çevrimdışı) ----------
	   Launcher'daki Dil.t("Çevrimdışı Oyna") ile aynı: Microsoft girişi yok, UUID isimden hesaplanır
	   (vanilla: MD5("OfflinePlayer:<ad>")), böylece aynı isim her zaman aynı oyuncudur.
	   Sadece çevrimdışı (premium istemeyen) sunucularda ve tek oyunculuda geçerlidir.
	   Kullanılan isimler config/kcz-cevrimdisi.json'da durur (anahtar yok, sadece isim). */
	private static List<String> cevrimdisiAdlar = null;

	private static Path cevrimdisiDosyasi() {
		return FabricLoader.getInstance().getConfigDir().resolve("kcz-cevrimdisi.json");
	}

	public static List<String> cevrimdisiAdlar() {
		if (cevrimdisiAdlar == null) {
			List<String> l = new ArrayList<>();
			try {
				Path p = cevrimdisiDosyasi();
				if (Files.exists(p)) {
					JsonObject o = JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
					for (JsonElement e : o.getAsJsonArray("adlar")) {
						String ad = e.getAsString();
						if (gecerliAd(ad) && l.stream().noneMatch(x -> x.equalsIgnoreCase(ad))) {
							l.add(ad);
						}
					}
				}
			} catch (Exception e) {
				KczClient.LOG.warn("Çevrimdışı hesaplar okunamadı: {}", e.toString());
			}
			cevrimdisiAdlar = l;
		}
		return cevrimdisiAdlar;
	}

	private static void cevrimdisiKaydet() {
		try {
			JsonArray a = new JsonArray();
			cevrimdisiAdlar().forEach(a::add);
			JsonObject o = new JsonObject();
			o.add("adlar", a);
			Files.writeString(cevrimdisiDosyasi(), o.toString(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			KczClient.LOG.warn("Çevrimdışı hesaplar kaydedilemedi: {}", e.toString());
		}
	}

	/** Minecraft kullanıcı adı kuralı (launcher ile aynı): 3-16 karakter, harf, rakam veya _ */
	public static boolean gecerliAd(String ad) {
		return ad != null && ad.matches("[A-Za-z0-9_]{3,16}");
	}

	public static UUID cevrimdisiUuid(String ad) {
		return UUID.nameUUIDFromBytes(("OfflinePlayer:" + ad).getBytes(StandardCharsets.UTF_8));
	}

	public static boolean oyundakiAdMi(Minecraft mc, String ad) {
		return mc.getUser().getProfileId().equals(cevrimdisiUuid(ad));
	}

	/** Yazılan isimle (çevrimdışı) oyuna geç; isim listeye eklenir. Launcher gerekmez. */
	public static void cevrimdisiGec(Minecraft mc, String ad) {
		if (mesgul()) {
			return;
		}
		if (!gecerliAd(ad)) {
			durumYaz(Dil.t("İsim 3-16 karakter olmalı: harf, rakam veya _"), true);
			return;
		}
		List<String> l = cevrimdisiAdlar();
		if (l.stream().noneMatch(x -> x.equals(ad))) {
			l.removeIf(x -> x.equalsIgnoreCase(ad));
			l.add(0, ad);
			cevrimdisiKaydet();
			surum++;
		}
		degistir(mc, ad, cevrimdisiUuid(ad), "", true);
	}

	public static void cevrimdisiSil(String ad) {
		if (cevrimdisiAdlar().remove(ad)) {
			cevrimdisiKaydet();
			surum++;
		}
	}

	/** Hazırlık arka planda (ağ), uygulama ana thread'de. */
	/** Hazırlık arka planda (ağ), uygulama ana thread'de. Sürüme bağlı kısım: HesapKatmani. */
	private static void degistir(Minecraft mc, String ad, UUID uuid, String erisim, boolean cevrimdisi) {
		degistiriliyor = true;
		durumYaz(ad + Dil.t(" hesabına geçiliyor…"), false);
		CompletableFuture.supplyAsync(() -> HesapKatmani.hazirla(mc, ad, uuid, erisim, cevrimdisi), HesapKatmani.havuz())
				.whenComplete((hazir, hata) -> mc.execute(() -> {
			degistiriliyor = false;
			if (hata != null) {
				KczClient.LOG.warn("Hesap değiştirilemedi", hata);
				durumYaz(Dil.t("Hesap değiştirilemedi: ") + (hata.getMessage() == null ? hata.toString() : hata.getMessage()), true);
				return;
			}
			ServerData sunucu = mc.level != null && !mc.isLocalServer() ? mc.getCurrentServer() : null;
			boolean dunyada = mc.level != null;
			try {
				if (dunyada) {
					HesapKatmani.dunyadanCik(mc, Component.literal(Dil.t("Hesap değiştiriliyor…")));
				}
				HesapKatmani.uygula(mc, hazir);
			} catch (Throwable t) {
				KczClient.LOG.error("Hesap değiştirilirken hata", t);
				durumYaz(Dil.t("Hesap değiştirilemedi: ") + t, true);
				if (dunyada) {
					Uyum.ekranAc(new TitleScreen());
				}
				return;
			}
			durumYaz(ad + Dil.t(" hesabına geçildi."), false);
			Arkadaslar.bildir(mc, Dil.t("Hesap değiştirildi"), ad);
			if (sunucu != null) {
				HesapKatmani.baglan(mc, sunucu);
			} else if (dunyada) {
				Uyum.ekranAc(new TitleScreen());
			}
		}));
	}
}