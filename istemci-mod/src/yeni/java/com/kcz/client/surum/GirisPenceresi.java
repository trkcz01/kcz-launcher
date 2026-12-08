package com.kcz.client.surum;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.google.gson.JsonParser;
import com.kcz.client.Dil;
import com.kcz.client.KczClient;
import com.kcz.client.Sifreler;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.dialog.Dialog;

/**
 * Sunucunun giriş penceresi (26.x diyalog): AuthMe benzeri eklentiler şifreyi sohbet yerine pencereyle isteyebilir.
 * <ul>
 * <li>Etiketi "Şifre / Password / Parola" olan yazı kutuları bulunur (etiket yoksa: başlığı giriş/kayıt olan ve en
 * fazla 2 kutulu pencere).</li>
 * <li>Kutudaki yazı yıldızla gizlenir; yanında "Göster" düğmesi, kayıt penceresinde "Güçlü şifre" düğmesi çıkar.</li>
 * <li>Şifre kayıtlıysa giriş penceresi açılınca kutu doldurulur ve "Giriş" düğmesine basılır.</li>
 * <li>Oyuncu düğmeye basınca (GirisPenceresiMixin → gonderiliyor) yazdığı şifre Sifreler'e gider; sunucu kabul
 * edince kaydedilir.</li>
 * </ul>
 */
public final class GirisPenceresi {
	private GirisPenceresi() {
	}

	private static final class Durum {
		List<EditBox> kutular = List.of();
		boolean kayit, degistir;
		/** Otomatik doldurulup gönderildi (bu pencerede bir kere) */
		boolean dolduruldu;
		String uretilen;
		Button goster, guclu;
	}

	private static final Map<Screen, Durum> DURUMLAR = new WeakHashMap<>();

	public static void baslat() {
		ScreenEvents.AFTER_INIT.register((mc, ekran, g, y) -> {
			if (ekran instanceof DialogScreen<?> d) {
				try {
					kur(mc, d);
				} catch (Exception e) {
					KczClient.LOG.warn("KCZ giriş penceresi hazırlanamadı: {}", e.toString());
				}
			}
		});
	}

	/** Ekrandaki (kaydırmalı alanların içindekiler dahil) bütün parçalar */
	private static void topla(List<? extends GuiEventListener> l, List<GuiEventListener> cikti) {
		for (GuiEventListener g : l) {
			cikti.add(g);
			if (g instanceof ContainerEventHandler c) topla(c.children(), cikti);
		}
	}

	private static List<GuiEventListener> parcalar(Screen s) {
		List<GuiEventListener> l = new ArrayList<>();
		topla(s.children(), l);
		return l;
	}

	private static String etiket(EditBox k) {
		return Sifreler.sade(k.getMessage().getString());
	}

	private static void kur(Minecraft mc, DialogScreen<?> d) {
		if (!Sifreler.sunucudaMi()) return;
		List<EditBox> hepsi = new ArrayList<>();
		for (GuiEventListener g : parcalar(d)) {
			if (g instanceof EditBox k) hepsi.add(k);
		}
		if (hepsi.isEmpty()) return;
		String baslik = Sifreler.sade(d.getTitle().getString());
		List<EditBox> sifre = new ArrayList<>();
		for (EditBox k : hepsi) {
			if (Sifreler.sifreEtiketi(etiket(k))) sifre.add(k);
		}
		// Etiket yoksa: başlığı giriş/kayıt penceresi gibi ve en fazla 2 kutu
		if (sifre.isEmpty() && hepsi.size() <= 2 && Sifreler.girisYazisi(baslik)) {
			for (EditBox k : hepsi) {
				if (!Sifreler.baskaAlan(etiket(k))) sifre.add(k);
			}
		}
		if (sifre.isEmpty()) return;
		Durum du = DURUMLAR.computeIfAbsent(d, x -> new Durum());
		du.kutular = sifre;
		StringBuilder yazilar = new StringBuilder(baslik);
		for (EditBox k : sifre) yazilar.append(' ').append(etiket(k));
		String t = yazilar.toString();
		du.degistir = sifre.size() >= 2 && (t.contains("eski") || t.contains("old") || t.contains("mevcut") || t.contains("current"));
		du.kayit = !du.degistir && (Sifreler.kayitYazisi(t) || sifre.size() == 2);

		// Yazarken yıldız
		for (EditBox k : sifre) {
			Uyum.yaziBicimiEkle(k, (parca, bas) -> Sifreler.gosteriliyor() ? null : Sifreler.yildiz(parca));
		}
		du.goster = Button.builder(Component.literal(Sifreler.gosterYazi()), b -> Sifreler.gosterDegistir()).bounds(0, 0, 54, 20).build();
		Uyum.ekranParcalari(d).add(du.goster);
		if (du.kayit) {
			du.guclu = Button.builder(Component.literal(Dil.t("Güçlü şifre")), b -> {
				String p = Sifreler.gucluSifre();
				du.uretilen = p;
				for (EditBox k : du.kutular) k.setValue(p);
			}).bounds(0, 0, 84, 20).build();
			Uyum.ekranParcalari(d).add(du.guclu);
		} else {
			du.guclu = null;
		}
		yerlestir(d, du);
		ScreenEvents.afterTick(d).register(e -> tik(mc, d));
	}

	/** Düğmeler ilk şifre kutusunun sağında (pencere kaydırılınca kutuyla birlikte) */
	private static void yerlestir(Screen d, Durum du) {
		if (du.kutular.isEmpty()) return;
		EditBox k = du.kutular.get(0);
		int x = k.getX() + k.getWidth() + 4;
		boolean sigmaz = x + 54 > d.width;
		du.goster.setX(sigmaz ? d.width - 58 : x);
		du.goster.setY(k.getY());
		du.goster.setMessage(Component.literal(Sifreler.gosterYazi()));
		du.goster.visible = k.visible;
		if (du.guclu != null) {
			// İki kutuluysa ikinci kutunun yanında; tek kutuda Göster'in yanında, sığmazsa altında
			EditBox ikinci = du.kutular.size() >= 2 ? du.kutular.get(1) : null;
			if (ikinci != null) {
				du.guclu.setX(Math.min(ikinci.getX() + ikinci.getWidth() + 4, d.width - 88));
				du.guclu.setY(ikinci.getY());
				du.guclu.visible = ikinci.visible;
			} else {
				boolean yanina = du.goster.getX() + 58 + 84 <= d.width;
				du.guclu.setX(yanina ? du.goster.getX() + 58 : du.goster.getX() + 54 - 84);
				du.guclu.setY(yanina ? k.getY() : k.getY() + 22);
				du.guclu.visible = k.visible;
			}
		}
	}

	private static void tik(Minecraft mc, DialogScreen<?> d) {
		Durum du = DURUMLAR.get(d);
		if (du == null || du.kutular.isEmpty()) return;
		yerlestir(d, du);
		// Kayıtlı şifre: giriş penceresinde (tek şifre kutusu) doldur ve "Giriş"e bas
		if (du.dolduruldu || du.kayit || du.degistir || du.kutular.size() != 1) return;
		EditBox kutu = du.kutular.get(0);
		if (!kutu.getValue().isEmpty() || !Sifreler.otomatikDenenebilir()) return;
		String sifre = Sifreler.otomatikSifre();
		Button b = girisDugmesi(d, du);
		du.dolduruldu = true;
		kutu.setValue(sifre);
		if (b == null) return; // hangi düğme olduğu belli değil: sadece doldur, oyuncu basar
		Sifreler.otomatikGonderildi();
		b.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
	}

	private static boolean vazgecYazisi(String t) {
		return t.contains("iptal") || t.contains("kapat") || t.contains("cancel") || t.contains("close") || t.contains("cik")
				|| t.contains("geri") || t.contains("back") || t.contains("vazgec") || t.contains("disconnect") || t.contains("baglanti")
				|| t.contains("ayril") || t.contains("leave") || t.contains("quit") || t.contains("unuttum") || t.contains("forgot");
	}

	private static boolean onayYazisi(String t) {
		return t.contains("giris") || t.contains("login") || t.contains("gir") || t.contains("onayla") || t.contains("tamam")
				|| t.contains("devam") || t.trim().equals("ok") || t.contains("confirm") || t.contains("submit") || t.contains("gonder");
	}

	/** Pencerenin "Giriş" düğmesi: vazgeç düğmeleri dışında tek düğme ya da adı giriş/onay olan tek düğme */
	private static Button girisDugmesi(Screen d, Durum du) {
		List<Button> adaylar = new ArrayList<>();
		for (GuiEventListener g : parcalar(d)) {
			if (!(g instanceof Button b) || g instanceof ImageButton || b == du.goster || b == du.guclu || !b.visible || !b.active) continue;
			if (vazgecYazisi(Sifreler.sade(b.getMessage().getString()))) continue;
			adaylar.add(b);
		}
		if (adaylar.size() == 1) return adaylar.get(0);
		Button bulunan = null;
		for (Button b : adaylar) {
			if (onayYazisi(Sifreler.sade(b.getMessage().getString()))) {
				if (bulunan != null) return null;
				bulunan = b;
			}
		}
		return bulunan;
	}

	/** Penceredeki bir eylem düğmesine basıldı (GirisPenceresiMixin): yazılan şifreyi Sifreler'e ver */
	public static void gonderiliyor(DialogScreen<?> d) {
		Durum du = DURUMLAR.get(d);
		if (du == null || du.kutular.isEmpty()) return;
		String sifre = null;
		if (du.degistir) {
			// Yeni şifre: etiketinde "yeni/new" olan, yoksa sonuncusu
			for (EditBox k : du.kutular) {
				String e = etiket(k);
				if (e.contains("yeni") || e.contains("new")) sifre = k.getValue();
			}
			if (sifre == null) sifre = du.kutular.get(du.kutular.size() - 1).getValue();
		} else if (du.kayit && du.kutular.size() == 2) {
			String a = du.kutular.get(0).getValue(), b = du.kutular.get(1).getValue();
			if (a.equals(b)) sifre = a; // farklıysa sunucu zaten reddeder
		} else {
			for (EditBox k : du.kutular) {
				if (!k.getValue().isEmpty()) {
					sifre = k.getValue();
					break;
				}
			}
		}
		if (sifre == null || sifre.isEmpty()) return;
		Sifreler.pencereGonderildi(sifre, sifre.equals(du.uretilen));
	}

	/** Sadece geliştirici denemesi (OYUN-TESTI): JSON'dan diyalog aç, sunucu göndermiş gibi */
	public static void testAc(String json) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		var ops = RegistryOps.create(JsonOps.INSTANCE, mc.level.registryAccess());
		Dialog dialog = Dialog.DIRECT_CODEC.parse(ops, JsonParser.parseString(json)).getOrThrow();
		mc.player.connection.showDialog(Holder.direct(dialog), null);
	}
}
