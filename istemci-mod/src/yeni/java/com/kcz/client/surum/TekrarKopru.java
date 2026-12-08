package com.kcz.client.surum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * KCZ Tekrar (3D tekrar) köprüsü: ortak kod tekrar sınıflarına sadece buradan dokunur.
 * Tekrar kapalıysa (TekrarEklentisi) hiçbir tekrar sınıfı yüklenmez. 26.x: gerçek tekrar.
 */
public final class TekrarKopru {
	private TekrarKopru() {
	}

	/** Bu oturumda tekrar yüklendi mi (launcher'da "Oyun kaydı" açık, oyun açılırken okunur) */
	public static boolean acik() {
		return com.kcz.client.tekrar.TekrarEklentisi.acik();
	}

	public static void baslat() {
		if (acik()) com.kcz.client.tekrar.Tekrar.baslat();
	}

	/** Şu an bir tekrar izleniyor mu */
	public static boolean izleniyor() {
		return acik() && com.kcz.client.tekrar.Oynatici.aktif() != null;
	}

	/** F8 (klip): sürekli kayıt açıksa son dakikalar tekrar olarak da kaydedilir; kaydedildiyse true */
	public static boolean klip(Minecraft mc) {
		return acik() && com.kcz.client.tekrar.Tekrar.klipIleKaydet(mc) != null;
	}

	/** Tekrarlar ekranı (kapalıysa null) */
	public static Screen ekran(Screen onceki) {
		if (!acik()) return null;
		Object e = new com.kcz.client.tekrar.TekrarlarEkrani(onceki);
		return (Screen) e;
	}
}