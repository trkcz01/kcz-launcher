package com.kcz.client.tekrar;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import com.kcz.client.KczClient;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Kamera yolunu videoya çevirme (Replay Mod'daki "render" gibi), kare kare: oyunun saati her karede tam 1/FPS sn
 * ilerletilir (TekrarZamanMixin), kare çizilince ekrandan alınır ve FFmpeg'e verilir. Bilgisayar yavaş da olsa
 * video akıcıdır (sadece hazırlanması uzun sürer). Yazılar (HUD) bu sırada gizlenir; ses videoya girmez.
 *
 * FFmpeg launcher'ın indirdiği (oyun-verileri/ffmpeg) ya da bilgisayarda kurulu olandır; yoksa kareler PNG olarak
 * bir klasöre yazılır. Video kcz-tekrarlar/videolar'a kaydedilir.
 */
public final class TekrarVideo {
	private TekrarVideo() {
	}

	private enum Faz {
		YOK, BEKLE, HAZIRLIK, KAYIT
	}

	private static Faz faz = Faz.YOK;
	/** Seçilen kare hızı (30 / 60) */
	static int fps = 60;
	/** Çıktı boyutu: pencere kadar ya da sabit (pencere görüntüsü doldurularak ölçeklenir, taşan kenar kırpılır) */
	static int boyut = 0;
	static final String[] BOYUT_AD = { "Pencere", "720p", "1080p", "1440p", "4K", "Dikey 1080x1920" };
	private static final int[][] BOYUTLAR = { null, { 1280, 720 }, { 1920, 1080 }, { 2560, 1440 }, { 3840, 2160 }, { 1080, 1920 } };
	/** Kalite: CRF 18 / 23 / 28 */
	static int kalite = 0;
	static final String[] KALITE_AD = { "Yüksek", "Orta", "Küçük dosya" };
	private static final int[] CRF = { 18, 23, 28 };
	private static double sahte;
	private static long hazirlikBas, beklemeBas;
	private static int kare, toplamKare;
	private static long ilkMs, sonMs;
	private static boolean hudGizledik;
	private static Kodlayici kodlayici;
	/** Son hazırlanan video (menüde gösterilir) ve durumu */
	static volatile Path sonVideo;
	static volatile String sonDurum;

	public static boolean aktif() {
		return faz != Faz.YOK;
	}

	/** Hazırlanma oranı (0-1) */
	static float ilerleme() {
		return toplamKare <= 0 ? 0f : Math.min(1f, kare / (float) toplamKare);
	}

	/** Videoyu başlat; olmazsa sebebi */
	static String baslat(Minecraft mc) {
		Oynatici o = Oynatici.aktif();
		if (o == null) return "Tekrar açık değil";
		if (aktif()) return null;
		List<KameraYolu.Nokta> yol = KameraYolu.noktalar();
		if (yol.size() < 2) return Tekrar.t("Önce en az 2 kamera noktası ekle ({tus})").replace("{tus}",
				Tekrar.YOL_NOKTA.getTranslatedKeyMessage().getString());
		ilkMs = yol.get(0).zaman();
		sonMs = yol.get(yol.size() - 1).zaman();
		if (sonMs - ilkMs < 500) return "Kamera yolu çok kısa";
		Path klasor = Kaydedici.klasor().resolve("videolar");
		try {
			Files.createDirectories(klasor);
		} catch (IOException e) {
			return Tekrar.t("Klasör açılamadı: ") + e.getMessage();
		}
		String ad = o.dosya.getFileName().toString();
		if (ad.endsWith(TekrarDosyasi.UZANTI)) ad = ad.substring(0, ad.length() - TekrarDosyasi.UZANTI.length());
		ad = ad + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path ffmpeg = ffmpegBul(mc);
		Path cikti = ffmpeg != null ? klasor.resolve(ad + ".mp4") : klasor.resolve(ad + "-kareler");
		if (ffmpeg == null) {
			try {
				Files.createDirectories(cikti);
			} catch (IOException e) {
				return Tekrar.t("Klasör açılamadı: ") + e.getMessage();
			}
		}
		kodlayici = new Kodlayici(ffmpeg, cikti, fps, BOYUTLAR[Math.max(0, Math.min(boyut, BOYUTLAR.length - 1))], CRF[Math.max(0, Math.min(kalite, 2))]);
		if (mc.gui.screen() != null) mc.gui.setScreen(null);
		o.hizAyarla(1f);
		KameraYolu.oynat(mc);
		kare = 0;
		toplamKare = (int) Math.ceil((sonMs - ilkMs) / 1000.0 * fps) + 1;
		hudGizledik = false;
		if (!mc.gui.hud.isHidden()) {
			mc.gui.hud.toggle();
			hudGizledik = true;
		}
		faz = Faz.BEKLE;
		beklemeBas = System.currentTimeMillis();
		sonDurum = null;
		KczClient.LOG.info("KCZ Tekrar: video başladı ({} fps, {} kare, {}) → {}", fps, toplamKare, ffmpeg != null ? ffmpeg : "FFmpeg yok: PNG", cikti);
		return null;
	}

	/** Esc: videoyu durdur (şimdiye kadarki kısım kaydedilir) */
	static void iptal() {
		if (!aktif()) return;
		bitir(Minecraft.getInstance(), Tekrar.t("Video durduruldu"));
	}

	/**
	 * DeltaTracker.Timer'dan (her karede bir kere oyun, bir kere gerçek zaman). Video yokken gelen zamanı aynen
	 * döndürür.
	 */
	public static long saat(Object timer, long ms, boolean oyun) {
		if (faz == Faz.YOK) return ms;
		Minecraft mc = Minecraft.getInstance();
		if (timer != mc.getDeltaTracker()) return ms;
		if (!oyun) return faz == Faz.BEKLE ? ms : (long) sahte;
		try {
			return saat0(mc, ms);
		} catch (Throwable t) {
			KczClient.LOG.warn("KCZ Tekrar: video hatası", t);
			bitir(mc, Tekrar.t("Video hatası: ") + t);
			return ms;
		}
	}

	private static long saat0(Minecraft mc, long ms) {
		Oynatici o = Oynatici.aktif();
		if (faz == Faz.BEKLE) {
			// Geri sarılırken bağlantı yeniden kurulur (bir an tekrar yok); çok uzarsa vazgeç
			if (System.currentTimeMillis() - beklemeBas > 60_000) {
				bitir(mc, Tekrar.t("Kamera yolu başlamadı"));
				return ms;
			}
			if (o == null) return ms;
		} else if (o == null) {
			bitir(mc, Tekrar.t("Tekrar kapandı"));
			return ms;
		}
		switch (faz) {
			case BEKLE -> {
				// Tekrar ilk noktaya gidiyor (sarılıyor): saat gerçek akar
				if (KameraYolu.oynuyor() && !o.yukleniyor() && mc.player != null) {
					faz = Faz.HAZIRLIK;
					hazirlikBas = System.currentTimeMillis();
					sahte = ms;
					baslik(mc);
					return (long) sahte;
				}
				if (!KameraYolu.bekliyorYaDaOynuyor()) bitir(mc, Tekrar.t("Kamera yolu başlamadı"));
				return ms;
			}
			case HAZIRLIK -> {
				// Saat durur, dünya (chunklar) yerleşsin
				if (System.currentTimeMillis() - hazirlikBas >= 2500) {
					faz = Faz.KAYIT;
					kare = 0;
				}
				baslik(mc);
				return (long) sahte;
			}
			case KAYIT -> {
				// Bir önceki karede çizilen görüntü hâlâ ekranda: al
				yakala(mc, kare);
				kare++;
				if (!KameraYolu.oynuyor()) {
					bitir(mc, null);
					return (long) sahte;
				}
				sahte += 1000.0 / fps;
				baslik(mc);
				return (long) sahte;
			}
			default -> {
				return ms;
			}
		}
	}

	private static void yakala(Minecraft mc, int i) {
		Kodlayici k = kodlayici;
		if (k == null) return;
		k.istendi();
		Screenshot.takeScreenshot(Uyum.anaHedef(mc), img -> k.ekle(i, img));
	}

	private static void baslik(Minecraft mc) {
		String b = faz == Faz.KAYIT ? "KCZ · " + Tekrar.t("Video hazırlanıyor") + " %" + Math.round(ilerleme() * 100) + " (" + kare + "/" + toplamKare + ")"
				: "KCZ · " + Tekrar.t("Video hazırlanıyor") + "…";
		try {
			mc.getWindow().setTitle(b);
		} catch (Throwable ignored) {
		}
	}

	private static void bitir(Minecraft mc, String sebep) {
		if (faz == Faz.YOK) return;
		faz = Faz.YOK;
		if (hudGizledik && mc.gui.hud.isHidden()) mc.gui.hud.toggle();
		hudGizledik = false;
		try {
			mc.updateTitle();
		} catch (Throwable ignored) {
		}
		KameraYolu.durdur(true);
		Kodlayici k = kodlayici;
		kodlayici = null;
		if (k == null) return;
		int n = kare;
		if (sebep != null) Tekrar.bildir(sebep + " · " + Tekrar.t("kaydediliyor…"));
		else Tekrar.bildir(Tekrar.t("Video kaydediliyor…") + " · " + n + " " + Tekrar.t("kare"));
		k.kapat(hata -> mc.execute(() -> {
			sonVideo = k.cikti;
			if (hata != null) {
				sonDurum = Tekrar.t("Video kaydedilemedi: ") + hata;
				Tekrar.bildir(sonDurum);
			} else if (k.ffmpeg == null) {
				sonDurum = Tekrar.t("FFmpeg yok: kareler PNG olarak kaydedildi") + " · " + k.cikti.getFileName();
				Tekrar.bildir(sonDurum);
			} else {
				sonDurum = Tekrar.t("Video hazır") + " · " + k.cikti.getFileName() + " · " + Izleyici.sureYazi(k.yazilan * 1000L / Math.max(1, k.fps));
				Tekrar.bildir(sonDurum);
			}
		}));
	}

	/* ---------- KCZ Editör ---------- */

	/**
	 * Videoyu KCZ Editör'de aç (launcher'ın "Editörde aç"ı ile aynı yol): editör açıksa %LOCALAPPDATA%\KCZ\editor-ac.json'a
	 * yazılır (editör saniyede bir bakar, yeni sekmede açar), kapalıysa video ile başlatılır. Olmazsa sebebi döner.
	 */
	static String editordeAc(Path video) {
		if (video == null || !Files.isRegularFile(video)) return "Önce bir video hazırla";
		String la = System.getenv("LOCALAPPDATA");
		if (la == null || la.isBlank()) return "KCZ Editör bu bilgisayarda bulunamadı";
		Path kok = Path.of(la).resolve("KCZ");
		Path exe = null;
		boolean acik = false;
		try {
			Path son = kok.resolve("editor-son.json");
			if (Files.isRegularFile(son)) {
				var j = com.google.gson.JsonParser.parseString(Files.readString(son)).getAsJsonObject();
				Path e = j.has("exe") ? Path.of(j.get("exe").getAsString()) : null;
				if (e != null && Files.isRegularFile(e)) {
					exe = e;
					acik = j.has("zaman") && Math.abs(System.currentTimeMillis() - j.get("zaman").getAsLong()) < 6000;
				}
			}
			if (exe == null) {
				Path ed = kok.resolve("editor.json");
				if (Files.isRegularFile(ed)) {
					var j = com.google.gson.JsonParser.parseString(Files.readString(ed)).getAsJsonObject();
					Path e = j.has("exe") ? Path.of(j.get("exe").getAsString()) : null;
					if (e != null && Files.isRegularFile(e)) exe = e;
				}
			}
		} catch (Exception e) {
			KczClient.LOG.warn("KCZ Tekrar: editör bilgisi okunamadı: {}", e.toString());
		}
		if (exe == null) return "KCZ Editör bu bilgisayarda bulunamadı";
		String yol = video.toAbsolutePath().toString();
		try {
			if (acik) {
				com.google.gson.JsonObject v = new com.google.gson.JsonObject();
				com.google.gson.JsonArray d = new com.google.gson.JsonArray();
				d.add(yol);
				v.add("dosyalar", d);
				v.addProperty("zaman", System.currentTimeMillis());
				Path gecici = kok.resolve("editor-ac.json.tmp");
				Files.writeString(gecici, v.toString());
				Files.move(gecici, kok.resolve("editor-ac.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} else {
				ProcessBuilder pb = new ProcessBuilder(exe.toString(), yol);
				if (exe.getParent() != null) pb.directory(exe.getParent().toFile());
				pb.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
				pb.start();
			}
		} catch (IOException e) {
			return Tekrar.t("KCZ Editör açılamadı: ") + e.getMessage();
		}
		return null;
	}

	/* ---------- FFmpeg ---------- */

	/** Launcher'ın indirdiği FFmpeg (oyun klasörünün üstlerinde "ffmpeg" klasörü) ya da PATH'teki */
	static Path ffmpegBul(Minecraft mc) {
		boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		String ad = win ? "ffmpeg.exe" : "ffmpeg";
		Path k = mc.gameDirectory.toPath().toAbsolutePath();
		for (int i = 0; i < 5 && k != null; i++, k = k.getParent()) {
			Path p = k.resolve("ffmpeg").resolve(ad);
			if (Files.isRegularFile(p)) return p;
		}
		String yol = System.getenv("PATH");
		if (yol != null) {
			for (String s : yol.split(File.pathSeparator)) {
				try {
					Path p = Path.of(s.trim().replace("\"", "")).resolve(ad);
					if (Files.isRegularFile(p)) return p;
				} catch (Exception ignored) {
				}
			}
		}
		return null;
	}

	/** Kareleri sırayla FFmpeg'e (ya da PNG dosyalarına) yazan iş parçacığı */
	static final class Kodlayici implements Runnable {
		final Path ffmpeg, cikti;
		final int fps, crf;
		/** Sabit çıktı boyutu {g, y} (null: pencere) */
		final int[] hedefBoyut;
		private final LinkedBlockingQueue<Object[]> kuyruk = new LinkedBlockingQueue<>(6);
		private final TreeMap<Integer, NativeImage> sira = new TreeMap<>();
		private volatile boolean kapaniyor;
		private volatile long kapanisZamani;
		private volatile int istenen, gelen;
		private volatile Consumer<String> bitince;
		private Process surec;
		private OutputStream out;
		private byte[] tampon;
		private int w = -1, h = -1, beklenen = 0;
		volatile int yazilan;
		private volatile String hata;

		Kodlayici(Path ffmpeg, Path cikti, int fps, int[] hedefBoyut, int crf) {
			this.ffmpeg = ffmpeg;
			this.cikti = cikti;
			this.fps = fps;
			this.hedefBoyut = hedefBoyut;
			this.crf = crf;
			Thread t = new Thread(this, "KCZ Tekrar video");
			t.setDaemon(true);
			t.start();
		}

		void istendi() {
			istenen++;
		}

		/** Ekran görüntüsü geldi (oyun iş parçacığı); kuyruk doluysa yazıcıyı bekler */
		void ekle(int i, NativeImage img) {
			gelen++;
			if (hata != null) {
				img.close();
				return;
			}
			try {
				if (!kuyruk.offer(new Object[] { i, img }, 30, TimeUnit.SECONDS)) {
					img.close();
					hata = "FFmpeg yetişemedi";
				}
			} catch (InterruptedException e) {
				img.close();
			}
		}

		void kapat(Consumer<String> sonra) {
			bitince = sonra;
			kapanisZamani = System.currentTimeMillis();
			kapaniyor = true;
		}

		@Override
		public void run() {
			try {
				while (true) {
					Object[] x = kuyruk.poll(100, TimeUnit.MILLISECONDS);
					if (x != null) {
						sira.put((Integer) x[0], (NativeImage) x[1]);
						while (sira.containsKey(beklenen)) yaz(sira.remove(beklenen++));
						// Bir kare hiç gelmediyse (çok nadir) takılıp kalma
						if (sira.size() > 4) {
							beklenen = sira.firstKey();
							while (sira.containsKey(beklenen)) yaz(sira.remove(beklenen++));
						}
						continue;
					}
					if (kapaniyor && kuyruk.isEmpty() && (gelen >= istenen || System.currentTimeMillis() - kapanisZamani > 5000)) break;
				}
				for (NativeImage img : sira.values()) yaz(img);
				sira.clear();
			} catch (InterruptedException ignored) {
			}
			String son = hata;
			try {
				if (out != null) out.close();
				if (surec != null && !surec.waitFor(10, TimeUnit.MINUTES)) {
					surec.destroy();
					son = "FFmpeg bitmedi";
				} else if (surec != null && surec.exitValue() != 0 && son == null) {
					son = "FFmpeg hata kodu " + surec.exitValue() + " (videolar/ffmpeg-son.log)";
				}
			} catch (Exception e) {
				if (son == null) son = e.toString();
			}
			if (ffmpeg != null && yazilan == 0 && son == null) son = "Hiç kare alınamadı";
			KczClient.LOG.info("KCZ Tekrar: video bitti, {} kare → {} {}", yazilan, cikti, son != null ? "(" + son + ")" : "");
			Consumer<String> b = bitince;
			if (b != null) b.accept(son);
		}

		private void yaz(NativeImage img) {
			try {
				if (hata != null) return;
				if (w < 0) {
					w = img.getWidth();
					h = img.getHeight();
					if (ffmpeg != null) baslatFfmpeg();
				}
				if (img.getWidth() != w || img.getHeight() != h) {
					hata = "Pencere boyutu değişti";
					return;
				}
				if (ffmpeg != null) {
					if (out == null) return;
					int[] p = img.getPixelsABGR();
					if (tampon == null || tampon.length != p.length * 4) tampon = new byte[p.length * 4];
					// ABGR tamsayı küçük-sonlu yazılınca bayt sırası R, G, B, A olur (FFmpeg "rgba")
					ByteBuffer.wrap(tampon).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(p);
					out.write(tampon);
				} else {
					img.writeToFile(cikti.resolve(String.format(Locale.ROOT, "%06d.png", yazilan)));
				}
				yazilan++;
			} catch (IOException e) {
				hata = "Yazılamadı: " + e.getMessage();
			} finally {
				img.close();
			}
		}

		private void baslatFfmpeg() {
			// Sabit boyut: görüntü hedefi dolduracak kadar ölçeklenir, taşan kenar ortadan kırpılır (dikeyde yanlar)
			String vf = hedefBoyut == null ? "crop=trunc(iw/2)*2:trunc(ih/2)*2"
					: "scale=" + hedefBoyut[0] + ":" + hedefBoyut[1] + ":force_original_aspect_ratio=increase:flags=lanczos,crop=" + hedefBoyut[0] + ":"
							+ hedefBoyut[1];
			List<String> k = new ArrayList<>(List.of(ffmpeg.toString(), "-y", "-hide_banner", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
					"-s", w + "x" + h, "-r", String.valueOf(fps), "-i", "-", "-vf", vf, "-c:v", "libx264", "-preset", "medium", "-crf", String.valueOf(crf),
					"-pix_fmt", "yuv420p", "-movflags", "+faststart", cikti.toString()));
			try {
				ProcessBuilder pb = new ProcessBuilder(k);
				pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
				pb.redirectError(cikti.resolveSibling("ffmpeg-son.log").toFile());
				surec = pb.start();
				out = new BufferedOutputStream(surec.getOutputStream(), 1 << 20);
			} catch (IOException e) {
				hata = "FFmpeg açılamadı: " + e.getMessage();
			}
		}
	}
}
