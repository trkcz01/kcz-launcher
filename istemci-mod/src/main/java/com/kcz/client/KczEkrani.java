package com.kcz.client;

import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Uyum;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.kcz.client.surum.Ciz;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * KCZ Client menüsü (ESC ekranındaki "KCZ Menü" düğmesi). Renkleri launcher'da seçili temadan gelir.
 * Solda sekmeler (Ekran, Zoom, Performans, Eklentiler), sağda o sekmenin ayarları.
 * Her satırın altında oyunun kendi düğmesi var: tıklama ve klavye (Tab/Enter) onunla çalışır,
 * görünüşü ise bizim çizdiğimiz panel.
 */
public class KczEkrani extends KczEkranTabani {
	private final Screen onceki;

	/** Bir ayar satırı: anahtar (acik != null), seçim (deger != null) ya da düğme (ikisi de null). detay: ⋮ */
	private record Satir(String ad, String aciklama, BooleanSupplier acik, Supplier<String> deger, Runnable tik, Runnable detay) {
	}

	private static final String[] SEKMELER = { Dil.t("Ekran"), Dil.t("Eşya"), Dil.t("Esc menüsü"), Dil.t("Hareket"), Dil.t("Zoom"), Dil.t("Performans"), Dil.t("Eklentiler"), Dil.t("Arkadaşlar"), Dil.t("Petler") };
	private static final String[] SEKME_ACIKLAMA = {
			Dil.t("Göstergeler · hemen uygulanır"),
			Dil.t("Eşya göstergeleri · HUD'u düzenle ile taşı"),
			Dil.t("Esc'ye basınca karakterin görünür · ikisi de kapalıysa normal menü"),
			Dil.t("Koşma, eğilme ve komut çarkı"),
			Dil.t("C basılı tut · tekerlekle yaklaş / uzaklaş"),
			Dil.t("Hemen uygulanır · ⋮ ile ayrıntılar"),
			Dil.t("Oyunu kapatıp açınca uygulanır"),
			Dil.t("Mesaj at · sunucuna çağır · yanına katıl"),
			Dil.t("Petin, konuşması ve sesleri · hemen uygulanır") };
	private static final int EKLENTI_SEKMESI = 6, ARKADAS_SEKMESI = 7, ESC_SEKMESI = 2, PET_SEKMESI = 8;
	/** Kenar çubuğundaki sıra (Arkadaşlar en üstte, Petler Hareket'in altında) */
	private static final int[] SEKME_SIRA = { 1, 2, 3, 4, 6, 7, 8, 0, 5 };
	private static final String[] PET_KONUS = { "sesli", "yazi", "kapali" };
	private static final String[] PET_KONUS_AD = { Dil.t("Sesli"), Dil.t("Sadece yazı"), Dil.t("Kapalı") };
	private static final String[] PET_SINIR = { "4", "8", "12", "24" };
	private static final String[] PET_SINIR_AD = { "4", "8", "12", Dil.t("Hepsi") };
	private static int sekme = 0;

	private static final float[] BASLANGIC = { 1.5f, 2f, 3f, 4f, 6f, 8f };
	private static final String[] PETLER = { "herkes", "ben", "kapali" };
	private static final String[] PETLER_AD = { Dil.t("Herkesin"), Dil.t("Sadece benim"), Dil.t("Kapalı") };
	private static final String[] AKILLI_FPS = { "kapali", "hz", "pil" };
	private static final String[] AKILLI_FPS_AD = { Dil.t("Kapalı"), Dil.t("Ekran Hz"), Dil.t("Pil") };
	private static final String[] OYUN_ACILINCA = { "acik", "kucult", "kapat" };
	private static final String[] OYUN_ACILINCA_AD = { Dil.t("Açık kalsın"), Dil.t("Küçülsün"), Dil.t("Kapansın") };
	private static final float[] EN_FAZLA = { 4f, 8f, 16f, 32f, 64f, 128f };
	private static final int SATIR_H = 20, ARA_H = 3, PAD = 10, SEKME_W = 112, DETAY_W = 20, BASLIK_H = 40;

	private final List<Satir> satirlar = new ArrayList<>();
	/** Arkadaşlar sekmesinde her satırın ne olduğu (Arkadas, Davet ya da null) */
	private final List<Object> arkTur = new ArrayList<>();
	private final List<Button> dugmeler = new ArrayList<>();
	private final List<Button> sekmeDugmeleri = new ArrayList<>();

	// Yerleşim
	private int pw, ph, px, py, icX, icW, y0;

	/** Belirli bir sekmeyle aç (ör. Esc ekranındaki Arkadaşlar düğmesi) */
	public static KczEkrani sekmeyle(Screen onceki, boolean arkadaslar) {
		if (arkadaslar) sekme = ARKADAS_SEKMESI;
		else if (sekme == ARKADAS_SEKMESI) sekme = 0;
		return new KczEkrani(onceki);
	}

	public KczEkrani(Screen onceki) {
		super(Component.literal("KCZ Client"));
		this.onceki = onceki;
	}

	private void satirlariKur() {
		satirlar.clear();
		arkTur.clear();
		Ayar a = Ayar.get();
		switch (sekme) {
			case 0 -> {
				satirlar.add(anahtar("FPS", Dil.t("Saniyedeki kare"), () -> a.fps, () -> a.fps = !a.fps));
				satirlar.add(anahtar(Dil.t("Ping"), Dil.t("Sunucuya gecikme"), () -> a.ping, () -> a.ping = !a.ping));
				satirlar.add(anahtar(Dil.t("Tuş göstergesi"), Dil.t("WASD, fare, zıplama"), () -> a.tuslar, () -> a.tuslar = !a.tuslar));
				satirlar.add(anahtar("CPS", a.tuslar ? Dil.t("Fare tuşlarının içinde") : Dil.t("Saniyedeki tıklama"), () -> a.cps, () -> a.cps = !a.cps));
				satirlar.add(anahtar(Dil.t("Koordinat ve yön"), Dil.t("XYZ ve baktığın yön"), () -> a.koordinat, () -> {
					a.koordinat = !a.koordinat;
					a.yon = null; // yön yine koordinatla birlikte (HUD'u düzenle'den ayrı gizlenebilir)
				}));
				satirlar.add(anahtar(Dil.t("Zırh"), Dil.t("Parçaların dayanıklılığı"), () -> a.zirh, () -> a.zirh = !a.zirh));
				satirlar.add(anahtar(Dil.t("İksirler"), Dil.t("Etkiler ve kalan süre"), () -> a.iksir, () -> a.iksir = !a.iksir));
				// Sadece bu oyuncunun ekranı: kapatınca kendi Tab listende K simgeleri görünmez, başkaları etkilenmez
				satirlar.add(anahtar(Dil.t("Tab'da KÇZ simgesi"), Dil.t("Sadece sende gizlenir"), () -> a.tabSimge, () -> a.tabSimge = !a.tabSimge));
				satirlar.add(new Satir(Dil.t("HUD'u düzenle"), Dil.t("sürükle · tekerlek: boyut · sağ tık"), null, null,
						() -> Uyum.ekranAc(new HudDuzenleEkrani(this)), null));
			}
			case 1 -> {
				satirlar.add(anahtar(Dil.t("Eldeki eşya"), Dil.t("Kalan dayanıklılık"), () -> a.eldeki, () -> a.eldeki = !a.eldeki));
				satirlar.add(anahtar(Dil.t("Ok sayısı"), Dil.t("Envanterdeki oklar"), () -> a.okSayisi, () -> a.okSayisi = !a.okSayisi));
				satirlar.add(anahtar(Dil.t("Totem sayısı"), Dil.t("Ölümsüzlük totemleri"), () -> a.totem, () -> a.totem = !a.totem));
				satirlar.add(anahtar(Dil.t("Hız"), Dil.t("Saniyede kaç blok"), () -> a.hiz, () -> a.hiz = !a.hiz));
				satirlar.add(anahtar(Dil.t("Gerçek saat"), Dil.t("Bilgisayarın saati"), () -> a.saat, () -> a.saat = !a.saat));
				satirlar.add(new Satir(Dil.t("HUD'u düzenle"), Dil.t("sürükle · tekerlek: boyut · sağ tık"), null, null,
						() -> Uyum.ekranAc(new HudDuzenleEkrani(this)), null));
			}
			case ESC_SEKMESI -> {
				// Esc kamerası: en fazla biri açık; ikisi de kapalıysa normal Esc menüsü
				satirlar.add(anahtar(Dil.t("Kuş bakışı"), Dil.t("Önden, 10 blok yukarıdan"),
						() -> "kus".equals(EscKamera.stil()), () -> a.escKamera = "kus".equals(EscKamera.stil()) ? "kapali" : "kus"));
				satirlar.add(anahtar(Dil.t("F5 kamera"), Dil.t("Arkandan, 5 blok"),
						() -> "f5".equals(EscKamera.stil()), () -> a.escKamera = "f5".equals(EscKamera.stil()) ? "kapali" : "f5"));
				satirlar.add(anahtar(Dil.t("KCZ Esc paneli"), Dil.t("Kapalıysa oyunun kendi menüsü"), () -> a.escTasarim, () -> a.escTasarim = !a.escTasarim));
				satirlar.add(anahtar(Dil.t("Yeni yazı tipi"), Dil.t("Exo 2 ve Montserrat"), () -> a.yaziTipi, () -> a.yaziTipi = !a.yaziTipi));
			}
			case 3 -> {
				satirlar.add(anahtar(Dil.t("Koşmayı açık tut"), Dil.t("Ctrl'e basmadan koş"), () -> a.surekliKos, () -> a.surekliKos = !a.surekliKos));
				satirlar.add(anahtar(Dil.t("Eğilmeyi açık tut"), Dil.t("Shift'e bir kere bas"), () -> a.egilmeTut, () -> a.egilmeTut = !a.egilmeTut));
				satirlar.add(new Satir(Dil.t("Komut çarkı"), Dil.t("{tus} basılı tut · ⋮ ile komutları düzenle").replace("{tus}", KczClient.FOTO.getTranslatedKeyMessage().getString()),
						() -> a.komutCarki, null, () -> a.komutCarki = !a.komutCarki,
						() -> Uyum.ekranAc(new CarkDuzenleEkrani(this, 0))));
				satirlar.add(new Satir(Dil.t("Kıyafetler"), Dil.t("Şapka, maske, zırh, kanat, pelerin"), null, () -> ad(PETLER, PETLER_AD, a.kiyafetler),
						() -> a.kiyafetler = secimAdim(PETLER, a.kiyafetler), null));
				// Çark tuşu: tıkla, sonra klavyede bir tuşa ya da farenin orta / yan tuşlarına bas
				satirlar.add(new Satir(Dil.t("Çark tuşu"), null, null,
						() -> tusBekleniyor ? Dil.t("[ Bir tuşa bas · Esc: vazgeç ]") : "[ " + KczClient.FOTO.getTranslatedKeyMessage().getString() + " ]",
						() -> tusBekleniyor = true, null));
			}
			case 4 -> {
				satirlar.add(anahtar(Dil.t("Yakınlaştırma"), Dil.t("C tuşu, tekerlekle ayarla"), () -> a.zoom, () -> a.zoom = !a.zoom));
				satirlar.add(new Satir(Dil.t("İlk zoom"), null, null, () -> kat(a.zoomBaslangic), () -> a.zoomBaslangic = adim(BASLANGIC, a.zoomBaslangic), null));
				satirlar.add(new Satir(Dil.t("En fazla zoom"), null, null, () -> kat(a.zoomKat), () -> a.zoomKat = adim(EN_FAZLA, a.zoomKat), null));
			}
			case 5 -> {
				satirlar.add(new Satir(Dil.t("Düşük sistem"), Dil.t("zayıf bilgisayar"), () -> a.dusukSistem, null, () -> {
					a.dusukSistem = !a.dusukSistem;
					if (a.dusukSistem) a.gucluSistem = false;
				}, () -> Uyum.ekranAc(new SistemEkrani(this, true))));
				satirlar.add(new Satir(Dil.t("Güçlü sistem"), Dil.t("görüntü kalitesi"), () -> a.gucluSistem, null, () -> {
					a.gucluSistem = !a.gucluSistem;
					if (a.gucluSistem) a.dusukSistem = false;
				}, () -> Uyum.ekranAc(new SistemEkrani(this, false))));
				var op = this.minecraft.options;
				satirlar.add(new Satir(Dil.t("Görüş mesafesi"), null, null, () -> op.renderDistance().get() + Dil.t(" chunk"), () -> {
					op.renderDistance().set((int) adim(new float[] { 4, 6, 8, 10, 12, 16, 20, 24, 28, 32 }, op.renderDistance().get()));
					op.save();
				}, null));
				satirlar.add(new Satir(Dil.t("Akıllı FPS"), null, null, () -> ad(AKILLI_FPS, AKILLI_FPS_AD, a.akilliFps),
						() -> a.akilliFps = secimAdim(AKILLI_FPS, a.akilliFps), null));
				satirlar.add(new Satir(Dil.t("FPS testi"), Dil.t("30 sn kendini ölçer, öneri verir"), null, FpsTesti::durum, FpsTesti::baslat, null));
				// İki küçük anahtar yan yana
				satirlar.add(anahtar(Dil.t("Arka planda FPS düşür"), Dil.t("Alt-Tab'da bilgisayarı yormaz"), () -> a.arkaplanFps, () -> a.arkaplanFps = !a.arkaplanFps));
				if (Kenarliksiz.destekleniyor())
					satirlar.add(anahtar(Dil.t("Kenarlıksız tam ekran"), Dil.t("Alt-Tab'da kararma olmaz"), () -> a.kenarliksiz, () -> a.kenarliksiz = !a.kenarliksiz));
			}
			case ARKADAS_SEKMESI -> arkadasSatirlari();
			case PET_SEKMESI -> {
				satirlar.add(new Satir(Dil.t("Petler"), Dil.t("KCZ kullananların peti"), null, () -> ad(PETLER, PETLER_AD, a.petler),
						() -> a.petler = secimAdim(PETLER, a.petler), null));
				satirlar.add(new Satir(Dil.t("Pet konuşması"), Dil.t("AFK kalınca, yanına biri gelince… düşük sistemde de"), null,
						() -> ad(PET_KONUS, PET_KONUS_AD, a.petKonus), () -> a.petKonus = secimAdim(PET_KONUS, a.petKonus), null));
				satirlar.add(new Satir(Dil.t("Pet sınırı"), Dil.t("Kalabalıkta en yakındakiler · düşük sistemde en çok 4"), null,
						() -> ad(PET_SINIR, PET_SINIR_AD, String.valueOf(a.petSiniri)),
						() -> a.petSiniri = Integer.parseInt(secimAdim(PET_SINIR, String.valueOf(a.petSiniri))), null));
				satirlar.add(anahtar(Dil.t("Hayvan sesleri"), Dil.t("Miyav, hav, cik cik"), () -> a.petSes, () -> a.petSes = !a.petSes));
			}
			default -> {
				// KCZ sesli sohbet hemen açılır/kapanır; ⋮ ses ayarları ekranı (mikrofon, tuş, kişi başı ses)
				String konus = KczClient.KONUS.getTranslatedKeyMessage().getString(), menu = KczClient.SES_MENU.getTranslatedKeyMessage().getString();
				satirlar.add(new Satir(Dil.t("KCZ sesli sohbet"), Dil.t("{k}: konuş · {m}: ses ayarları").replace("{k}", konus).replace("{m}", menu),
						() -> a.yakinSes, null, () -> a.yakinSes = !a.yakinSes, () -> Uyum.ekranAc(new SesEkrani(this))));
				satirlar.add(anahtar(Dil.t("KCZ Optimizasyon"), Dil.t("Daha fazla FPS"), () -> a.optimizasyon, () -> a.optimizasyon = !a.optimizasyon));
				satirlar.add(anahtar(Dil.t("Simple Voice Chat"), Dil.t("Sunucuda da kurulu olmalı"), () -> a.sesliSohbet, () -> a.sesliSohbet = !a.sesliSohbet));
				satirlar.add(anahtar(Dil.t("Uzak görüş"), Dil.t("Sunucu sınırından uzağı göster"), () -> a.uzakGorus, () -> a.uzakGorus = !a.uzakGorus));
				satirlar.add(anahtar(Dil.t("Oyun kaydı"), Dil.t("3D tekrar: kaydet (F7), ikinci kişi gibi izle"), () -> a.kayit, () -> a.kayit = !a.kayit));
				// Launcher oyun açıkken: açık kalsın (galeri, arkadaşlar), küçülsün ya da kapansın (en çok FPS)
				satirlar.add(new Satir(Dil.t("Oyun açılınca launcher"), null, null, () -> ad(OYUN_ACILINCA, OYUN_ACILINCA_AD, a.oyunAcilinca), () -> {
					a.oyunAcilinca = secimAdim(OYUN_ACILINCA, a.oyunAcilinca);
					com.google.gson.JsonObject o = new com.google.gson.JsonObject();
					o.addProperty("tur", "oyun_acilinca");
					o.addProperty("deger", a.oyunAcilinca);
					Arkadaslar.istekBirak(this.minecraft, o);
				}, null));
				satirlar.add(anahtar(Dil.t("Otomatik RAM"), a.ramGb > 0 ? Dil.t("Bilgisayarına göre · şu an {n} GB").replace("{n}", "" + a.ramGb) : Dil.t("Bilgisayarına göre seçilir"),
						() -> a.otomatikRam, () -> a.otomatikRam = !a.otomatikRam));
				satirlar.add(anahtar(Dil.t("Hızlı dünya yükleme"), Dil.t("Chunk ve bağlantı · deneysel"), () -> a.hizliDunya, () -> a.hizliDunya = !a.hizliDunya));
			}
		}
	}

	/** Arkadaşlar sekmesi: önce gelen davetler (Katıl), sonra arkadaşlar (Davet et). En fazla 7 satır. */
	private void arkadasSatirlari() {
		var mc = this.minecraft;
		if (!Arkadaslar.bagli()) {
			satirlar.add(new Satir(Dil.t("Launcher bağlı değil"), Dil.t("KCZ Launcher açık olmalı"), null, null, () -> {
			}, null));
			arkTur.add(null);
			return;
		}
		int kalan = 6;
		var davetler = Arkadaslar.davetler();
		for (int i = davetler.size() - 1; i >= 0 && kalan > 0; i--, kalan--) {
			var d = davetler.get(i);
			satirlar.add(new Satir(d.ad(), d.sunucu(), null, null, () -> Arkadaslar.katil(mc, d.sunucu()), null));
			arkTur.add(d);
		}
		var liste = Arkadaslar.liste();
		if (liste.isEmpty() && kalan > 0) {
			satirlar.add(new Satir(Dil.t("Henüz arkadaşın yok"), Dil.t("Launcher > Arkadaşlar'dan ID ile ekle"), null, null, () -> {
			}, null));
			arkTur.add(null);
			return;
		}
		String burasi = Arkadaslar.sunucu(mc);
		for (int i = 0; i < liste.size() && kalan > 0; i++, kalan--) {
			var a = liste.get(i);
			String durum = a.oyunda() ? (a.sunucu() != null && !a.sunucu().isEmpty()
					? (a.sunucu().equalsIgnoreCase(burasi) ? Dil.t("Seninle aynı sunucuda") : Dil.t("Oyunda · ") + a.sunucu()) : Dil.t("Oyunda"))
					: a.cevrimici() ? Dil.t("Launcher açık") : Arkadaslar.cevrimdisiYazi(a);
			satirlar.add(new Satir(a.ad(), durum, null, null, () -> Uyum.ekranAc(new SohbetEkrani(this, a)), null));
			arkTur.add(a);
		}
	}

	private int arkadasImza = 0;

	@Override
	public void tick() {
		super.tick();
		// Arkadaşlar sekmesi açıkken liste değişince yenile
		if (sekme == ARKADAS_SEKMESI) {
			int imza = java.util.Objects.hash(Arkadaslar.bagli(), Arkadaslar.liste(), Arkadaslar.davetler());
			if (imza != arkadasImza) {
				arkadasImza = imza;
				this.rebuildWidgets();
			}
		}
	}

	private static Satir anahtar(String ad, String aciklama, BooleanSupplier acik, Runnable tik) {
		return new Satir(ad, aciklama, acik, null, tik, null);
	}

	/** Son tıklamanın yatay konumu: değerin solundaki ‹ azaltır, sağındaki › artırır */
	private double sonTikX = Double.MAX_VALUE;
	/** "Çark tuşu" satırına tıklandı: sıradaki tuş ya da fare tuşu çarkın tuşu olur */
	private boolean tusBekleniyor = false;

	/** Komut çarkı (ve F2 sonrası fotoğraf gönderme) tuşunu değiştir; oyunun Kontroller ayarına da kaydedilir */
	private void tusAta(com.mojang.blaze3d.platform.InputConstants.Key tus) {
		tusBekleniyor = false;
		if (tus != null) {
			KczClient.FOTO.setKey(tus);
			net.minecraft.client.KeyMapping.resetMapping();
			this.minecraft.options.save();
		}
		this.rebuildWidgets();
	}

	@Override
	protected boolean tikla(Fare e, boolean cift) {
		if (tusBekleniyor) {
			int b = e.button();
			// Sol ve sağ tık olmaz (saldırma / koyma bozulur): vazgeçer. Orta tuş ve yan tuşlar (4, 5, ...) olur.
			if (b == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT || b == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) tusAta(null);
			else tusAta(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(b));
			return true;
		}
		sonTikX = e.x();
		return super.tikla(e, cift);
	}

	@Override
	protected boolean tusBas(Tus olay) {
		if (tusBekleniyor) {
			tusAta(olay.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE ? null : olay.girdi());
			return true;
		}
		sonTikX = Double.MAX_VALUE; // klavyede Enter: artır
		if (olay.eslesir(KczClient.MENU)) {
			onClose();
			return true;
		}
		return super.tusBas(olay);
	}

	/** Seçim satırında: tıklama değerin ortasından soldaysa bir önceki, sağdaysa bir sonraki değer (uçlarda durur) */
	private float adim(float[] liste, float simdi) {
		boolean geri = sonTikX < icX + icW - 12 - this.font.width("‹ " + kat(simdi) + " ›") / 2.0;
		if (geri) {
			// Şu andakinden küçük en büyük değer (yoksa en küçükte kalır)
			for (int i = liste.length - 1; i >= 0; i--) {
				if (liste[i] < simdi - 0.01f) return liste[i];
			}
			return liste[0];
		}
		// Şu andakinden büyük en küçük değer (yoksa en büyükte kalır)
		for (float f : liste) {
			if (f > simdi + 0.01f) return f;
		}
		return liste[liste.length - 1];
	}


	/** Her satırın ekrandaki kutusu {x, y, w, h}: anahtarlar iki sütun kart, diğerleri tam genişlik */
	private final List<int[]> kutular = new ArrayList<>();
	private static final int KART_H = 30, TAM_H = 24, BOSLUK = 6;

	private void yerlesim() {
		pw = Math.min(520, this.width - 16);
		ph = Math.min(this.height - 12, 300);
		px = (this.width - pw) / 2;
		py = Math.max(6, (this.height - ph) / 2);
		icX = px + SEKME_W + PAD;
		icW = pw - SEKME_W - PAD * 2;
		y0 = py + BASLIK_H + 36;
		kutular.clear();
		int y = y0, sutun = 0;
		int kw = (icW - BOSLUK) / 2;
		for (Satir s : satirlar) {
			boolean kart = s.acik() != null && s.detay() == null;
			if (kart) {
				kutular.add(new int[] { icX + sutun * (kw + BOSLUK), y, kw, KART_H });
				sutun++;
				if (sutun == 2) {
					sutun = 0;
					y += KART_H + BOSLUK;
				}
			} else {
				if (sutun != 0) {
					sutun = 0;
					y += KART_H + BOSLUK;
				}
				int h = s.detay() != null || sekme == ARKADAS_SEKMESI ? KART_H : TAM_H;
				kutular.add(new int[] { icX, y, icW, h });
				y += h + BOSLUK;
			}
		}
	}

	@Override
	protected void init() {
		satirlariKur();
		yerlesim();
		dugmeler.clear();
		sekmeDugmeleri.clear();
		// Sekmeler
		for (int i = 0; i < SEKMELER.length; i++) {
			final int s = i;
			Button b = Button.builder(Component.empty(), btn -> {
				sekme = s;
				this.rebuildWidgets();
			}).bounds(px + 6, sekmeY(i), SEKME_W - 12, SATIR_H).build();
			sekmeDugmeleri.add(this.addRenderableWidget(b));
		}
		// Satırlar (her kartın altında oyunun kendi düğmesi: tıklama ve Tab/Enter onunla çalışır)
		for (int i = 0; i < satirlar.size(); i++) {
			Satir s = satirlar.get(i);
			int[] k = kutular.get(i);
			int genis = s.detay() != null ? k[2] - DETAY_W - 3 : k[2];
			Button b = Button.builder(Component.empty(), btn -> {
				s.tik().run();
				Ayar.kaydet();
				// CPS kartının açıklaması tuş göstergesine bağlı; Esc kameralarından biri açılınca öteki kapanır
				if (sekme == 0 || sekme == ESC_SEKMESI) this.rebuildWidgets();
			}).bounds(k[0], k[1], genis, k[3]).build();
			dugmeler.add(this.addRenderableWidget(b));
			if (s.detay() != null) {
				this.addRenderableWidget(Button.builder(Component.empty(), btn -> {
					Ayar.kaydet();
					s.detay().run();
				}).bounds(k[0] + k[2] - DETAY_W, k[1], DETAY_W, k[3]).build());
			}
		}
	}

	@Override
	public void onClose() {
		Ayar.kaydet();
		Uyum.ekranAc(this.onceki);
	}



	/** Küçük (yarı boy) yazı */
	/** Yazı genişliğe sığmazsa sonunu "..." ile kısaltır */
	private String sigdir(String m, int maks) {
		if (this.font.width(m) <= maks) return m;
		while (m.length() > 1 && this.font.width(m + "...") > maks) m = m.substring(0, m.length() - 1);
		return m.stripTrailing() + "...";
	}

	private void kucukYazi(Ciz g, String m, float x, float y, int renk) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(this.font, m, 0, 0, renk, false);
		g.pose().popMatrix();
	}

	/** Başlıktaki tema maskotu (menü kapanıp açılınca da hangi tarafta olduğunu hatırlar) */
	private static Maskot maskot;
	/** Anahtarların kayma animasyonu: satır adı -> 0 (kapalı) .. 1 (açık) */
	private final java.util.Map<String, Float> anim = new java.util.HashMap<>();
	private long sonKare = 0;
	private final long acilis = System.currentTimeMillis();

	/** Sekme simgeleri (8 piksel genişlik, 'o' dolu): SEKMELER ile aynı sırada */
	private static final String[][] IKON = {
			{ "oooooooo", "o......o", "o......o", "o......o", "oooooooo", "...oo...", "..oooo.." },
			{ "......oo", ".....ooo", "....ooo.", "o..ooo..", ".oooo...", "..oo....", ".o.oo...", "o......." },
			{ ".oo.....", "oooooooo", "o..oo..o", "o.o..o.o", "o..oo..o", "oooooooo" },
			{ "..ooo...", "..ooo...", "..ooo...", "..oooo..", "..ooooo.", "oooooooo", "oooooooo" },
			{ ".oooo...", "o....o..", "o....o..", "o....o..", ".oooo...", ".....oo.", "......oo" },
			{ "....ooo.", "...ooo..", "..ooo...", ".oooooo.", "...ooo..", "..ooo...", ".ooo....", "oo......" },
			{ "ooo.ooo.", "ooo.ooo.", "ooo.ooo.", "........", "ooo.ooo.", "ooo.ooo.", "ooo.ooo." },
			{ ".oo..oo.", ".oo..oo.", "........", "oooooooo", "oooooooo", "oooooooo" },
			{ ".o....o.", "oo.oo.oo", "........", "..oooo..", ".oooooo.", ".oooooo.", "..o..o.." } };

	private static void ikon(Ciz g, String[] s, int x, int y, int renk) {
		for (int j = 0; j < s.length; j++) {
			for (int i = 0; i < s[j].length(); i++) {
				if (s[j].charAt(i) == 'o') g.fill(x + i, y + j, x + i + 1, y + j + 1, renk);
			}
		}
	}

	/** İki rengi karıştırır (t: 0 = a, 1 = b) */
	private static int karistir(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int aa = a >>> 24, ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
		int ba = b >>> 24, br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
		return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
	}

	/** Rengin saydamlığını ayarlar (0..1) */
	private static int alfa(int renk, float a) {
		return ((int) (255 * Math.max(0, Math.min(1, a))) & 0xFF) << 24 | (renk & 0xFFFFFF);
	}

	private static String temaAdi(String t) {
		return switch (t == null ? "" : t) {
			case "siyah" -> Dil.t("Siyah tema");
			case "performans" -> Dil.t("Performans teması");
			case "sade" -> Dil.t("Sade tema");
			case "cam", "dunya" -> Dil.t("Cam teması");
			case "sinema", "nether" -> Dil.t("Sinema teması");
			case "gece", "end" -> Dil.t("Gece teması");
			default -> Dil.t("Gri tema");
		};
	}

	private static float sabitRastgele(int i, double tohum) {
		double v = Math.sin(i * 12.9898 + tohum * 78.233) * 43758.5453;
		return (float) (v - Math.floor(v));
	}

	/** Maskotun durduğu küçük blok şeridi (launcher'daki gibi): Gece End taşı, Sinema netherrack, Cam çimen, Gri taş. Yüksekliğini döndürür. */
	private int seritCiz(Ciz g, String tema, int x0, int x1, int zeminY) {
		tema = yeniTema(tema);
		int[] p = switch (tema) {
			case "gece" -> new int[] { 0xE8E4A9, 0xCFCA8E, 0xA8A36F, 0x8F8A5C };
			case "sinema" -> new int[] { 0xB91C1C, 0x7F1D1D, 0x5B1414, 0x3F0D0D };
			case "cam" -> new int[] { 0x5FBF4A, 0x3E8E35, 0x8B5A2B, 0x6B4423 };
			case "gri" -> new int[] { 0x8A8A92, 0x6B6B73, 0x5A5A62, 0x46464D };
			default -> null;
		};
		if (p == null || x1 - x0 < 20) return 0;
		int h = 4;
		for (int x = x0; x < x1; x++) {
			float kenar = Math.min(1, Math.min(x - x0, x1 - 1 - x) / 8f);
			for (int r = 0; r < h; r++) {
				float z = sabitRastgele(x * 4 + r, 5);
				int renk = r == 0 ? (tema.equals("cam") && z < 0.18f ? p[1] : p[0])
						: r == 1 ? (z < 0.15f ? p[2] : p[1]) : (z < 0.22f ? p[3] : p[2]);
				if (tema.equals("gri") && r > 0 && (x + (r == 1 ? 0 : 3)) % 6 == 0) renk = p[3];
				g.fill(x, zeminY - h + r, x + 1, zeminY - h + r + 1, alfa(renk, kenar));
			}
		}
		g.fill(x0 + 4, zeminY, x1 - 4, zeminY + 1, alfa(0, 0.25f));
		return h;
	}

	/** Eski launcher sürümünden kalan tema adını yenisine çevirir (End → Gece, Nether → Sinema, Dünya → Cam) */
	private static String yeniTema(String t) {
		return switch (t == null ? "" : t) {
			case "end" -> "gece";
			case "nether" -> "sinema";
			case "dunya" -> "cam";
			default -> t == null ? "" : t;
		};
	}

	/** Temaya göre panelin zemininde hafif süs: Gece yıldızları, Sinema korları, Cam bulutları */
	private void temaSusu(Ciz g, String tema, long simdi) {
		if (tema == null) return;
		switch (yeniTema(tema)) {
			case "gece" -> {
				for (int i = 0; i < 22; i++) {
					int x = px + 4 + (int) (sabitRastgele(i, 1) * (pw - 8));
					int y = py + 3 + (int) (sabitRastgele(i, 2) * (ph - 6));
					float p = (float) (0.5 + 0.5 * Math.sin(simdi / (900.0 + i * 140) + i));
					g.fill(x, y, x + 1, y + 1, alfa(i % 3 == 0 ? 0xD8B4FE : 0xF5E9FF, 0.12f + 0.55f * p));
				}
			}
			case "sinema" -> {
				for (int i = 0; i < 12; i++) {
					long sure = 7000 + i * 530L;
					float k = ((simdi + i * 1730L) % sure) / (float) sure;
					int x = px + 4 + (int) (sabitRastgele(i, 3) * (pw - 8)) + (int) (Math.sin(k * 6 + i) * 3);
					int y = py + ph - 4 - (int) (k * (ph - 8));
					float a = k < 0.15f ? k / 0.15f : 1 - (k - 0.15f) / 0.85f;
					g.fill(x, y, x + 1, y + 1, alfa(i % 2 == 0 ? 0xFB923C : 0xFDBA74, 0.6f * a));
				}
			}
			case "cam" -> {
				g.enableScissor(px + 1, py + 1, px + pw - 1, py + BASLIK_H);
				for (int i = 0; i < 3; i++) {
					long sure = 60000 + i * 23000L;
					float k = ((simdi + i * 21000L) % sure) / (float) sure;
					int b = 5 - i;
					int x = px - b * 6 + (int) (k * (pw + b * 12)), y = py + 6 + i * 10;
					int renk = alfa(0xFFFFFF, 0.09f);
					g.fill(x + b, y, x + b * 3, y + b / 2 + 1, renk);
					g.fill(x, y + b / 2 + 1, x + b * 5, y + b + 2, renk);
				}
				g.disableScissor();
			}
			default -> {
			}
		}
	}

	@Override
	protected void ciz(Ciz g, int mx, int my, float delta) {
		// Önce oyunun kendi çizimi (arka plan ve düğmeler), sonra üstüne tamamen örten bizim panelimiz
		super.ciz(g, mx, my, delta);
		Ayar a = Ayar.get();
		long simdi = System.currentTimeMillis();
		float dt = sonKare == 0 ? 0 : Math.min(0.1f, (simdi - sonKare) / 1000f);
		sonKare = simdi;

		int zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		int vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		int kart = Ayar.ac(zemin, 0.05f);
		int kartUstu = Ayar.ac(zemin, 0.10f);
		int yazi = 0xFFF1F5F9;
		int soluk = 0xFF9CA3AF;
		int cokSoluk = 0xFF6B7280;
		int cizgi = Ayar.ac(zemin, 0.07f);
		int yesil = 0xFF4ADE80, sari = 0xFFFACC15, gri = 0xFF6B7280;

		// Arka planı karart (açılırken yumuşakça), gölge ve panel
		float acil = Math.min(1, (simdi - acilis) / 160f);
		g.fill(0, 0, this.width, this.height, alfa(0, 0.42f * acil));
		for (int i = 3; i >= 1; i--) kutu(g, px - i, py - i + 2, pw + i * 2, ph + i * 2, alfa(0, 0.10f));
		kutu(g, px - 1, py - 1, pw + 2, ph + 2, karistir(Ayar.ac(zemin, 0.10f), vurgu, 0.18f));
		kutu(g, px, py, pw, ph, zemin);
		// Başlık bandı: vurgu rengine doğru hafif geçiş
		g.fillGradient(px + 1, py + 1, px + pw - 1, py + BASLIK_H, karistir(zemin, vurgu, 0.16f), zemin);
		temaSusu(g, a.tema.ad, simdi);
		g.fill(px + 1, py + BASLIK_H, px + pw - 1, py + BASLIK_H + 1, cizgi);
		g.fill(px + 1, py + BASLIK_H, px + SEKME_W, py + BASLIK_H + 1, alfa(vurgu, 0.5f));

		// Logo, başlık ve tema adı
		int lx = px + 12, ly = py + (BASLIK_H - 18) / 2;
		kutu(g, lx, ly, 18, 18, vurgu);
		g.text(this.font, "K", lx + 6, ly + 5, Ayar.ustYazi(vurgu), false);
		g.text(this.font, "KCZ Client", lx + 26, ly + 1, yazi, false);
		String temaYazi = temaAdi(a.tema.ad);
		kucukYazi(g, temaYazi, lx + 26, ly + 12, soluk);

		// Sağda Esc tuşu ve "kapat"
		String kapat = "kapat";
		int escW = this.font.width(Dil.t("Esc")) + 8;
		int ex = (int) (px + pw - 12 - this.font.width(kapat) * 0.75f - 5 - escW), ey = py + (BASLIK_H - 14) / 2;
		kutu(g, ex, ey, escW, 14, Ayar.ac(zemin, 0.16f));
		kutu(g, ex + 1, ey + 1, escW - 2, 11, Ayar.ac(zemin, 0.07f));
		g.text(this.font, Dil.t("Esc"), ex + 4, ey + 3, soluk, false);
		kucukYazi(g, kapat, ex + escW + 5, ey + 4, cokSoluk);

		// Sol menü (zemini biraz koyu)
		g.fill(px + 1, py + BASLIK_H + 1, px + SEKME_W, py + ph - 1, alfa(0, 0.14f));
		g.fill(px + SEKME_W, py + BASLIK_H + 1, px + SEKME_W + 1, py + ph - 1, cizgi);
		for (int i = 0; i < SEKMELER.length; i++) {
			int x = px + 6, y = sekmeY(i), w = SEKME_W - 12;
			Button b = i < sekmeDugmeleri.size() ? sekmeDugmeleri.get(i) : null;
			boolean secili = i == sekme;
			boolean ust = (mx >= x && mx < x + w && my >= y && my < y + SATIR_H) || (b != null && b.isFocused());
			if (secili) kutu(g, x, y, w, SATIR_H, karistir(Ayar.ac(zemin, 0.08f), vurgu, 0.14f));
			else if (ust) kutu(g, x, y, w, SATIR_H, Ayar.ac(zemin, 0.05f));
			if (secili) g.fill(x, y + 5, x + 2, y + SATIR_H - 5, vurgu);
			int renk = secili ? yazi : ust ? 0xFFD1D5DB : soluk;
			String[] ik = IKON[i];
			ikon(g, ik, x + 8, y + (SATIR_H - ik.length) / 2, secili ? vurgu : renk);
			g.text(this.font, SEKMELER[i], x + 21, y + (SATIR_H - 8) / 2, renk, false);
			if (i == ARKADAS_SEKMESI) {
				g.fill(x + 4, y + SATIR_H + 4, x + w - 4, y + SATIR_H + 5, cizgi);
				int n = Arkadaslar.davetler().size() + Arkadaslar.okunmamisToplam();
				if (n > 0) {
					String r = String.valueOf(n);
					int rw = this.font.width(r) + 6, rx = x + w - rw - 4, ry = y + (SATIR_H - 10) / 2;
					kutu(g, rx, ry, rw, 10, yesil);
					g.text(this.font, r, rx + 3, ry + 1, 0xFF052E16, false);
				}
			}
		}
		// Alçak pencerede son sekmenin üstüne binmesin: yer yoksa yazılmaz
		int enAlt = 0;
		for (int i = 0; i < SEKMELER.length; i++) enAlt = Math.max(enAlt, sekmeY(i));
		if (enAlt + SATIR_H + 4 <= py + ph - 12) {
			kucukYazi(g, Dil.t("Launcher ile eşitlenir"), px + 10, py + ph - 12, cokSoluk);
		}

		// İçerik başlığı
		g.text(this.font, SEKMELER[sekme], icX, py + BASLIK_H + 10, yazi, false);
		kucukYazi(g, SEKME_ACIKLAMA[sekme], icX, py + BASLIK_H + 22, soluk);
		String not = sekme == EKLENTI_SEKMESI ? Dil.t("Oyunu yeniden açınca uygulanır")
				: sekme == ARKADAS_SEKMESI ? arkadasOzet() : Dil.t("Hemen uygulanır");
		float nw = this.font.width(not) * 0.75f;
		int nx = (int) (px + pw - 12 - nw - 8), ny = py + BASLIK_H + 9;
		kutu(g, nx, ny, (int) nw + 8, 11, Ayar.ac(zemin, 0.06f));
		kucukYazi(g, not, nx + 4, ny + 3, cokSoluk);

		for (int i = 0; i < satirlar.size() && i < kutular.size(); i++) {
			Satir s = satirlar.get(i);
			int[] k = kutular.get(i);
			int x = k[0], y = k[1], w = k[2], h = k[3];
			Button b = i < dugmeler.size() ? dugmeler.get(i) : null;
			int genis = s.detay() != null ? w - DETAY_W - 3 : w;
			boolean ust = (mx >= x && mx < x + genis && my >= y && my < y + h) || (b != null && b.isFocused());
			boolean acik = s.acik() != null && s.acik().getAsBoolean();
			kutu(g, x, y, genis, h, ust ? karistir(Ayar.ac(zemin, 0.12f), vurgu, 0.45f) : cizgi);
			kutu(g, x + 1, y + 1, genis - 2, h - 2, ust ? kartUstu : kart);

			Object tur = i < arkTur.size() ? arkTur.get(i) : null;
			if (tur instanceof Arkadaslar.Arkadas a2) {
				int renk = a2.oyunda() ? yesil : a2.cevrimici() ? sari : gri;
				kutu(g, x + 9, y + (h - 6) / 2, 6, 6, renk);
				g.text(this.font, a2.ad(), x + 22, y + 6, yazi, false);
				kucukYazi(g, s.aciklama(), x + 22, y + 18, a2.oyunda() ? 0xFF86EFAC : soluk);
				int yeni = Arkadaslar.okunmamis(a2.uuid());
				if (yeni > 0) hap(g, yeni + Dil.t(" yeni mesaj"), x + genis - 8, y, h, yesil, 0xFF052E16);
				else hap(g, Dil.t("Mesaj"), x + genis - 8, y, h, ust ? vurgu : Ayar.ac(zemin, 0.16f), ust ? Ayar.ustYazi(vurgu) : yazi);
				continue;
			}
			if (tur instanceof Arkadaslar.Davet d2) {
				kutu(g, x + 1, y + 1, 2, h - 2, yesil);
				boolean dunya = Arkadaslar.dunyaAdresi(d2.sunucu());
				g.text(this.font, d2.ad() + (dunya ? Dil.t(" seni dünyasına çağırıyor") : Dil.t(" seni çağırıyor")), x + 12, y + 6, yazi, false);
				kucukYazi(g, Arkadaslar.yerYazi(d2.sunucu()), x + 12, y + 18, 0xFF86EFAC);
				hap(g, Dil.t("Katıl"), x + genis - 8, y, h, yesil, 0xFF052E16);
				continue;
			}

			if (s.acik() != null) {
				// Başlık + açıklama, sağda kayan anahtar
				boolean ikiSatir = s.aciklama() != null && h >= 28;
				int ty = ikiSatir ? y + 6 : y + (h - 8) / 2;
				g.text(this.font, s.ad(), x + 9, ty, acik ? yazi : 0xFFD1D5DB, false);
				// Açıklama anahtarın altına taşmasın (küçük yazı 0.75 ölçekli)
				if (ikiSatir) kucukYazi(g, sigdir(s.aciklama(), (int) ((genis - 9 - 20 - 9 - 3) / 0.75f)), x + 9, y + 18, soluk);
				float hedef = acik ? 1 : 0;
				float m = anim.getOrDefault(s.ad(), hedef);
				m += (hedef - m) * Math.min(1, dt * 16);
				anim.put(s.ad(), m);
				int tw = 20, th = 10;
				int tx = x + genis - tw - 9, tyy = y + (h - th) / 2;
				kutu(g, tx, tyy, tw, th, karistir(0xFF3A3F48, vurgu, m));
				var p = g.pose();
				p.pushMatrix();
				p.translate(tx + 1 + (tw - 10) * m, tyy + 1);
				kutu(g, 0, 0, 8, th - 2, karistir(0xFFD1D5DB, Ayar.ustYazi(vurgu), m));
				p.popMatrix();
			} else if (s.deger() != null) {
				g.text(this.font, s.ad(), x + 9, y + (h - 8) / 2, yazi, false);
				String v = s.deger().get();
				boolean tusKutusu = v.startsWith("[");
				String d = tusKutusu ? v : "‹ " + v + " ›";
				int dw = this.font.width(d) + 12;
				int dx = x + genis - dw - 6;
				boolean bekliyor = tusKutusu && tusBekleniyor;
				kutu(g, dx, y + 4, dw, h - 8, bekliyor ? karistir(Ayar.ac(zemin, 0.14f), vurgu, 0.35f + 0.25f * (float) Math.sin(simdi / 180.0)) : Ayar.ac(zemin, 0.14f));
				g.text(this.font, d, dx + 6, y + (h - 8) / 2, ust || bekliyor ? yazi : vurgu, false);
			} else {
				g.text(this.font, s.ad(), x + 9, y + (h - 8) / 2, yazi, false);
				String d = (s.aciklama() != null ? s.aciklama() + "  " : "") + "›";
				kucukYazi(g, d, x + genis - 8 - this.font.width(d) * 0.75f, y + (h - 6) / 2f, ust ? yazi : soluk);
			}
			if (s.detay() != null) {
				int dx0 = x + w - DETAY_W;
				boolean dUst = mx >= dx0 && mx < x + w && my >= y && my < y + h;
				kutu(g, dx0, y, DETAY_W, h, dUst ? karistir(Ayar.ac(zemin, 0.12f), vurgu, 0.45f) : cizgi);
				kutu(g, dx0 + 1, y + 1, DETAY_W - 2, h - 2, dUst ? kartUstu : kart);
				int nx2 = dx0 + DETAY_W / 2 - 1;
				int ny0 = y + (h - 10) / 2;
				for (int n = 0; n < 3; n++) {
					g.fill(nx2, ny0 + n * 4, nx2 + 2, ny0 + n * 4 + 2, dUst ? yazi : soluk);
				}
			}
		}

		// Tema maskotu: başlıkta, yazı ile Esc arasında durur; üstüne gelince numarasını yapar
		String mt = a.tema.maskot ? Maskot.turu(a.tema.ad) : null;
		if (mt == null) maskot = null;
		else if (maskot == null || !maskot.tur().equals(mt)) maskot = new Maskot(mt);
		if (maskot != null) {
			float sol = lx + 26 + Math.max(this.font.width("KCZ Client"), this.font.width(temaYazi) * 0.75f) + 14;
			int serit = seritCiz(g, a.tema.ad, (int) sol - 8, ex - 6, py + BASLIK_H);
			maskot.ciz(g, sol, ex - 14, py + BASLIK_H - serit, py + 1, mx, my);
		}
	}

	/** Sekmenin y'si: Arkadaşlar en üstte, altında ince çizgiyle diğerleri */
	private int sekmeY(int i) {
		int p = SEKME_SIRA[i];
		return py + BASLIK_H + 8 + p * (SATIR_H + 2) + (p > 0 ? 8 : 0);
	}

	/** Köşeleri 1 piksel kırpılmış dikdörtgen (yumuşak görünüm) */
	private static void kutu(Ciz g, int x, int y, int w, int h, int renk) {
		if (w < 3 || h < 3) {
			g.fill(x, y, x + w, y + h, renk);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, renk);
		g.fill(x, y + 1, x + 1, y + h - 1, renk);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, renk);
	}

	/** Satırın sağında küçük düğme görünümlü etiket */
	private void hap(Ciz g, String m, int sag, int y, int h, int zemin, int renk) {
		int w = this.font.width(m) + 14;
		kutu(g, sag - w, y + (h - 16) / 2, w, 16, zemin);
		g.text(this.font, m, sag - w + 7, y + (h - 16) / 2 + 4, renk, false);
	}

	private static String arkadasOzet() {
		var l = Arkadaslar.liste();
		long c = l.stream().filter(x -> x.cevrimici() || x.oyunda()).count();
		return l.isEmpty() ? Dil.t("Launcher üzerinden") : c + "/" + l.size() + Dil.t(" çevrimiçi");
	}

	/** Liste değerinin görünen adı */
	private static String ad(String[] kimlik, String[] adlar, String simdi) {
		for (int i = 0; i < kimlik.length; i++) {
			if (kimlik[i].equals(simdi)) return adlar[i];
		}
		return adlar[0];
	}

	/** Metin seçimlerinde ‹ › : soldan tıklama önceki, sağdan sonraki (başa sarar) */
	private String secimAdim(String[] liste, String simdi) {
		int i = 0;
		while (i < liste.length && !liste[i].equals(simdi)) i++;
		if (i >= liste.length) i = 0;
		String gorunen = "‹ " + simdi + " ›";
		boolean geri = sonTikX < icX + icW - 12 - this.font.width(gorunen) / 2.0;
		return liste[(i + (geri ? liste.length - 1 : 1)) % liste.length];
	}

	private static String kat(float k) {
		return (k == Math.round(k) ? String.valueOf(Math.round(k)) : String.valueOf(k)) + "x";
	}
}
