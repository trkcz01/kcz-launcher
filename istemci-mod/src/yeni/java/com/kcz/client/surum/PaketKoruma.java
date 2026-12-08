package com.kcz.client.surum;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.google.common.hash.HashCode;
import com.kcz.client.KczClient;
import com.kcz.client.mixin.IndirilenPaketErisim;
import com.kcz.client.mixin.PaketVerisiErisim;
import com.kcz.client.mixin.PaketYoneticisiErisim;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;

/**
 * Hesap değiştirirken sunucunun doku paketini tutar (26.x).
 *
 * Normalde sunucudan çıkınca oyun sunucu paketini kaldırır (bütün dokular yeniden yüklenir), aynı sunucuya
 * dönünce sunucu paketi yine gönderir (bir kez daha yüklenir). Hesap geçişinde:
 * - çıkarken paket kaldırılmaz (oyunun sunucu aktarmasında kullandığı yol, HesapKatmani.dunyadanCik),
 * - sunucu aynı paketi (aynı kimlik + aynı SHA-1) gönderirse eldeki kullanılır, yeniden yüklenmez (SunucuPaketiMixin),
 * - paket değişmişse oyun normal yükler,
 * - sunucuya dönülemezse (menüye düşülürse) paketler normal çıkıştaki gibi kaldırılır,
 * - sunucu girişten sonra 20 sn içinde tutulan paketi tekrar göndermezse o paket kaldırılır.
 */
public final class PaketKoruma {
	private static final long GIRISTEN_SONRA = 20_000;
	private static final long EN_COK = 120_000;
	private static final long MENUDE = 1_500;

	private static final Set<UUID> tutulan = new HashSet<>();
	private static long baslangic = 0, girisZamani = 0, menudeBeri = 0;
	private static boolean kayitli = false;

	private PaketKoruma() {
	}

	private static void kaydol() {
		if (kayitli) {
			return;
		}
		kayitli = true;
		ClientTickEvents.END_CLIENT_TICK.register(PaketKoruma::tik);
		ClientPlayConnectionEvents.JOIN.register((dinleyici, gonderici, mc) -> {
			if (!tutulan.isEmpty()) {
				girisZamani = System.currentTimeMillis();
			}
		});
	}

	private static List<?> paketler(Minecraft mc) {
		return ((PaketYoneticisiErisim) ((IndirilenPaketErisim) mc.getDownloadedPackSource()).kcz$yonetici()).kcz$paketler();
	}

	/** Hesap geçişi başlıyor: kabul edilmiş sunucu paketlerini not al. Tutulacak paket varsa true. */
	public static boolean tut(Minecraft mc) {
		kaydol();
		bitir();
		for (Object o : paketler(mc)) {
			PaketVerisiErisim p = (PaketVerisiErisim) o;
			if (p.kcz$kabul() && !p.kcz$kaldirildi()) {
				tutulan.add(p.kcz$kimlik());
			}
		}
		if (tutulan.isEmpty()) {
			return false;
		}
		baslangic = System.currentTimeMillis();
		KczClient.LOG.info("Hesap geçişi: {} sunucu doku paketi tutuluyor", tutulan.size());
		return true;
	}

	/**
	 * Sunucu paket gönderdi (ServerPackManager.pushPack başı). Hesap geçişinde tutulan paketin aynısıysa true:
	 * çağıran yeniden yüklemeyi atlar. Kimlik tutulanlardan biriyse her durumda listeden çıkar (sonra kaldırılmasın).
	 */
	public static boolean ayniPaket(List<?> paketler, UUID id, HashCode sha1, boolean izinli) {
		if (!tutulan.remove(id)) {
			return false;
		}
		boolean ayni = false;
		if (izinli && sha1 != null) {
			for (Object o : paketler) {
				PaketVerisiErisim p = (PaketVerisiErisim) o;
				if (p.kcz$kimlik().equals(id) && p.kcz$kabul() && !p.kcz$kaldirildi() && sha1.equals(p.kcz$sha1())) {
					ayni = true;
					break;
				}
			}
		}
		if (ayni) {
			KczClient.LOG.info("Hesap geçişi: sunucu aynı doku paketini gönderdi, yeniden yüklenmedi ({})", id);
		} else {
			KczClient.LOG.info("Hesap geçişi: sunucunun paketi değişmiş, normal yükleniyor ({})", id);
		}
		if (tutulan.isEmpty()) {
			bitir();
		}
		return ayni;
	}

	/** Test ve kayıt için: kaç paket hâlâ sunucudan bekleniyor */
	public static int tutulanSayisi() {
		return tutulan.size();
	}

	private static void bitir() {
		tutulan.clear();
		baslangic = 0;
		girisZamani = 0;
		menudeBeri = 0;
	}

	private static void tik(Minecraft mc) {
		if (tutulan.isEmpty()) {
			return;
		}
		long simdi = System.currentTimeMillis();
		var ekran = Uyum.ekran();
		boolean menude = mc.level == null
				&& (ekran instanceof TitleScreen || ekran instanceof JoinMultiplayerScreen || ekran instanceof DisconnectedScreen);
		if (menude) {
			if (menudeBeri == 0) {
				menudeBeri = simdi;
			} else if (simdi - menudeBeri > MENUDE) {
				// Sunucuya dönülemedi: normal çıkıştaki gibi sunucu paketleri kalkar
				KczClient.LOG.info("Hesap geçişi: sunucuya dönülmedi, tutulan doku paketi kaldırılıyor");
				bitir();
				mc.getDownloadedPackSource().cleanupAfterDisconnect();
			}
			return;
		}
		menudeBeri = 0;
		if (simdi - baslangic > EN_COK || girisZamani != 0 && simdi - girisZamani > GIRISTEN_SONRA) {
			KczClient.LOG.info("Hesap geçişi: sunucu {} paketi tekrar göndermedi, kaldırılıyor", tutulan.size());
			List<UUID> kalan = List.copyOf(tutulan);
			bitir();
			for (UUID id : kalan) {
				mc.getDownloadedPackSource().popPack(id);
			}
		}
	}
}
