package com.kcz.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Bir oyuncunun launcher'daki dolabında takılı olanlar (köprü dosyasından). Boş = takılı değil. */
public record Dolap(String pet, String petRenk, boolean omuzda, int seviye, String sapka, String maske, String zirh, String sirt, String pelerin, String petAdi) {
	private static final String KIMLIK = "[a-z0-9_]{1,30}";

	private static String yazi(JsonObject o, String k, String kural) {
		JsonElement e = o.get(k);
		String s = e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
		return s.matches(kural) ? s : "";
	}

	/** Pet adı: harf, rakam, boşluk ve ._- (Türkçe harfler dahil), en çok 16 karakter. Sunucu da süzer. */
	private static String ad(JsonObject o) {
		JsonElement e = o.get("pet_adi");
		String s = e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
		s = s.replaceAll("[^\\p{L}\\p{N} ._-]", "").replaceAll("\\s+", " ").strip();
		return s.codePointCount(0, s.length()) > 16 ? s.substring(0, s.offsetByCodePoints(0, 16)) : s;
	}

	/** Değerler başka oyunculardan gelir: tanınmayan her şey boş sayılır */
	static Dolap oku(JsonElement e) {
		if (e == null || !e.isJsonObject()) return null;
		JsonObject o = e.getAsJsonObject();
		int sv = 1;
		try {
			if (o.has("sv")) sv = Math.max(1, Math.min(50, o.get("sv").getAsInt()));
		} catch (RuntimeException x) {
			// sayı değilse 1. seviye
		}
		return new Dolap(yazi(o, "pet", KIMLIK), yazi(o, "petRenk", "#[0-9a-f]{6}"), "omuz".equals(yazi(o, "yer", "[a-z]{1,8}")), sv,
				yazi(o, "sapka", KIMLIK), yazi(o, "maske", KIMLIK), yazi(o, "zirh", KIMLIK), yazi(o, "sirt", KIMLIK), yazi(o, "pelerin", KIMLIK), ad(o));
	}
}
