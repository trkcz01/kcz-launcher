package com.kcz.client;

import com.kcz.client.surum.KczEkranTabani;
import com.kcz.client.surum.Tus;
import com.kcz.client.surum.Fare;
import com.kcz.client.surum.Uyum;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import com.kcz.client.surum.Ciz;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * HUD'u düzenle: her gösterge ayrı sürüklenir.
 * - Mıknatıs: ekran kenarlarına, ortaya ve diğer göstergelerin kenarlarına yapışır, hizalama çizgisi görünür (Shift: kapalı)
 * - Tekerlek: boyut (%50 - %200), oklar: 1 piksel kaydır
 * - Sağ tık: arka plan aç/kapa, boyutu sıfırla, gizle
 * - Gizli göstergeler üstte listelenir; tıklayınca geri gelir
 * Bırakılan gösterge en yakın kenara/ortaya sabitlenir (pencere boyutu değişse de yerinde kalır).
 */
public class HudDuzenleEkrani extends KczEkranTabani {
	private final Screen onceki;
	private int surukle = -1, secili = -1, menu = -1;
	private double farkX, farkY;
	private int menuX, menuY;
	private int kilavuzX = YOK, kilavuzY = YOK;
	/** Gizli göstergelerin düğmeleri: {gösterge, x, y, w, h} (her karede yeniden hesaplanır) */
	private final List<int[]> cipler = new ArrayList<>();

	private static final int YOK = Integer.MIN_VALUE;
	private static final int MIKNATIS = 6, KENAR = 4;
	private static final int MENU_W = 128, MENU_SATIR = 15;

	public HudDuzenleEkrani(Screen onceki) {
		super(Component.literal(Dil.t("HUD'u düzenle")));
		this.onceki = onceki;
	}

	@Override
	protected void init() {
		Hud.duzenleme = true;
		int y = this.height - 28;
		this.addRenderableWidget(Button.builder(Component.literal(Dil.t("Varsayılana döndür")), b -> {
			Ayar.get().hudKonum.clear();
			Ayar.get().hudYer.clear();
			Ayar.kaydet();
			menu = -1;
		}).bounds(this.width / 2 - 124, y, 120, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal(Dil.t("Bitti")), b -> onClose())
				.bounds(this.width / 2 + 4, y, 120, 20).build());
	}

	@Override
	public void onClose() {
		Hud.duzenleme = false;
		Ayar.kaydet();
		Uyum.ekranAc(this.onceki);
	}

	@Override
	public void removed() {
		Hud.duzenleme = false;
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Arka planı karartma: göstergeler olduğu gibi görünsün */
	@Override
	protected void arkaplan(Ciz g, int mx, int my, float delta) {
		g.fill(0, 0, this.width, this.height, 0x30000000);
	}

	private int vurgu() {
		return Ayar.renk(Ayar.get().tema.vurgu, 0xFF, 0xFFA1A1AA);
	}

	/** Farenin altındaki gösterge (üstteki önce) */
	private int altindaki(double x, double y) {
		for (int i = Hud.PARCALAR.length - 1; i >= 0; i--) {
			int[] s = Hud.sinir[i];
			if (s[2] > 0 && x >= s[0] - 2 && x < s[0] + s[2] + 2 && y >= s[1] - 2 && y < s[1] + s[3] + 2) return i;
		}
		return -1;
	}

	@Override
	protected void ciz(Ciz g, int mx, int my, float delta) {
		super.ciz(g, mx, my, delta);
		int vurgu = vurgu();
		Ayar a = Ayar.get();

		// Hizalama çizgileri
		if (surukle >= 0) {
			if (kilavuzX != YOK) g.fill(kilavuzX, 0, kilavuzX + 1, this.height, (vurgu & 0xFFFFFF) | 0xB0000000);
			if (kilavuzY != YOK) g.fill(0, kilavuzY, this.width, kilavuzY + 1, (vurgu & 0xFFFFFF) | 0xB0000000);
		}

		// Göstergelerin çerçeveleri
		int ust = surukle >= 0 ? surukle : menu >= 0 ? -1 : altindaki(mx, my);
		for (int i = 0; i < Hud.PARCALAR.length; i++) {
			int[] s = Hud.sinir[i];
			if (s[2] <= 0) continue;
			boolean vurgulu = i == ust || i == secili || i == menu;
			g.outline(s[0] - 2, s[1] - 2, s[2] + 4, s[3] + 4, vurgulu ? vurgu : 0x80FFFFFF);
			if (vurgulu) {
				Ayar.HudYer y = a.hudYer.get(Hud.PARCALAR[i]);
				String ad = Hud.PARCA_ADI[i] + (y != null && y.olcek != 1f ? " · %" + Math.round(y.olcek * 100) : "");
				int ty = s[1] - 13 >= 0 ? s[1] - 13 : s[1] + s[3] + 4;
				g.text(this.font, ad, s[0], ty, vurgu, true);
			}
		}

		// Gizli göstergeler (üstte ortada): tıklayınca açılır
		cipler.clear();
		List<Integer> gizli = new ArrayList<>();
		for (int i = 0; i < Hud.PARCALAR.length; i++) if (Hud.gizli(a, i)) gizli.add(i);
		if (!gizli.isEmpty()) {
			String baslik = Dil.t("Gizli göstergeler · tıkla: göster");
			int satirW = Math.min(this.width - 20, 360);
			int x0 = (this.width - satirW) / 2, y = 6;
			g.centeredText(this.font, baslik, this.width / 2, y, 0xFFE2E8F0);
			y += 12;
			// Satırlara böl, her satır ortalanır
			List<List<int[]>> satirlar = new ArrayList<>();
			List<int[]> satir = new ArrayList<>();
			int sw = 0;
			for (int i : gizli) {
				int w = this.font.width("+ " + Hud.PARCA_ADI[i]) + 10;
				if (!satir.isEmpty() && sw + w > satirW) {
					satirlar.add(satir);
					satir = new ArrayList<>();
					sw = 0;
				}
				satir.add(new int[] { i, 0, 0, w, 14 });
				sw += w + 4;
			}
			satirlar.add(satir);
			for (List<int[]> s : satirlar) {
				int top = -4;
				for (int[] c : s) top += c[3] + 4;
				int x = x0 + (satirW - top) / 2;
				for (int[] c : s) {
					c[1] = x;
					c[2] = y;
					boolean uz = mx >= x && mx < x + c[3] && my >= y && my < y + c[4];
					g.fill(x, y, x + c[3], y + c[4], uz ? 0xE0303846 : 0xC0181C24);
					g.outline(x, y, c[3], c[4], uz ? vurgu : 0x50FFFFFF);
					g.text(this.font, "+ " + Hud.PARCA_ADI[c[0]], x + 5, y + 3, uz ? 0xFFFFFFFF : 0xFFCBD5E1, false);
					cipler.add(c);
					x += c[3] + 4;
				}
				y += 18;
			}
		}

		// İpucu
		String ipucu = Dil.t("Sürükle: taşı · Tekerlek: boyut · Sağ tık: seçenekler · Shift: mıknatıssız");
		// Koyu zemin: altındaki can/açlık çubuklarına karışmasın
		int iw = this.font.width(ipucu);
		g.fill(this.width / 2 - iw / 2 - 6, this.height - 70, this.width / 2 + iw / 2 + 6, this.height - 55, 0xC8101014);
		g.centeredText(this.font, ipucu, this.width / 2, this.height - 66, 0xFFF1F5F9);

		// Sağ tık menüsü
		if (menu >= 0) {
			String[] satirlar = menuSatirlari();
			int h = satirlar.length * MENU_SATIR + 6;
			int x = Math.min(menuX, this.width - MENU_W - 2), y = Math.min(menuY, this.height - h - 2);
			g.fill(x, y, x + MENU_W, y + h, 0xF0141820);
			g.outline(x, y, MENU_W, h, vurgu);
			for (int k = 0; k < satirlar.length; k++) {
				int sy = y + 3 + k * MENU_SATIR;
				boolean uz = mx >= x && mx < x + MENU_W && my >= sy && my < sy + MENU_SATIR;
				if (uz) g.fill(x + 1, sy, x + MENU_W - 1, sy + MENU_SATIR, 0x40FFFFFF);
				g.text(this.font, satirlar[k], x + 7, sy + 4, k == satirlar.length - 1 ? 0xFFFCA5A5 : 0xFFF1F5F9, false);
			}
		}
	}

	private String[] menuSatirlari() {
		Ayar.HudYer y = Ayar.get().hudYer.get(Hud.PARCALAR[menu]);
		boolean arka = y == null || y.arkaplan;
		int olcek = y == null ? 100 : Math.round(y.olcek * 100);
		return new String[] {
				Dil.t("Arka plan: ") + (arka ? Dil.t("açık") : Dil.t("kapalı")),
				Dil.t("Boyut: %") + olcek + (olcek != 100 ? Dil.t(" → %100") : ""),
				Dil.t("Gizle") };
	}

	private void menuTikla(double mx, double my) {
		String[] satirlar = menuSatirlari();
		int h = satirlar.length * MENU_SATIR + 6;
		int x = Math.min(menuX, this.width - MENU_W - 2), y = Math.min(menuY, this.height - h - 2);
		int i = menu;
		menu = -1;
		if (mx < x || mx >= x + MENU_W || my < y + 3 || my >= y + 3 + satirlar.length * MENU_SATIR) return;
		int k = (int) ((my - y - 3) / MENU_SATIR);
		Ayar a = Ayar.get();
		switch (k) {
			case 0 -> {
				Ayar.HudYer yer = Hud.yerAl(i, this.width, this.height);
				yer.arkaplan = !yer.arkaplan;
			}
			case 1 -> Hud.yerAl(i, this.width, this.height).olcek = 1f;
			default -> {
				Hud.ac(a, i, false);
				if (secili == i) secili = -1;
			}
		}
		Ayar.kaydet();
	}

	@Override
	protected boolean tikla(Fare e, boolean cift) {
		if (menu >= 0) {
			if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) menuTikla(e.x(), e.y());
			else menu = -1;
			return true;
		}
		if (super.tikla(e, cift)) return true;
		// 26.3'te sol tık 1 (26.2'de 0): tuş numarası sabit yazılmaz
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			for (int[] c : cipler) {
				if (e.x() >= c[1] && e.x() < c[1] + c[3] && e.y() >= c[2] && e.y() < c[2] + c[4]) {
					Hud.ac(Ayar.get(), c[0], true);
					Ayar.kaydet();
					return true;
				}
			}
		}
		int i = altindaki(e.x(), e.y());
		if (i < 0) {
			secili = -1;
			return false;
		}
		secili = i;
		if (e.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int[] s = Hud.sinir[i];
			surukle = i;
			farkX = e.x() - s[0];
			farkY = e.y() - s[1];
			return true;
		}
		if (e.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			menu = i;
			menuX = (int) e.x();
			menuY = (int) e.y();
			return true;
		}
		return false;
	}

	@Override
	protected boolean surukle(Fare e, double dx, double dy) {
		if (surukle < 0) return super.surukle(e, dx, dy);
		int[] s = Hud.sinir[surukle];
		int bw = s[2], bh = s[3];
		if (bw <= 0) return true;
		int x = (int) Math.round(e.x() - farkX), y = (int) Math.round(e.y() - farkY);
		kilavuzX = YOK;
		kilavuzY = YOK;
		if (!e.hasShiftDown()) {
			// Yatay: ekran kenarları ve ortası, diğer göstergelerin sol/orta/sağ kenarları
			List<Integer> xs = new ArrayList<>(List.of(KENAR, this.width / 2, this.width - KENAR));
			List<Integer> ys = new ArrayList<>(List.of(KENAR, this.height / 2, this.height - KENAR));
			for (int j = 0; j < Hud.PARCALAR.length; j++) {
				int[] o = Hud.sinir[j];
				if (j == surukle || o[2] <= 0) continue;
				xs.add(o[0]);
				xs.add(o[0] + o[2] / 2);
				xs.add(o[0] + o[2]);
				ys.add(o[1]);
				ys.add(o[1] + o[3] / 2);
				ys.add(o[1] + o[3]);
				// Üst üste dizmek için 2 piksel aralık
				ys.add(o[1] + o[3] + 2);
				ys.add(o[1] - 2);
			}
			int[] sx = yapistir(x, bw, xs);
			if (sx != null) {
				x += sx[0];
				kilavuzX = sx[1];
			}
			int[] sy = yapistir(y, bh, ys);
			if (sy != null) {
				y += sy[0];
				kilavuzY = sy[1];
			}
		}
		x = Math.max(0, Math.min(this.width - bw, x));
		y = Math.max(0, Math.min(this.height - bh, y));
		Hud.yerKaydet(surukle, x, y, bw, bh, this.width, this.height);
		return true;
	}

	/** Kutunun başı, ortası ya da sonu bir çizgiye MIKNATIS pikselden yakınsa: {kayma, çizgi}; değilse null */
	private static int[] yapistir(int bas, int boy, List<Integer> cizgiler) {
		int enIyi = MIKNATIS + 1, cizgi = YOK;
		for (int c : cizgiler) {
			for (int kenar : new int[] { bas, bas + boy / 2, bas + boy }) {
				int d = c - kenar;
				if (Math.abs(d) < Math.abs(enIyi)) {
					enIyi = d;
					cizgi = c;
				}
			}
		}
		return Math.abs(enIyi) <= MIKNATIS ? new int[] { enIyi, cizgi } : null;
	}

	@Override
	protected boolean birak(Fare e) {
		if (surukle >= 0) {
			surukle = -1;
			kilavuzX = YOK;
			kilavuzY = YOK;
			Ayar.kaydet();
			return true;
		}
		return super.birak(e);
	}

	@Override
	protected boolean tekerlek(double x, double y, double yatay, double dikey) {
		int i = altindaki(x, y);
		if (i < 0) i = secili;
		if (i < 0 || dikey == 0) return super.tekerlek(x, y, yatay, dikey);
		Hud.olcekDegistir(i, dikey > 0 ? 0.1f : -0.1f, this.width, this.height);
		secili = i;
		Ayar.kaydet();
		return true;
	}

	@Override
	protected boolean tusBas(Tus olay) {
		if (secili >= 0 && Hud.sinir[secili][2] > 0) {
			int dx = 0, dy = 0;
			int k = olay.key();
			if (k == InputConstants.KEY_LEFT) dx = -1;
			else if (k == InputConstants.KEY_RIGHT) dx = 1;
			else if (k == InputConstants.KEY_UP) dy = -1;
			else if (k == InputConstants.KEY_DOWN) dy = 1;
			if (dx != 0 || dy != 0) {
				int[] s = Hud.sinir[secili];
				int x = Math.max(0, Math.min(this.width - s[2], s[0] + dx));
				int y = Math.max(0, Math.min(this.height - s[3], s[1] + dy));
				Hud.yerKaydet(secili, x, y, s[2], s[3], this.width, this.height);
				// Hemen sonraki kare çizilmeden ikinci basış da doğru yerden saysın
				s[0] = x;
				s[1] = y;
				Ayar.kaydet();
				return true;
			}
		}
		if (menu >= 0 && olay.key() == InputConstants.KEY_ESCAPE) {
			menu = -1;
			return true;
		}
		return super.tusBas(olay);
	}
}
