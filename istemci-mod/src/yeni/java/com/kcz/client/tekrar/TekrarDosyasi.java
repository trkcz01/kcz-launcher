package com.kcz.client.tekrar;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.KczClient;

/**
 * .kcztekrar dosya biçimi: "KCZT" + sürüm (int), sonra sıkıştırılmış (deflate) girdiler:
 * [tür: 1 bayt][zaman: varlong ms][uzunluk: varint][veri]. Yazma ayrı bir iş parçacığında olur
 * (oyunun ana döngüsü diske hiç beklemez); 1 sn'de bir diske boşaltılır, oyun çökse de dosya okunur.
 */
public final class TekrarDosyasi {
	private TekrarDosyasi() {
	}

	public static final String UZANTI = ".kcztekrar";
	static final int SURUM = 1;

	/** Ayar (configuration) aşaması paketi: kayıtlar, etiketler (her girişte / sunucu değişince) */
	public static final byte AYAR = 1;
	/** Oyun (play) paketi: sunucudan geldiği gibi ham bayt */
	public static final byte OYUN = 2;
	/** Bilgi (JSON): sürüm, oyuncu, sunucu, tarih — dosyanın ilk girdisi */
	public static final byte BILGI = 3;
	/** İzleyicinin başlayacağı an (anlık görüntü yerleştikten sonra) */
	public static final byte BASLANGIC = 4;
	/** Anlık görüntünün başı ve sonu (halka kaydında sonraki bölümlerin görüntüsü atlanır) */
	public static final byte ANLIK_BASI = 5;
	public static final byte ANLIK_SONU = 6;
	/** Zaman çizelgesi işareti (JSON: tur = hasar / olum / isaret) */
	public static final byte OLAY = 7;

	public record Girdi(byte tur, long zaman, byte[] veri) {
	}

	/* ---------- Okuma ---------- */
	public record Icerik(JsonObject bilgi, List<Girdi> girdiler, long baslangic, long son) {
	}

	/** Bütün dosyayı belleğe okur (yarım kalmış dosyada okunabildiği kadar) */
	public static Icerik oku(Path p) throws IOException {
		List<Girdi> l = new ArrayList<>();
		JsonObject bilgi = new JsonObject();
		long baslangic = -1, son = 0;
		try (InputStream ham = new BufferedInputStream(Files.newInputStream(p))) {
			DataInputStream bas = new DataInputStream(ham);
			byte[] sihir = new byte[4];
			bas.readFully(sihir);
			if (!"KCZT".equals(new String(sihir, StandardCharsets.US_ASCII))) throw new IOException("KCZ tekrar dosyası değil");
			int surum = bas.readInt();
			if (surum > SURUM) throw new IOException("Daha yeni bir KCZ sürümüyle kaydedilmiş");
			DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(ham), 1 << 16));
			while (true) {
				Girdi g;
				try {
					g = girdiOku(in);
				} catch (EOFException e) {
					break;
				} catch (IOException e) {
					// Yarım kalmış (oyun çöktü / hâlâ yazılıyor): okunan kadarı geçerli
					break;
				}
				if (g.tur() == BILGI) {
					try {
						bilgi = JsonParser.parseString(new String(g.veri(), StandardCharsets.UTF_8)).getAsJsonObject();
					} catch (Exception ignored) {
					}
				} else if (g.tur() == BASLANGIC && baslangic < 0) {
					baslangic = g.zaman();
				}
				son = Math.max(son, g.zaman());
				l.add(g);
			}
		}
		if (baslangic < 0) baslangic = l.isEmpty() ? 0 : l.get(0).zaman();
		return new Icerik(bilgi, l, baslangic, son);
	}

	/**
	 * Sadece bilgi girdisi ve süre (liste ekranı için; bütün paketleri belleğe almaz). F7 işaretlerinin sayısı
	 * bilgiye "_isaret" olarak eklenir.
	 */
	public static Icerik ozet(Path p) {
		JsonObject bilgi = new JsonObject();
		long baslangic = -1, son = 0;
		int isaret = 0;
		try (InputStream ham = new BufferedInputStream(Files.newInputStream(p))) {
			DataInputStream bas = new DataInputStream(ham);
			bas.readFully(new byte[4]);
			bas.readInt();
			DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(ham), 1 << 16));
			while (true) {
				byte tur = in.readByte();
				long zaman = varLongOku(in);
				int n = varIntOku(in);
				if (tur == BILGI) {
					byte[] v = new byte[n];
					in.readFully(v);
					try {
						bilgi = JsonParser.parseString(new String(v, StandardCharsets.UTF_8)).getAsJsonObject();
					} catch (Exception ignored) {
					}
				} else if (tur == OLAY && n < 512) {
					byte[] v = new byte[n];
					in.readFully(v);
					if (new String(v, StandardCharsets.UTF_8).contains("\"isaret\"")) isaret++;
				} else {
					in.skipNBytes(n);
				}
				if (tur == BASLANGIC && baslangic < 0) baslangic = zaman;
				son = Math.max(son, zaman);
			}
		} catch (IOException ignored) {
			// Dosya sonu ya da yarım dosya
		}
		if (isaret > 0) bilgi.addProperty("_isaret", isaret);
		return new Icerik(bilgi, List.of(), Math.max(0, baslangic), son);
	}

	static Girdi girdiOku(DataInputStream in) throws IOException {
		byte tur = in.readByte();
		long zaman = varLongOku(in);
		int n = varIntOku(in);
		if (n < 0 || n > 64 << 20) throw new IOException("Bozuk girdi");
		byte[] v = new byte[n];
		in.readFully(v);
		return new Girdi(tur, zaman, v);
	}

	static int varIntOku(DataInputStream in) throws IOException {
		int s = 0, k = 0;
		while (true) {
			int b = in.readUnsignedByte();
			s |= (b & 0x7F) << k;
			if ((b & 0x80) == 0) return s;
			k += 7;
			if (k > 35) throw new IOException("VarInt çok uzun");
		}
	}

	static long varLongOku(DataInputStream in) throws IOException {
		long s = 0;
		int k = 0;
		while (true) {
			int b = in.readUnsignedByte();
			s |= (long) (b & 0x7F) << k;
			if ((b & 0x80) == 0) return s;
			k += 7;
			if (k > 70) throw new IOException("VarLong çok uzun");
		}
	}

	static void varIntYaz(DataOutputStream o, int v) throws IOException {
		while ((v & ~0x7F) != 0) {
			o.writeByte((v & 0x7F) | 0x80);
			v >>>= 7;
		}
		o.writeByte(v);
	}

	static void varLongYaz(DataOutputStream o, long v) throws IOException {
		while ((v & ~0x7FL) != 0) {
			o.writeByte((int) (v & 0x7F) | 0x80);
			v >>>= 7;
		}
		o.writeByte((int) v);
	}

	/* ---------- Yazma ---------- */
	private static final ScheduledExecutorService YAZICI = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "KCZ Tekrar yazıcı");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	private static final List<Yazici> ACIK = new CopyOnWriteArrayList<>();

	static {
		YAZICI.scheduleWithFixedDelay(TekrarDosyasi::hepsiniBosalt, 100, 100, TimeUnit.MILLISECONDS);
	}

	private static void hepsiniBosalt() {
		for (Yazici y : ACIK) y.bosalt(false);
	}

	/** Bir dosyaya sırayla yazar. ekle() her iş parçacığından çağrılabilir; diske yazma YAZICI'da. */
	public static final class Yazici {
		public final Path yol;
		private final ConcurrentLinkedQueue<Girdi> kuyruk = new ConcurrentLinkedQueue<>();
		private DataOutputStream out;
		private DeflaterOutputStream sikistir;
		private OutputStream dosya;
		private long sonBosaltma = 0L;
		private volatile boolean kapandi;
		private volatile long boyut;
		public final long acilis = System.currentTimeMillis();

		public Yazici(Path yol) throws IOException {
			this.yol = yol;
			Files.createDirectories(yol.getParent());
			dosya = new BufferedOutputStream(Files.newOutputStream(yol), 1 << 16);
			DataOutputStream bas = new DataOutputStream(dosya);
			bas.writeBytes("KCZT");
			bas.writeInt(SURUM);
			sikistir = new DeflaterOutputStream(dosya, new Deflater(5), 1 << 16, true);
			out = new DataOutputStream(sikistir);
			ACIK.add(this);
		}

		public void ekle(Girdi g) {
			if (!kapandi) kuyruk.add(g);
		}

		public long boyut() {
			return boyut;
		}

		/** Kuyruktakileri yaz; 1 sn'de bir (ya da zorla) diske boşalt */
		synchronized void bosalt(boolean zorla) {
			if (out == null) return;
			try {
				Girdi g;
				while ((g = kuyruk.poll()) != null) {
					out.writeByte(g.tur());
					varLongYaz(out, g.zaman());
					varIntYaz(out, g.veri().length);
					out.write(g.veri());
					boyut += g.veri().length + 6;
				}
				long simdi = System.currentTimeMillis();
				if (zorla || simdi - sonBosaltma > 1000) {
					out.flush();
					sikistir.flush();
					dosya.flush();
					sonBosaltma = simdi;
				}
			} catch (IOException e) {
				KczClient.LOG.warn("Tekrar yazılamadı ({}): {}", yol.getFileName(), e.toString());
				kapat0();
			}
		}

		/** Bekleyen her şeyi diske yaz (dosya açık kalır); YAZICI'da çalışır ve bitmesini bekler */
		public void esitle() {
			try {
				YAZICI.submit(() -> bosalt(true)).get(10, TimeUnit.SECONDS);
			} catch (Exception e) {
				KczClient.LOG.warn("Tekrar eşitlenemedi: {}", e.toString());
			}
		}

		/** Kalanı yaz ve kapat (arka planda); bittiğinde sonra çalışır */
		public void kapat(Runnable sonra) {
			kapandi = true;
			YAZICI.execute(() -> {
				bosalt(true);
				kapat0();
				if (sonra != null) sonra.run();
			});
		}

		private synchronized void kapat0() {
			ACIK.remove(this);
			kapandi = true;
			try {
				if (out != null) {
					out.flush();
					sikistir.finish();
					dosya.close();
				}
			} catch (IOException ignored) {
			}
			out = null;
		}
	}

	/** Arka plan işi (dosya birleştirme, silme): yazıcıyla aynı sırada çalışır */
	static void arkaPlanda(Runnable r) {
		YAZICI.execute(r);
	}
}
