package com.kcz.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.client.Minecraft;

/**
 * Geçmiş kaydı (klip) durumu: launcher köprü dosyasında ("klip") her 2 sn'de gelir. Kayıt menüsünde (F9)
 * değiştirilen ayar hemen burada görünür, launcher'a istek olarak gider ve launcher onaylayana kadar
 * (en çok 8 sn) yerel değer geçerli kalır.
 */
public final class Klip {
	/** Son klip (menüdeki liste) */
	public record Bilgi(String ad, long zaman, double sure, long boyut) {
	}

	/** Mikrofon: launcher'daki Windows aygıt kimliği ve adı */
	public record Mikrofon(String id, String ad) {
	}

	private static JsonObject son = new JsonObject();
	/** köprü adı -> {değer, zaman} */
	private static final Map<String, Object[]> bekleyen = new HashMap<>();
	private static final long BEKLE_MS = 8000;

	private Klip() {
	}

	/** Arkadaslar.tick köprüyü okuyunca çağırır */
	static void oku(JsonObject kopru) {
		if (kopru.has("klip") && kopru.get("klip").isJsonObject()) {
			son = kopru.getAsJsonObject("klip");
			// Launcher aynı değeri yazdıysa bekleyen değer artık gerekmez
			long simdi = System.currentTimeMillis();
			bekleyen.entrySet().removeIf(e -> simdi - (Long) e.getValue()[1] > BEKLE_MS
					|| (son.has(e.getKey()) && son.get(e.getKey()).equals(e.getValue()[0])));
		}
	}

	/** Launcher bağlı ve klip bilgisi gönderiyor mu */
	public static boolean bagli() {
		return Arkadaslar.bagli() && son.has("destek");
	}

	private static JsonElement al(String ad) {
		Object[] b = bekleyen.get(ad);
		if (b != null && System.currentTimeMillis() - (Long) b[1] <= BEKLE_MS) return (JsonElement) b[0];
		JsonElement e = son.get(ad);
		return e == null || e.isJsonNull() ? null : e;
	}

	public static boolean dogru(String ad) {
		JsonElement e = al(ad);
		try {
			return e != null && e.getAsBoolean();
		} catch (Exception x) {
			return false;
		}
	}

	public static String yazi(String ad) {
		JsonElement e = al(ad);
		try {
			return e == null ? "" : e.getAsString();
		} catch (Exception x) {
			return "";
		}
	}

	public static double sayi(String ad, double varsayilan) {
		JsonElement e = al(ad);
		try {
			return e == null ? varsayilan : e.getAsDouble();
		} catch (Exception x) {
			return varsayilan;
		}
	}

	/** "yuksek", "orta", "dusuk" (bilinmiyorsa "orta") */
	public static String seviye() {
		String s = yazi("seviye");
		return s.isEmpty() ? "orta" : s;
	}

	public static boolean kilitli() {
		return !dogru("destek") || "dusuk".equals(seviye());
	}

	/**
	 * Ayar değiştir: menüde hemen görünür, launcher'a gider.
	 *
	 * @param kopruAd köprüdeki adı (acik, sure, kalite…)
	 * @param ayarAd  launcher ayarındaki adı (klip, klipSure, klipKalite…)
	 */
	public static void ayarla(Minecraft mc, String kopruAd, String ayarAd, JsonElement deger) {
		bekleyen.put(kopruAd, new Object[] { deger, System.currentTimeMillis() });
		JsonObject o = new JsonObject();
		o.addProperty("tur", "klip_ayar");
		o.add(ayarAd, deger);
		Arkadaslar.istekBirak(mc, o);
	}

	/** Sadece menüde göster (sürgü sürüklenirken); bırakınca ayarla() gönderir */
	public static void yerel(String kopruAd, JsonElement deger) {
		bekleyen.put(kopruAd, new Object[] { deger, System.currentTimeMillis() });
	}

	public static void ayarla(Minecraft mc, String kopruAd, String ayarAd, boolean v) {
		ayarla(mc, kopruAd, ayarAd, new JsonPrimitive(v));
	}

	public static void ayarla(Minecraft mc, String kopruAd, String ayarAd, Number v) {
		ayarla(mc, kopruAd, ayarAd, new JsonPrimitive(v));
	}

	public static void ayarla(Minecraft mc, String kopruAd, String ayarAd, String v) {
		ayarla(mc, kopruAd, ayarAd, new JsonPrimitive(v));
	}

	public static List<Bilgi> sonKlipler() {
		List<Bilgi> l = new ArrayList<>();
		JsonElement e = son.get("son");
		if (e == null || !e.isJsonArray()) return l;
		for (JsonElement x : e.getAsJsonArray()) {
			try {
				JsonObject o = x.getAsJsonObject();
				l.add(new Bilgi(o.get("ad").getAsString(), o.get("zaman").getAsLong(), o.get("sure").getAsDouble(), o.get("boyut").getAsLong()));
			} catch (Exception ignored) {
			}
		}
		return l;
	}

	public static List<Mikrofon> mikler() {
		List<Mikrofon> l = new ArrayList<>();
		JsonElement e = son.get("mikler");
		if (e == null || !e.isJsonArray()) return l;
		for (JsonElement x : (JsonArray) e) {
			try {
				JsonObject o = x.getAsJsonObject();
				l.add(new Mikrofon(o.get("id").getAsString(), o.get("ad").getAsString()));
			} catch (Exception ignored) {
			}
		}
		return l;
	}

	/** Launcher'a basit istek (klip, klip_goster, klip_klasor) */
	public static boolean istek(Minecraft mc, String tur, String ad) {
		JsonObject o = new JsonObject();
		o.addProperty("tur", tur);
		if (ad != null) o.addProperty("ad", ad);
		return Arkadaslar.istekBirak(mc, o);
	}
}
