package com.kcz.client.tekrar;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.kcz.client.Ayar;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Uyum;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Tekrarın adını değiştir (dosya ve küçük resmi birlikte). Adı değişen otomatik kayıt artık silinmez. */
final class TekrarAdEkrani extends KczEkranTabani {
	private final TekrarlarEkrani liste;
	private final Path yol;
	private EditBox kutu;
	private String hata;
	private int px, py, pw, ph;

	TekrarAdEkrani(TekrarlarEkrani liste, Path yol) {
		super(Component.literal(Tekrar.t("Adını değiştir")));
		this.liste = liste;
		this.yol = yol;
	}

	private String mevcutAd() {
		String a = yol.getFileName().toString();
		return a.endsWith(TekrarDosyasi.UZANTI) ? a.substring(0, a.length() - TekrarDosyasi.UZANTI.length()) : a;
	}

	@Override
	protected void init() {
		pw = Math.min(300, this.width - 20);
		ph = 108;
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
		String eski = kutu != null ? kutu.getValue() : mevcutAd();
		kutu = new EditBox(this.font, px + 10, py + 32, pw - 20, 18, Component.literal(Tekrar.t("Ad")));
		kutu.setMaxLength(64);
		kutu.setValue(eski);
		addRenderableWidget(kutu);
		setInitialFocus(kutu);
		int bw = 80, vw = 70, by = py + ph - 28;
		addRenderableWidget(Button.builder(Component.literal(Tekrar.t("Kaydet")), b -> kaydet()).bounds(px + pw - 10 - bw, by, bw, 20).build());
		addRenderableWidget(Button.builder(Component.literal(Tekrar.t("Vazgeç")), b -> onClose()).bounds(px + pw - 10 - bw - 6 - vw, by, vw, 20).build());
	}

	private void kaydet() {
		String ad = kutu.getValue().trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
		while (ad.endsWith(".")) ad = ad.substring(0, ad.length() - 1).trim();
		if (ad.isEmpty()) {
			hata = Tekrar.t("Ad boş olamaz");
			return;
		}
		Path hedef = yol.resolveSibling(ad + TekrarDosyasi.UZANTI);
		if (hedef.equals(yol)) {
			onClose();
			return;
		}
		boolean ayniDosya = hedef.toString().equalsIgnoreCase(yol.toString());
		if (!ayniDosya && Files.exists(hedef)) {
			hata = Tekrar.t("Bu adla bir kayıt var");
			return;
		}
		if (yol.equals(Kaydedici.elleYol())) {
			hata = Tekrar.t("Kayıt sürerken adı değişmez");
			return;
		}
		try {
			TekrarlarEkrani.kapakBirak(yol);
			Files.move(yol, hedef);
			Path k = Kaydedici.kapakYolu(yol);
			if (Files.exists(k)) Files.move(k, Kaydedici.kapakYolu(hedef));
			KameraYolu.dosyaTasi(yol, hedef);
		} catch (IOException e) {
			hata = Tekrar.t("Adı değiştirilemedi: ") + e.getMessage();
			return;
		}
		liste.yenidenYukle();
		onClose();
	}

	@Override
	protected boolean tusBas(Tus t) {
		if (t.isConfirmation()) {
			kaydet();
			return true;
		}
		return super.tusBas(t);
	}

	@Override
	public void onClose() {
		Uyum.ekranAc(liste);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void arkaplan(Ciz g, int mx, int my, float d) {
		Ayar a = Ayar.get();
		int zemin = Ayar.renk(a.tema.zemin, 0xFF, 0xFF232328);
		int vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		g.fill(0, 0, this.width, this.height, 0x99000000);
		g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, Ayar.ac(zemin, 0.09f));
		g.fill(px, py, px + pw, py + ph, zemin);
		g.fill(px, py, px + 2, py + ph, vurgu);
		g.text(this.font, Tekrar.t("Adını değiştir"), px + 10, py + 12, 0xFFF1F5F9, false);
		String alt = hata != null ? hata
				: mevcutAd().startsWith(Kaydedici.OTO_ONEK) ? Tekrar.t("Adını değiştirince otomatik kayıt artık kendiliğinden silinmez") : "";
		g.pose().pushMatrix();
		g.pose().translate(px + 10, py + 56);
		g.pose().scale(0.75f, 0.75f);
		g.text(this.font, this.font.plainSubstrByWidth(alt, (int) ((pw - 20) / 0.75f)), 0, 0, hata != null ? 0xFFFBBF24 : 0xFF9CA3AF, false);
		g.pose().popMatrix();
	}
}
