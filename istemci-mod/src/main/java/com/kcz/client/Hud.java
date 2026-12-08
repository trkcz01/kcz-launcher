package com.kcz.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.kcz.client.surum.Ciz;
import com.kcz.client.surum.Uyum;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Ekrandaki KCZ göstergeleri. Her gösterge ayrı bir kutu: "HUD'u düzenle" ekranında tek tek sürüklenir,
 * tekerlekle büyütülür, arka planı kapatılır ya da gizlenir (Ayar.hudYer). Yeri kaydedilmemiş göstergeler
 * eski düzende dizilir: bilgi (FPS, ping, CPS, koordinat, yön) sol üstte, tuşlar onun altında, zırh solda
 * ortada, iksirler sağ üstte, eşya göstergeleri altta.
 */
public final class Hud {
	private Hud() {
	}

	public static final String[] PARCALAR = { "fps", "ping", "cps", "xyz", "yon", "tuslar", "zirh", "iksir", "eldeki", "ok", "totem", "hiz", "saat" };
	public static final String[] PARCA_ADI = { "FPS", Dil.t("Ping"), "CPS", Dil.t("Koordinat"), Dil.t("Yön"), Dil.t("Tuşlar"), Dil.t("Zırh"),
			Dil.t("İksirler"), Dil.t("Eldeki eşya"), Dil.t("Ok sayısı"), Dil.t("Totem sayısı"), Dil.t("Hız"), Dil.t("Gerçek saat") };
	/** Varsayılan düzende hangi yığında: 0 bilgi, 1 tuşlar, 2 zırh, 3 iksir, 4 eşya */
	private static final int[] GRUP = { 0, 0, 0, 0, 0, 1, 2, 3, 4, 4, 4, 4, 4 };
	/** Eski (12-05 öncesi) grup kutularının adları: kaydedilmiş yerleri varsa yığın oradan başlar */
	private static final String[] ESKI_GRUP = { "bilgi", "tuslar", "zirh", "iksir", "esya" };

	/** Düzenleme ekranı açıkken: her gösterge boş olsa bile örnekle çizilir ve çerçevelenir */
	public static boolean duzenleme = false;
	/** Son çizimde her göstergenin ekrandaki yeri (ölçekli): {x, y, w, h}; çizilmediyse w = 0 */
	public static final int[][] sinir = new int[PARCALAR.length][4];
	private static final int[][] olcu = new int[PARCALAR.length][2];
	private static final int[] BOS = { 0, 0 };

	// FPS'i kendimiz sayıyoruz: her çizim bir kare
	private static int kare = 0;
	private static int fps = 0;
	private static String fpsYazisi = "0";
	private static int sonPing = -1;
	private static String pingYazisi = "";
	private static long saniyeBasi = 0L;

	/* ---------- FPS geçmişi (KCZ Menü'deki grafik için) ---------- */
	/** Son 120 saniyenin FPS'i ve o saniyedeki en uzun kare süresi (ms) */
	public static final int GECMIS = 120;
	public static final int[] fpsGecmisi = new int[GECMIS];
	public static final float[] enUzunKare = new float[GECMIS];
	public static int gecmisSira = 0, gecmisSayisi = 0;
	private static long sonKareZamani = 0L;
	private static float buSaniyeEnUzun = 0f;

	/** Oyunun ölçtüğü FPS (arayüz gizliyken de doğru) */
	public static int sonFps() {
		try {
			return Minecraft.getInstance().getFps();
		} catch (Throwable t) {
			return fps;
		}
	}

	// Renkler (her karede temadan alınır)
	private static int zemin, vurgu, yazi, soluk;
	/** Çizilen göstergenin arka planı var mı (yoksa yazılar gölgeli) */
	private static boolean arka = true;

	/* ---------- Göstergeler açık mı (KCZ Menü'deki anahtarlar) ---------- */
	public static boolean acik(Ayar a, int i) {
		return switch (i) {
			case 0 -> a.fps;
			case 1 -> a.ping;
			case 2 -> a.cps && !a.tuslar; // tuş göstergesi açıksa CPS fare tuşlarının içinde
			case 3 -> a.koordinat;
			case 4 -> a.yonAcik();
			case 5 -> a.tuslar;
			case 6 -> a.zirh;
			case 7 -> a.iksir;
			case 8 -> a.eldeki;
			case 9 -> a.okSayisi;
			case 10 -> a.totem;
			case 11 -> a.hiz;
			default -> a.saat;
		};
	}

	public static void ac(Ayar a, int i, boolean v) {
		switch (i) {
			case 0 -> a.fps = v;
			case 1 -> a.ping = v;
			case 2 -> a.cps = v;
			case 3 -> {
				// Yön eskiden koordinatla birlikteydi: koordinatı değiştirmek yönü değiştirmesin
				if (a.yon == null) a.yon = a.koordinat;
				a.koordinat = v;
			}
			case 4 -> a.yon = v;
			case 5 -> a.tuslar = v;
			case 6 -> a.zirh = v;
			case 7 -> a.iksir = v;
			case 8 -> a.eldeki = v;
			case 9 -> a.okSayisi = v;
			case 10 -> a.totem = v;
			case 11 -> a.hiz = v;
			default -> a.saat = v;
		}
	}

	/** "Gizli göstergeler" listesinde görünsün mü (kapalı olanlar) */
	public static boolean gizli(Ayar a, int i) {
		return i == 2 ? !a.cps : !acik(a, i);
	}

	public static void ciz(Ciz g) {
		// Pencereye dönünce FPS sınırı bir sonraki tiki beklemeden, aynı karede kalksın
		Performans.kareBasi(Minecraft.getInstance());
		long simdi = System.nanoTime();
		if (sonKareZamani != 0L) {
			buSaniyeEnUzun = Math.max(buSaniyeEnUzun, (simdi - sonKareZamani) / 1.0e6f);
		}
		sonKareZamani = simdi;
		kare++;
		if (saniyeBasi == 0L) {
			saniyeBasi = simdi;
		} else if (simdi - saniyeBasi >= 1_000_000_000L) {
			fps = Math.round(kare * 1.0e9f / (simdi - saniyeBasi));
			fpsYazisi = String.valueOf(fps);
			fpsGecmisi[gecmisSira] = fps;
			enUzunKare[gecmisSira] = buSaniyeEnUzun;
			gecmisSira = (gecmisSira + 1) % GECMIS;
			gecmisSayisi = Math.min(GECMIS, gecmisSayisi + 1);
			buSaniyeEnUzun = 0f;
			kare = 0;
			saniyeBasi = simdi;
		}

		Minecraft mc = Minecraft.getInstance();
		for (int[] s : sinir) s[2] = 0;
		if (mc.player == null) return;
		// 3D tekrar izlenirken göstergeler kameranın değil, ekranı kaplamasın (alt çubuk var)
		if (com.kcz.client.surum.TekrarKopru.izleniyor() && !duzenleme) return;
		Ayar a = Ayar.get();
		Font font = mc.font;
		zemin = Ayar.renk(a.tema.zemin2, 0xB0, 0xB00D0D10);
		vurgu = Ayar.renk(a.tema.vurgu, 0xFF, 0xFFA1A1AA);
		yazi = 0xFFF1F5F9;
		soluk = 0xFFB8BEC6;

		int ew = g.guiWidth(), eh = g.guiHeight();
		if (a.cps) tiklamaSay(simdi);
		if (a.okSayisi || a.totem || a.hiz) say(mc);

		// 1) Ölç (ölçeksiz)
		boolean herhangi = false;
		for (int i = 0; i < PARCALAR.length; i++) {
			int[] o = acik(a, i) ? parca(g, font, mc, a, i, 0, 0, true) : BOS;
			olcu[i][0] = o[0];
			olcu[i][1] = o[1];
			herhangi |= o[1] > 0;
		}
		if (!herhangi) return;

		// 2) Varsayılan yığınların başlangıcı (yeri kaydedilmemiş göstergeler için)
		boolean sag = "sag-ust".equals(a.konum);
		int[] gx = new int[5], gy = new int[5];
		boolean[] eskiVar = new boolean[5];
		for (int k = 0; k < 5; k++) {
			float[] e = a.hudKonum.get(ESKI_GRUP[k]);
			if (e != null && e.length == 2) {
				eskiVar[k] = true;
				gx[k] = Math.round(e[0] * ew);
				gy[k] = Math.round(e[1] * eh);
			}
		}
		if (!eskiVar[0]) gy[0] = 4;
		// Eşya yığını alttan yukarı: toplam yüksekliği önce bul
		if (!eskiVar[4]) {
			int toplam = 0;
			for (int i = 0; i < PARCALAR.length; i++) {
				if (GRUP[i] == 4 && olcu[i][1] > 0 && !a.hudYer.containsKey(PARCALAR[i])) toplam += olcu[i][1] + 2;
			}
			gx[4] = ew / 2 + 96;
			gy[4] = eh - Math.max(0, toplam - 2) - 4;
		}

		// 3) Yerleştir: önce elle yerleştirilenler, sonra otomatik olanlar (onlar kimsenin üstüne binmez)
		for (int tur = 0; tur < 2; tur++) for (int i = 0; i < PARCALAR.length; i++) {
			int w = olcu[i][0], h = olcu[i][1];
			if (h <= 0 || w <= 0) continue;
			Ayar.HudYer y = a.hudYer.get(PARCALAR[i]);
			if ((y != null) != (tur == 0)) continue;
			float o = y != null ? y.olcek : 1f;
			int bw = Math.round(w * o), bh = Math.round(h * o);
			int x, yy;
			if (y != null) {
				x = switch (y.yatay) {
					case 1 -> Math.round(ew / 2f + y.x - bw / 2f);
					case 2 -> Math.round(ew - y.x - bw);
					default -> Math.round(y.x);
				};
				yy = switch (y.dikey) {
					case 1 -> Math.round(eh / 2f + y.y - bh / 2f);
					case 2 -> Math.round(eh - y.y - bh);
					default -> Math.round(y.y);
				};
			} else {
				int k = GRUP[i];
				switch (k) {
					case 0 -> {
						x = eskiVar[0] ? gx[0] : sag ? ew - w - 4 : 4;
						yy = gy[0];
						gy[0] += h + 2;
						// Tuşlar bilginin altından başlar
						if (!eskiVar[1]) gy[1] = gy[0] + 2;
					}
					case 1 -> {
						x = eskiVar[1] ? gx[1] : sag ? ew - w - 4 : 4;
						yy = eskiVar[1] || gy[1] > 0 ? gy[1] : 4;
						gy[1] = yy + h + 4;
					}
					case 2 -> {
						x = eskiVar[2] ? gx[2] : 4;
						yy = eskiVar[2] ? gy[2] : eh / 2 - h / 2;
					}
					case 3 -> {
						x = eskiVar[3] ? gx[3] : ew - w - 4;
						yy = eskiVar[3] ? gy[3] : sag ? eh / 3 : 4;
					}
					default -> {
						x = gx[4];
						yy = gy[4];
						gy[4] += h + 2;
					}
				}
			}
			x = Math.max(0, Math.min(ew - bw, x));
			yy = Math.max(0, Math.min(eh - bh, yy));
			// Eski sürümden kalan konumlar yeni (biraz büyük) kutularla çakışabilir: boş yere kaydır
			if (y == null) yy = bosYer(i, x, yy, bw, bh, eh);
			int[] s = sinir[i];
			s[0] = x;
			s[1] = yy;
			s[2] = bw;
			s[3] = bh;
		}

		// 4) Çiz
		for (int i = 0; i < PARCALAR.length; i++) {
			int[] s = sinir[i];
			if (s[2] <= 0) continue;
			Ayar.HudYer y = a.hudYer.get(PARCALAR[i]);
			float o = y != null ? y.olcek : 1f;
			arka = y == null || y.arkaplan;
			g.pose().pushMatrix();
			g.pose().translate(s[0], s[1]);
			if (o != 1f) g.pose().scale(o, o);
			parca(g, font, mc, a, i, 0, 0, false);
			g.pose().popMatrix();
		}
		arka = true;
	}

	/** Kutuyu, yerleşmiş diğer kutularla çakışmayana kadar aşağı kaydırır */
	private static int bosYer(int i, int x, int yy, int bw, int bh, int eh) {
		for (int deneme = 0; deneme < PARCALAR.length; deneme++) {
			boolean carpti = false;
			for (int j = 0; j < PARCALAR.length; j++) {
				int[] r = sinir[j];
				if (j == i || r[2] <= 0) continue;
				if (x < r[0] + r[2] && r[0] < x + bw && yy < r[1] + r[3] && r[1] < yy + bh) {
					yy = r[1] + r[3] + 2;
					carpti = true;
				}
			}
			if (!carpti) break;
		}
		return Math.max(0, Math.min(eh - bh, yy));
	}

	/* ---------- Düzenleme ekranı için ---------- */
	/** Göstergenin yeni yerini kaydet: ortası ekranın hangi üçte birindeyse o kenara/ortaya sabitlenir */
	public static void yerKaydet(int i, int x, int y, int bw, int bh, int ew, int eh) {
		Ayar.HudYer h = Ayar.get().hudYer.computeIfAbsent(PARCALAR[i], k -> new Ayar.HudYer());
		float cx = x + bw / 2f, cy = y + bh / 2f;
		h.yatay = cx < ew / 3f ? 0 : cx > ew * 2 / 3f ? 2 : 1;
		h.dikey = cy < eh / 3f ? 0 : cy > eh * 2 / 3f ? 2 : 1;
		h.x = h.yatay == 0 ? x : h.yatay == 1 ? cx - ew / 2f : ew - (x + bw);
		h.y = h.dikey == 0 ? y : h.dikey == 1 ? cy - eh / 2f : eh - (y + bh);
	}

	/** Göstergenin kayıtlı yeri (yoksa şu anki yerinden oluşturulur) */
	public static Ayar.HudYer yerAl(int i, int ew, int eh) {
		Ayar.HudYer h = Ayar.get().hudYer.get(PARCALAR[i]);
		if (h != null) return h;
		int[] s = sinir[i];
		yerKaydet(i, s[0], s[1], s[2], s[3], ew, eh);
		return Ayar.get().hudYer.get(PARCALAR[i]);
	}

	/** Tekerlek: %10 büyüt/küçült (%50 - %200); kenara sabit taraf yerinde kalır */
	public static void olcekDegistir(int i, float fark, int ew, int eh) {
		Ayar.HudYer h = yerAl(i, ew, eh);
		h.olcek = Math.max(0.5f, Math.min(2f, Math.round((h.olcek + fark) * 10f) / 10f));
	}

	/* ---------- Göstergeler ---------- */
	/** Bir göstergeyi (x, y)'ye çizer ya da sadece ölçer; {genişlik, yükseklik} döner */
	private static int[] parca(Ciz g, Font font, Minecraft mc, Ayar a, int i, int x, int y, boolean olc) {
		return switch (i) {
			case 0 -> kutu(g, font, "FPS", fpsYazisi, x, y, yazi, olc);
			case 1 -> {
				int p = ping(mc);
				if (p < 0 && !duzenleme) yield BOS;
				if (p != sonPing) {
					sonPing = p;
					pingYazisi = p < 0 ? "–" : p + Dil.t(" ms");
				}
				yield kutu(g, font, Dil.t("Ping"), pingYazisi, x, y, yazi, olc);
			}
			case 2 -> kutu(g, font, "CPS", cpsYazisi(), x, y, yazi, olc);
			case 3 -> {
				int bx = (int) Math.floor(mc.player.getX());
				int by = (int) Math.floor(mc.player.getY());
				int bz = (int) Math.floor(mc.player.getZ());
				if (bx != sonX || by != sonY || bz != sonZ) {
					sonX = bx;
					sonY = by;
					sonZ = bz;
					xyzYazisi = bx + " " + by + " " + bz;
				}
				yield kutu(g, font, "XYZ", xyzYazisi, x, y, yazi, olc);
			}
			case 4 -> kutu(g, font, Dil.t("Yön"), yon(mc.player.getYRot()), x, y, yazi, olc);
			case 5 -> tuslar(g, font, mc, a, x, y, olc);
			case 6 -> zirh(g, font, mc, x, y, olc);
			case 7 -> iksir(g, font, mc, x, y, olc);
			case 8 -> eldeki(g, font, mc, x, y, olc);
			case 9 -> kutu(g, font, Dil.t("Ok"), String.valueOf(okAdet), x, y, okAdet == 0 ? 0xFFF87171 : yazi, olc);
			case 10 -> kutu(g, font, Dil.t("Totem"), String.valueOf(totemAdet), x, y, totemAdet == 0 ? 0xFFF87171 : yazi, olc);
			case 11 -> kutu(g, font, Dil.t("Hız"), hizEtiketi, x, y, yazi, olc);
			default -> kutu(g, font, Dil.t("Saat"), saat(), x, y, yazi, olc);
		};
	}

	/** Etiketli küçük kutu. olc = sadece ölç, çizme. */
	private static int[] kutu(Ciz g, Font font, String ad, String deger, int x, int y, int renk, boolean olc) {
		int w = font.width(ad) + font.width(deger) + 14;
		if (!olc) {
			if (arka) {
				g.fill(x, y, x + w, y + 13, zemin);
				g.fill(x, y, x + 2, y + 13, vurgu);
			}
			g.text(font, ad, x + 6, y + 3, soluk, !arka);
			g.text(font, deger, x + 10 + font.width(ad), y + 3, renk, !arka);
		}
		return new int[] { w, 13 };
	}

	/* ---------- Tuşlar (CPS fare tuşlarının içinde) ---------- */
	private static final int TUS = 15, ARA = 2;

	private static int[] tuslar(Ciz g, Font font, Minecraft mc, Ayar a, int x, int y, boolean olc) {
		int genis = TUS * 3 + ARA * 2;
		int fareH = a.cps ? 20 : TUS;
		int h = TUS + ARA + TUS + ARA + fareH + ARA + 9;
		if (olc) return new int[] { genis, h };
		int yy = y;
		tus(g, font, "W", mc.options.keyUp, x + TUS + ARA, yy, TUS, TUS, null);
		yy += TUS + ARA;
		tus(g, font, "A", mc.options.keyLeft, x, yy, TUS, TUS, null);
		tus(g, font, "S", mc.options.keyDown, x + TUS + ARA, yy, TUS, TUS, null);
		tus(g, font, "D", mc.options.keyRight, x + (TUS + ARA) * 2, yy, TUS, TUS, null);
		yy += TUS + ARA;
		int yarim = (genis - ARA) / 2;
		tus(g, font, "LMB", mc.options.keyAttack, x, yy, yarim, fareH, a.cps ? solCps + Dil.t(" CPS") : null);
		tus(g, font, "RMB", mc.options.keyUse, x + yarim + ARA, yy, genis - yarim - ARA, fareH, a.cps ? sagCps + Dil.t(" CPS") : null);
		yy += fareH + ARA;
		tus(g, font, "—", mc.options.keyJump, x, yy, genis, 9, null);
		return new int[] { genis, h };
	}

	private static void tus(Ciz g, Font font, String ad, KeyMapping k, int x, int y, int w, int h, String alt) {
		boolean basili = k.isDown() && !duzenleme;
		if (basili) g.fill(x, y, x + w, y + h, vurgu);
		else if (arka) g.fill(x, y, x + w, y + h, zemin);
		else g.outline(x, y, w, h, 0x90FFFFFF);
		int renk = basili ? Ayar.ustYazi(vurgu) : yazi;
		boolean golge = !arka && !basili;
		if (alt == null) {
			g.text(font, ad, x + (w - font.width(ad)) / 2, y + (h - 8) / 2, renk, golge);
			return;
		}
		// Üstte tuş adı, altında küçük CPS
		g.text(font, ad, x + (w - font.width(ad)) / 2, y + 2, renk, golge);
		float o = 0.6f;
		g.pose().pushMatrix();
		g.pose().translate(x + (w - font.width(alt) * o) / 2f, y + 12f);
		g.pose().scale(o, o);
		g.text(font, alt, 0, 0, basili ? renk : soluk, golge);
		g.pose().popMatrix();
	}

	/* ---------- Zırh ---------- */
	private static final EquipmentSlot[] ZIRH = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	private static int[] zirh(Ciz g, Font font, Minecraft mc, int x, int y, boolean olc) {
		int w = 0, h = 0;
		for (EquipmentSlot yuva : ZIRH) {
			ItemStack e = mc.player.getItemBySlot(yuva);
			if (e.isEmpty()) continue;
			String yuzde;
			int renk = yazi;
			if (e.isDamageableItem() && e.getMaxDamage() > 0) {
				int kalan = e.getMaxDamage() - e.getDamageValue();
				int p = Math.round(kalan * 100f / e.getMaxDamage());
				yuzde = p + "%";
				renk = p > 50 ? yazi : p > 20 ? 0xFFFACC15 : 0xFFF87171;
			} else {
				yuzde = "∞";
			}
			int sw = 16 + 4 + font.width(yuzde) + 6;
			if (!olc) esyaSatiri(g, font, e, yuzde, renk, x, y + h, sw);
			w = Math.max(w, sw);
			h += 20;
		}
		if (h == 0 && duzenleme) return kutu(g, font, Dil.t("Zırh"), "100%", x, y, yazi, olc);
		return new int[] { w, Math.max(0, h - 2) };
	}

	private static void esyaSatiri(Ciz g, Font font, ItemStack e, String yazi2, int renk, int x, int y, int sw) {
		if (arka) g.fill(x, y, x + sw, y + 18, zemin);
		g.item(e, x + 1, y + 1);
		g.text(font, yazi2, x + 20, y + 5, renk, !arka);
	}

	/* ---------- İksirler ---------- */
	private static int[] iksir(Ciz g, Font font, Minecraft mc, int x, int y, boolean olc) {
		int w = 0, h = 0;
		for (MobEffectInstance etki : mc.player.getActiveEffects()) {
			String ad = Uyum.etkiAdi(etki);
			if (etki.getAmplifier() > 0) ad += " " + (etki.getAmplifier() + 1);
			String sure = etki.isInfiniteDuration() ? "∞" : sure(etki.getDuration());
			int renk = !etki.isInfiniteDuration() && etki.getDuration() < 200 ? 0xFFFACC15 : yazi;
			w = Math.max(w, kutu(g, font, ad, sure, x, y + h, renk, olc)[0]);
			h += SATIR;
		}
		if (h == 0 && duzenleme) return kutu(g, font, Dil.t("İksir"), "1:30", x, y, yazi, olc);
		return new int[] { w, Math.max(0, h - 2) };
	}

	private static final int SATIR = 15;

	/* ---------- Eşya: eldeki eşya, ok, totem, hız, saat ---------- */
	private static int okAdet = 0, totemAdet = 0;
	private static long sonSayim = 0L;
	private static double sonX2, sonZ2;
	private static long sonHizZamani = 0L;
	private static String hizYazisi = "0.0";
	private static final java.time.format.DateTimeFormatter SAAT = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
	/** Saat ve hız yazıları her karede yeniden oluşturulmasın (bellek temizliği yükü) */
	private static String saatYazisi = "";
	private static long saatZamani = 0L;
	private static String hizEtiketi = "0.0 b/s";

	private static String saat() {
		long s = System.currentTimeMillis();
		if (s - saatZamani >= 1000L) {
			saatZamani = s;
			saatYazisi = java.time.LocalTime.now().format(SAAT);
		}
		return saatYazisi;
	}

	private static void say(Minecraft mc) {
		long simdi = System.currentTimeMillis();
		if (simdi - sonSayim < 250) return;
		sonSayim = simdi;
		int ok = 0, totem = 0;
		var env = mc.player.getInventory();
		for (int i = 0; i < env.getContainerSize(); i++) {
			ItemStack s = env.getItem(i);
			if (s.isEmpty()) continue;
			var it = s.getItem();
			if (it == Items.ARROW || it == Items.SPECTRAL_ARROW || it == Items.TIPPED_ARROW) ok += s.getCount();
			else if (it == Items.TOTEM_OF_UNDYING) totem += s.getCount();
		}
		okAdet = ok;
		totemAdet = totem;
		// Hız: yatay, saniyede kaç blok (yarım saniyelik ortalama)
		if (sonHizZamani == 0L || simdi - sonHizZamani >= 500) {
			double x = mc.player.getX(), z = mc.player.getZ();
			if (sonHizZamani != 0L) {
				double m = Math.sqrt((x - sonX2) * (x - sonX2) + (z - sonZ2) * (z - sonZ2));
				hizYazisi = String.format(java.util.Locale.ROOT, "%.1f", m * 1000.0 / (simdi - sonHizZamani));
				hizEtiketi = hizYazisi + " b/s";
			}
			sonX2 = x;
			sonZ2 = z;
			sonHizZamani = simdi;
		}
	}

	private static int[] eldeki(Ciz g, Font font, Minecraft mc, int x, int y, boolean olc) {
		ItemStack e = mc.player.getMainHandItem();
		if (!e.isEmpty() && e.isDamageableItem() && e.getMaxDamage() > 0) {
			int kalan = e.getMaxDamage() - e.getDamageValue();
			int p = Math.round(kalan * 100f / e.getMaxDamage());
			String yazi2 = kalan + " (" + p + "%)";
			int renk = p > 50 ? yazi : p > 20 ? 0xFFFACC15 : 0xFFF87171;
			int sw = 16 + 4 + font.width(yazi2) + 6;
			if (!olc) esyaSatiri(g, font, e, yazi2, renk, x, y, sw);
			return new int[] { sw, 18 };
		}
		if (duzenleme) return kutu(g, font, Dil.t("Eldeki"), "100%", x, y, yazi, olc);
		return BOS;
	}

	/* ---------- Yardımcılar ---------- */
	private static final String[] YONLER = { Dil.t("Güney"), Dil.t("Güneybatı"), Dil.t("Batı"), Dil.t("Kuzeybatı"), Dil.t("Kuzey"), Dil.t("Kuzeydoğu"), Dil.t("Doğu"), Dil.t("Güneydoğu") };
	private static int sonX = Integer.MIN_VALUE, sonY, sonZ;
	private static String xyzYazisi = "";

	private static String yon(float yaw) {
		float d = ((yaw % 360f) + 360f) % 360f;
		return YONLER[Math.round(d / 45f) & 7];
	}

	private static String sure(int tik) {
		int sn = tik / 20;
		return (sn / 60) + ":" + (sn % 60 < 10 ? "0" : "") + (sn % 60);
	}

	// CPS: saldırı/kullan tuşları her karede okunur, basılma anları son 1 saniyede sayılır
	private static final long[] solTik = new long[64], sagTik = new long[64];
	private static int solSira = 0, sagSira = 0;
	private static boolean solBasili = false, sagBasili = false;
	private static int solCps = 0, sagCps = 0;
	private static int sonSolCps = -1, sonSagCps = -1;
	private static String cpsYazi = "0 | 0";

	private static void tiklamaSay(long simdi) {
		Minecraft mc = Minecraft.getInstance();
		boolean sol = mc.options.keyAttack.isDown();
		boolean sagB = mc.options.keyUse.isDown();
		if (sol && !solBasili) solTik[solSira++ & 63] = simdi;
		if (sagB && !sagBasili) sagTik[sagSira++ & 63] = simdi;
		solBasili = sol;
		sagBasili = sagB;
		solCps = tiklamaSayisi(solTik, simdi);
		sagCps = tiklamaSayisi(sagTik, simdi);
	}

	private static String cpsYazisi() {
		if (solCps != sonSolCps || sagCps != sonSagCps) {
			sonSolCps = solCps;
			sonSagCps = sagCps;
			cpsYazi = solCps + " | " + sagCps;
		}
		return cpsYazi;
	}

	private static int tiklamaSayisi(long[] dizi, long simdi) {
		int n = 0;
		for (long t : dizi) {
			if (t != 0L && simdi - t < 1_000_000_000L) n++;
		}
		return n;
	}

	static int ping(Minecraft mc) {
		try {
			ClientPacketListener baglanti = mc.getConnection();
			if (baglanti == null || mc.isLocalServer()) return -1;
			PlayerInfo bilgi = baglanti.getPlayerInfo(mc.player.getUUID());
			return bilgi == null ? -1 : bilgi.getLatency();
		} catch (Throwable t) {
			return -1;
		}
	}
}
