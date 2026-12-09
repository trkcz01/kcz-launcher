package com.kcz.client.tekrar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.kcz.client.KczClient;
import com.kcz.client.surum.Uyum;
import com.mojang.blaze3d.platform.NativeImage;
import com.kcz.client.tekrar.TekrarDosyasi.Girdi;
import com.kcz.client.tekrar.mixin.BaglantiErisim;
import com.kcz.client.tekrar.mixin.CozucuErisim;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundleDelimiterPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Kayıt: sunucudan gelen paketler Netty kanalında çözülmeden (ham bayt) kopyalanır; kendi karakterinin
 * hareketi (sunucu sana geri göndermez) her tik ayrıca yazılır.
 *
 * Kayıt yokken kanalda hiçbir şey takılı değildir. Tek istisna ayar aşaması (girişte / sunucu değişince,
 * birkaç düzine paket): kayıt ortadan başlarsa izleyici kayıtları (registries) bilsin diye saklanır.
 */
public final class Kaydedici {
	private Kaydedici() {
	}

	static final String AD = "kcz_tekrar";
	private static final DateTimeFormatter DOSYA_ADI = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	/** Son ayar aşamasının çerçeveleri (kayıt başlarken dosyanın başına yazılır) */
	private static volatile List<byte[]> ayarCerceveleri = new ArrayList<>();
	private static final List<Oturum> OTURUMLAR = new CopyOnWriteArrayList<>();
	/** Paket demeti ayırıcısının baytları: kaydedilmez (izleyicide her paket tek tek işlenir) */
	private static volatile byte[] ayrac;
	/** Kaydın zaman tabanı (ms); bütün oturumlar aynı saati kullanır */
	private static final long TABAN = System.nanoTime();

	static long simdi() {
		return (System.nanoTime() - TABAN) / 1_000_000L;
	}

	public static Path klasor() {
		return Minecraft.getInstance().gameDirectory.toPath().resolve("kcz-tekrarlar");
	}

	/* ---------- Kanal: yakalayıcıyı tak / sök ---------- */

	static Channel kanal(Connection c) {
		return c == null ? null : ((BaglantiErisim) c).kcz$kanal();
	}

	/** Çözücünün hemen önüne takar (sıkıştırma çözülmüş, şifre açılmış çerçeveler) */
	static void tak(Channel ch) {
		if (ch == null || !ch.isOpen()) return;
		Runnable is = () -> {
			if (ch.pipeline().get(AD) != null) return;
			String hedef = ch.pipeline().get("decoder") != null ? "decoder" : ch.pipeline().get("inbound_config") != null ? "inbound_config" : null;
			if (hedef != null) ch.pipeline().addBefore(hedef, AD, new Yakalayici());
		};
		if (ch.eventLoop().inEventLoop()) is.run();
		else ch.eventLoop().execute(is);
	}

	static void sok(Channel ch) {
		if (ch == null) return;
		Runnable is = () -> {
			if (ch.pipeline().get(AD) != null) ch.pipeline().remove(AD);
		};
		if (ch.eventLoop().inEventLoop()) is.run();
		else ch.eventLoop().execute(is);
	}

	/** Ayar aşaması başladı (giriş ya da sunucu değişimi): yeni ayar çerçeveleri toplanacak */
	static void ayarBasladi(Connection c) {
		ayarCerceveleri = new ArrayList<>();
		tak(kanal(c));
	}

	/** Ayar aşaması bitti: kayıt yoksa yakalayıcı söküldü (oyunda kanalda hiçbir şey kalmaz) */
	static void ayarBitti(Connection c) {
		if (OTURUMLAR.isEmpty()) sok(kanal(c));
	}

	/** Netty kanalındaki ham çerçeve yakalayıcı (Netty iş parçacığında çalışır) */
	static final class Yakalayici extends ChannelInboundHandlerAdapter {
		@Override
		public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
			// Kayıttaki bir hata bağlantıyı asla koparmasın: paket her durumda oyuna geçer
			try {
				if (msg instanceof ByteBuf b && b.isReadable()) {
					ConnectionProtocol p = protokol(ctx);
					if (p == ConnectionProtocol.CONFIGURATION || p == ConnectionProtocol.PLAY) {
						byte[] d = new byte[b.readableBytes()];
						b.getBytes(b.readerIndex(), d);
						cerceve(p, d);
					}
				}
			} catch (Throwable t) {
				if (hataSayisi++ < 5) KczClient.LOG.warn("KCZ Tekrar: paket kaydedilemedi: {}", t.toString());
			}
			ctx.fireChannelRead(msg);
		}

		private static int hataSayisi;

		private static ConnectionProtocol protokol(ChannelHandlerContext ctx) {
			ChannelHandler h = ctx.pipeline().get("decoder");
			return h instanceof PacketDecoder<?> pd ? ((CozucuErisim) (Object) pd).kcz$protokol().id() : null;
		}
	}

	private static void cerceve(ConnectionProtocol p, byte[] d) {
		if (p == ConnectionProtocol.CONFIGURATION) {
			List<byte[]> l = ayarCerceveleri;
			synchronized (l) {
				l.add(d);
			}
			for (Oturum o : OTURUMLAR) o.ekle(TekrarDosyasi.AYAR, simdi(), d);
			return;
		}
		byte[] a = ayrac;
		if (a != null && d.length == a.length && Arrays.equals(d, a)) return;
		if (OTURUMLAR.isEmpty()) return;
		long t = simdi();
		for (Oturum o : OTURUMLAR) o.ekle(TekrarDosyasi.OYUN, t, d);
	}

	/* ---------- Paket → bayt (anlık görüntü ve kendi karakterin) ---------- */
	private static RegistryAccess kodlayiciKayit;
	private static ProtocolInfo<ClientGamePacketListener> kodlayici;

	private static ProtocolInfo<ClientGamePacketListener> kodlayici(ClientPacketListener c) {
		if (kodlayici == null || kodlayiciKayit != c.registryAccess()) {
			kodlayiciKayit = c.registryAccess();
			kodlayici = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(c.registryAccess()));
			byte[] a = kodla(kodlayici, new ClientboundBundleDelimiterPacket());
			if (a != null) ayrac = a;
		}
		return kodlayici;
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static byte[] kodla(ProtocolInfo<ClientGamePacketListener> k, Packet<?> paket) {
		ByteBuf b = Unpooled.buffer(256);
		try {
			k.codec().encode(b, (Packet) paket);
			byte[] d = new byte[b.readableBytes()];
			b.readBytes(d);
			return d;
		} catch (Throwable t) {
			PacketType<?> tur = paket.type();
			KczClient.LOG.debug("KCZ Tekrar: {} yazılamadı: {}", tur, t.toString());
			return null;
		} finally {
			b.release();
		}
	}

	/** Paketleri çerçeveye çevirip bütün kayıtlara ekler (ana iş parçacığı) */
	private static void yayinla(ClientPacketListener c, List<? extends Packet<?>> paketler) {
		if (OTURUMLAR.isEmpty() || paketler.isEmpty()) return;
		ProtocolInfo<ClientGamePacketListener> k = kodlayici(c);
		long t = simdi();
		for (Packet<?> p : paketler) {
			byte[] d = kodla(k, p);
			if (d != null) for (Oturum o : OTURUMLAR) o.ekle(TekrarDosyasi.OYUN, t, d);
		}
	}

	/* ---------- Oturumlar ---------- */

	/** Elle kayıt (F7) ya da otomatik kayıt */
	static volatile Oturum elle;
	/** Son X dakika (sürekli, halka) */
	static volatile Oturum halka;

	public static boolean kayitta() {
		return elle != null;
	}

	/** Şu anki kayıt otomatik mi (dünyaya girince kendiliğinden başlayan) */
	public static boolean otomatikte() {
		Oturum o = elle;
		return o != null && o.oto;
	}

	/** Elle (ya da otomatik) kaydın dosyası */
	static Path elleYol() {
		Oturum o = elle;
		if (o == null) return null;
		synchronized (o) {
			return o.bolum != null ? o.bolum.yol : o.yeniBolum != null ? o.yeniBolum.yol : null;
		}
	}

	public static boolean halkada() {
		return halka != null;
	}

	/** Elle kaydın süresi (ms) */
	public static long elleSure() {
		Oturum o = elle;
		return o == null ? 0 : simdi() - o.baslangic;
	}

	public static long elleBoyut() {
		Oturum o = elle;
		return o == null || o.bolum == null ? 0 : o.bolum.boyut();
	}

	/** Bir kayıt: elle tek dosya, halka ise dönen geçici bölümler */
	static final class Oturum {
		final boolean halkaMi;
		/** Otomatik kayıt (dosya adı "Oto-" ile başlar; sınır aşınca en eskisi silinir) */
		final boolean oto;
		final long baslangic = simdi();
		/** Yazılan bölüm */
		TekrarDosyasi.Yazici bolum;
		long bolumBasi;
		/** Anlık görüntüsü bekleyen bölüm (beklerken gelen paketler bekleyen'de) */
		TekrarDosyasi.Yazici yeniBolum;
		final List<Girdi> bekleyen = new ArrayList<>();
		/** Halka: kapanmış eski bölümler (en eski başta) ve başlangıç zamanları */
		final ArrayDeque<Object[]> eskiler = new ArrayDeque<>();
		boolean bitti;

		Oturum(boolean halkaMi, boolean oto) {
			this.halkaMi = halkaMi;
			this.oto = oto;
		}

		synchronized void ekle(byte tur, long t, byte[] d) {
			if (bitti) return;
			Girdi g = new Girdi(tur, t, d);
			if (yeniBolum != null) {
				bekleyen.add(g);
				return;
			}
			if (bolum != null) bolum.ekle(g);
		}

		synchronized boolean bekliyor() {
			return yeniBolum != null;
		}
	}

	/** Otomatik kayıtların dosya adı öneki; adı değiştirilen kayıt artık otomatik sayılmaz (silinmez) */
	static final String OTO_ONEK = "Oto-";
	/** Bundan kısa otomatik kayıt tutulmaz (girip hemen çıkma) */
	static final long OTO_EN_AZ_MS = 15_000L;

	private static Path yeniDosya(boolean gecici, boolean oto) {
		String ad = (oto ? OTO_ONEK : "Tekrar-") + LocalDateTime.now().format(DOSYA_ADI);
		if (gecici) return klasor().resolve(".gecici").resolve(ad + "-" + Long.toHexString(System.nanoTime()) + TekrarDosyasi.UZANTI);
		Path p = klasor().resolve(ad + TekrarDosyasi.UZANTI);
		for (int i = 2; Files.exists(p); i++) p = klasor().resolve(ad + "-" + i + TekrarDosyasi.UZANTI);
		return p;
	}

	/** Elle kaydı başlat; başarısızsa sebebini döndürür */
	static String elleBaslat(Minecraft mc) {
		return elleBaslat(mc, false);
	}

	/** Kaydı başlat (oto: dünyaya girince kendiliğinden); başarısızsa sebebini döndürür */
	static String elleBaslat(Minecraft mc, boolean oto) {
		if (elle != null) return null;
		if (oto) TekrarDosyasi.arkaPlanda(Kaydedici::sinirTemizle);
		Oturum o = new Oturum(false, oto);
		Path yol = yeniDosya(false, oto);
		String hata = bolumBaslat(mc, o, yol);
		if (hata == null) {
			elle = o;
			// Listede görünecek küçük resim: dünya oturunca
			kapakIste(yol, 5_000L);
		}
		return hata;
	}

	/** Elle kaydı bitir; dosya yolu (bittiğinde bildirilir). Çok kısa otomatik kayıt silinir (null döner). */
	static Path elleBitir(Runnable sonra) {
		Oturum o = elle;
		elle = null;
		if (o == null) return null;
		Path yol;
		synchronized (o) {
			yol = o.bolum != null ? o.bolum.yol : o.yeniBolum != null ? o.yeniBolum.yol : null;
		}
		if (o.oto && simdi() - o.baslangic < OTO_EN_AZ_MS) {
			Path y = yol;
			bitir(o, () -> {
				if (y != null) {
					sil(y);
					sil(kapakYolu(y));
				}
			});
			if (kapakBekleyen != null && kapakBekleyen.equals(yol)) kapakBekleyen = null;
			return null;
		}
		bitir(o, o.oto ? () -> {
			sinirTemizle();
			if (sonra != null) sonra.run();
		} : sonra);
		return yol;
	}

	static String halkaBaslat(Minecraft mc) {
		if (halka != null) return null;
		Oturum o = new Oturum(true, false);
		String hata = bolumBaslat(mc, o, yeniDosya(true, false));
		if (hata == null) halka = o;
		return hata;
	}

	static void halkaBitir() {
		Oturum o = halka;
		halka = null;
		if (o == null) return;
		bitir(o, () -> {
			synchronized (o) {
				for (Object[] e : o.eskiler) sil((Path) e[0]);
				o.eskiler.clear();
				if (o.bolum != null) sil(o.bolum.yol);
			}
		});
	}

	private static void bitir(Oturum o, Runnable sonra) {
		TekrarDosyasi.Yazici b, y;
		synchronized (o) {
			o.bitti = true;
			b = o.bolum;
			y = o.yeniBolum;
			o.yeniBolum = null;
			o.bekleyen.clear();
		}
		OTURUMLAR.remove(o);
		if (y != null) {
			y.kapat(null);
			sil(y.yol);
		}
		if (b != null) b.kapat(sonra);
		else if (sonra != null) sonra.run();
		if (OTURUMLAR.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.getConnection() != null) sok(kanal(mc.getConnection().getConnection()));
		}
	}

	static void sil(Path p) {
		TekrarDosyasi.arkaPlanda(() -> {
			try {
				Files.deleteIfExists(p);
			} catch (IOException ignored) {
			}
		});
	}

	/**
	 * Yeni bölüm: Netty'de yakalayıcı takılır ve o andan sonraki paketler bekletilir; aynı anda ana iş
	 * parçacığının paket kuyruğuna işaret konur. İşaret işlendiğinde dünya tam o anki hâlindedir:
	 * anlık görüntü yazılır, sonra bekletilenler (bir paket bile kaçmaz, iki kere de yazılmaz).
	 */
	private static String bolumBaslat(Minecraft mc, Oturum o, Path yol) {
		ClientPacketListener c = mc.getConnection();
		if (c == null || mc.level == null || mc.player == null) return "Önce dünyaya gir";
		if (Oynatici.aktif() != null) return "Tekrar izlerken kayıt olmaz";
		Channel ch = kanal(c.getConnection());
		if (ch == null || !ch.isOpen()) return "Bağlantı yok";
		TekrarDosyasi.Yazici y;
		try {
			y = new TekrarDosyasi.Yazici(yol);
		} catch (IOException e) {
			return "Dosya açılamadı: " + e.getMessage();
		}
		kodlayici(c);
		synchronized (o) {
			o.yeniBolum = y;
		}
		if (!OTURUMLAR.contains(o)) OTURUMLAR.add(o);
		ch.eventLoop().execute(() -> {
			if (ch.pipeline().get(AD) == null) {
				String hedef = ch.pipeline().get("decoder") != null ? "decoder" : null;
				if (hedef != null) ch.pipeline().addBefore(hedef, AD, new Yakalayici());
			}
			// Bu noktadan önce çözülen her paket ana kuyruğa girmiştir; işaret onların arkasına
			try {
				mc.packetProcessor().scheduleIfPossible(c, new IsaretPaketi(o));
			} catch (Exception e) {
				KczClient.LOG.warn("KCZ Tekrar: işaret konamadı: {}", e.toString());
			}
		});
		return null;
	}

	/** Ana kuyrukta sırası gelince anlık görüntüyü yazar */
	static void isaretGeldi(Oturum o) {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener c = mc.getConnection();
		TekrarDosyasi.Yazici y;
		synchronized (o) {
			y = o.yeniBolum;
		}
		if (y == null || o.bitti || c == null) return;
		long t0 = simdi();
		List<Packet<? super ClientGamePacketListener>> anlik = AnlikGoruntu.olustur(mc);
		ProtocolInfo<ClientGamePacketListener> k = kodlayici(c);
		List<Girdi> basi = new ArrayList<>(anlik.size() + 64);
		basi.add(new Girdi(TekrarDosyasi.BILGI, t0, bilgi(mc, o).toString().getBytes(StandardCharsets.UTF_8)));
		List<byte[]> ayar = ayarCerceveleri;
		synchronized (ayar) {
			for (byte[] d : ayar) basi.add(new Girdi(TekrarDosyasi.AYAR, t0, d));
		}
		basi.add(new Girdi(TekrarDosyasi.ANLIK_BASI, t0, new byte[0]));
		for (Packet<?> p : anlik) {
			byte[] d = kodla(k, p);
			if (d != null) basi.add(new Girdi(TekrarDosyasi.OYUN, t0, d));
		}
		basi.add(new Girdi(TekrarDosyasi.ANLIK_SONU, t0, new byte[0]));
		// İzleyici dünyanın oturması için 1 sn sonradan başlar (ilk saniye hızlıca sarılır)
		basi.add(new Girdi(TekrarDosyasi.BASLANGIC, t0 + 1000, new byte[0]));
		kendiDurum = null;
		synchronized (o) {
			if (o.yeniBolum != y) return;
			for (Girdi g : basi) y.ekle(g);
			for (Girdi g : o.bekleyen) y.ekle(g);
			o.bekleyen.clear();
			if (o.bolum != null) {
				TekrarDosyasi.Yazici eski = o.bolum;
				o.eskiler.addLast(new Object[] { eski.yol, o.bolumBasi });
				eski.kapat(null);
			}
			o.bolum = y;
			o.bolumBasi = t0;
			o.yeniBolum = null;
		}
		KczClient.LOG.info("KCZ Tekrar: bölüm başladı {} ({} ms)", y.yol.getFileName(), simdi() - t0);
	}

	private static JsonObject bilgi(Minecraft mc, Oturum o) {
		JsonObject j = new JsonObject();
		if (o.oto) j.addProperty("otomatik", true);
		j.addProperty("surum", SharedConstants.getCurrentVersion().name());
		j.addProperty("oyuncu", mc.getUser().getName());
		j.addProperty("tarih", System.currentTimeMillis());
		var s = mc.getCurrentServer();
		j.addProperty("sunucu", s != null ? s.name : mc.getSingleplayerServer() != null ? "Tek oyunculu" : "");
		if (mc.level != null) j.addProperty("boyut", mc.level.dimension().identifier().toString());
		return j;
	}

	/* ---------- Her tik: kendi karakterin, halka bölümleri ---------- */
	private static final class KendiDurum {
		LocalPlayer oyuncu;
		int id;
		double x, y, z;
		float yRot, xRot, bas;
		boolean yerde;
		final ItemStack[] esya = new ItemStack[EquipmentSlot.values().length];
		Object sallama;
		boolean olu;
		int hasar;
	}

	private static KendiDurum kendiDurum;
	private static int halkaSayac = 0;

	static void tik(Minecraft mc) {
		if (OTURUMLAR.isEmpty()) return;
		ClientPacketListener c = mc.getConnection();
		LocalPlayer p = mc.player;
		if (c == null || p == null || mc.level == null) return;
		halkaTik(mc);
		List<Packet<? super ClientGamePacketListener>> l = new ArrayList<>(4);
		KendiDurum d = kendiDurum;
		if (d == null || d.oyuncu != p || d.id != p.getId()) {
			// Yeni karakter (giriş, ölüp doğma, boyut değişimi): izleyicide yeniden eklenir
			d = new KendiDurum();
			d.oyuncu = p;
			d.id = p.getId();
			if (kendiDurum != null) AnlikGoruntu.kendin(p, l);
			kendiDurum = d;
			for (EquipmentSlot s : EquipmentSlot.values()) d.esya[s.ordinal()] = p.getItemBySlot(s).copy();
			d.x = p.getX();
			d.y = p.getY();
			d.z = p.getZ();
			d.sallama = TekrarSurum.sallama(p);
		}
		if (p.getX() != d.x || p.getY() != d.y || p.getZ() != d.z || p.getYRot() != d.yRot || p.getXRot() != d.xRot || p.onGround() != d.yerde) {
			l.add(ClientboundEntityPositionSyncPacket.of(p));
			d.x = p.getX();
			d.y = p.getY();
			d.z = p.getZ();
			d.yRot = p.getYRot();
			d.xRot = p.getXRot();
			d.yerde = p.onGround();
		}
		if (p.getYHeadRot() != d.bas) {
			l.add(new ClientboundRotateHeadPacket(p, (byte) Mth.packDegrees(p.getYHeadRot())));
			d.bas = p.getYHeadRot();
		}
		List<com.mojang.datafixers.util.Pair<EquipmentSlot, ItemStack>> degisen = null;
		for (EquipmentSlot s : EquipmentSlot.values()) {
			ItemStack i = p.getItemBySlot(s);
			if (!ItemStack.matches(i, d.esya[s.ordinal()])) {
				if (degisen == null) degisen = new ArrayList<>();
				degisen.add(com.mojang.datafixers.util.Pair.of(s, i.copy()));
				d.esya[s.ordinal()] = i.copy();
			}
		}
		if (degisen != null) l.add(new ClientboundSetEquipmentPacket(p.getId(), degisen));
		Object s = TekrarSurum.sallama(p);
		Packet<? super ClientGamePacketListener> sp = TekrarSurum.sallamaPaketi(p, d.sallama, s);
		if (sp != null) l.add(sp);
		d.sallama = s;
		yayinla(c, l);
		// Zaman çizelgesi işaretleri: hasar ve ölüm
		if (p.hurtTime > d.hasar && p.hurtTime > 0) olay("hasar");
		d.hasar = p.hurtTime;
		boolean olu = p.isDeadOrDying();
		if (olu && !d.olu) olay("olum");
		d.olu = olu;
	}

	/** Zaman çizelgesine işaret (izleyicide çubuğun üstünde görünür) */
	static void olay(String tur) {
		if (OTURUMLAR.isEmpty()) return;
		JsonObject j = new JsonObject();
		j.addProperty("tur", tur);
		byte[] d = j.toString().getBytes(StandardCharsets.UTF_8);
		long t = simdi();
		for (Oturum o : OTURUMLAR) o.ekle(TekrarDosyasi.OLAY, t, d);
	}

	/* ---------- Halka (son X dk): her 2 dk yeni bölüm, eskiler silinir ---------- */
	static final long BOLUM_MS = 120_000L;

	/** Geriye kaç dakika tutulsun (2 / 5 / 10) */
	static int geriDakika() {
		int d = Tekrar.ayar().tekrarDakika;
		return d <= 2 ? 2 : d >= 10 ? 10 : 5;
	}

	private static void halkaTik(Minecraft mc) {
		Oturum o = halka;
		if (o == null || ++halkaSayac % 20 != 0) return;
		long t = simdi();
		long gerekli = geriDakika() * 60_000L;
		synchronized (o) {
			// Artık gerekmeyen eski bölüm: ondan sonraki bölüm bile istenen süreden önce başladıysa silinir
			while (!o.eskiler.isEmpty()) {
				long sonrakiBasi = o.eskiler.size() >= 2 ? (Long) o.eskiler.stream().skip(1).findFirst().orElseThrow()[1] : o.bolumBasi;
				if (t - sonrakiBasi >= gerekli) sil((Path) o.eskiler.pollFirst()[0]);
				else break;
			}
		}
		if (!o.bekliyor() && t - o.bolumBasi >= BOLUM_MS) {
			String hata = bolumBaslat(mc, o, yeniDosya(true, false));
			if (hata != null) KczClient.LOG.warn("KCZ Tekrar: yeni bölüm açılamadı: {}", hata);
		}
	}

	/**
	 * Halkanın son X dakikasını kalıcı dosyaya yazar (arka planda). İlk bölüm tamamen, sonrakiler anlık
	 * görüntüleri atlanarak eklenir; izleyici "şu an - X dk"dan başlar.
	 */
	static Path halkayiKaydet(java.util.function.Consumer<Path> bitince) {
		Oturum o = halka;
		if (o == null) return null;
		List<Path> parcalar = new ArrayList<>();
		long simdi = simdi();
		long istenen = simdi - geriDakika() * 60_000L;
		TekrarDosyasi.Yazici acik;
		synchronized (o) {
			for (Object[] e : o.eskiler) parcalar.add((Path) e[0]);
			acik = o.bolum;
			if (acik == null) return null;
			parcalar.add(acik.yol);
		}
		Path hedef = yeniDosya(false, false);
		kapakIste(hedef, 0L);
		acik.esitle();
		TekrarDosyasi.arkaPlanda(() -> {
			try {
				birlestir(parcalar, hedef, istenen);
				if (bitince != null) bitince.accept(hedef);
			} catch (IOException e) {
				KczClient.LOG.warn("KCZ Tekrar: son dakikalar kaydedilemedi: {}", e.toString());
				if (bitince != null) bitince.accept(null);
			}
		});
		return hedef;
	}

	private static void birlestir(List<Path> parcalar, Path hedef, long istenen) throws IOException {
		TekrarDosyasi.Yazici y = new TekrarDosyasi.Yazici(hedef);
		// Yazıcı iş parçacığındayız: doğrudan yaz, kuyruk beklemeden
		boolean ilk = true;
		long ilkBaslangic = -1;
		for (Path p : parcalar) {
			TekrarDosyasi.Icerik ic;
			try {
				ic = TekrarDosyasi.oku(p);
			} catch (IOException e) {
				continue;
			}
			boolean anlikta = false, basta = true;
			for (Girdi g : ic.girdiler()) {
				if (!ilk) {
					// Sonraki bölümler: başlık (bilgi + ayar) ve anlık görüntü atlanır
					if (basta) {
						if (g.tur() == TekrarDosyasi.ANLIK_BASI) anlikta = true;
						if (g.tur() == TekrarDosyasi.ANLIK_SONU) {
							anlikta = false;
							basta = false;
						}
						continue;
					}
					if (g.tur() == TekrarDosyasi.BASLANGIC || g.tur() == TekrarDosyasi.BILGI) continue;
				} else if (g.tur() == TekrarDosyasi.BASLANGIC) {
					ilkBaslangic = g.zaman();
					// İzleyici istenen andan başlasın (bölüm daha önce başladıysa)
					g = new Girdi(TekrarDosyasi.BASLANGIC, Math.max(g.zaman(), istenen), g.veri());
				}
				if (!anlikta || ilk) y.ekle(g);
			}
			ilk = false;
		}
		y.bosalt(true);
		y.kapat(null);
		KczClient.LOG.info("KCZ Tekrar: son dakikalar kaydedildi {} (ilk bölüm {} ms)", hedef.getFileName(), ilkBaslangic);
	}

	/** Bağlantı koptu: elle kayıt kaydedilir (dosyası döner), halka silinir */
	static Path baglantiKoptu(Runnable elleBitti) {
		Path p = elle != null ? elleBitir(elleBitti) : null;
		halkaBitir();
		kendiDurum = null;
		return p;
	}

	/* ---------- Kapak: listedeki küçük resim (kaydın yanında aynı adla .png) ---------- */
	static final int KAPAK_G = 256, KAPAK_Y = 144;
	private static volatile Path kapakBekleyen;
	private static volatile long kapakZamani;

	static Path kapakYolu(Path kayit) {
		String ad = kayit.getFileName().toString();
		if (ad.endsWith(TekrarDosyasi.UZANTI)) ad = ad.substring(0, ad.length() - TekrarDosyasi.UZANTI.length());
		return kayit.resolveSibling(ad + ".png");
	}

	static void kapakIste(Path kayit, long gecikmeMs) {
		kapakZamani = System.currentTimeMillis() + gecikmeMs;
		kapakBekleyen = kayit;
	}

	/** Her tik: bekleyen kapak varsa ve ekranda menü yoksa ekran görüntüsünden küçük resim çıkarılır */
	static void kapakTik(Minecraft mc) {
		Path p = kapakBekleyen;
		if (p == null || System.currentTimeMillis() < kapakZamani) return;
		if (mc.level == null || mc.player == null) {
			kapakBekleyen = null;
			return;
		}
		if (mc.gui.screen() != null) return;
		kapakBekleyen = null;
		Path hedef = kapakYolu(p);
		try {
			Screenshot.takeScreenshot(Uyum.anaHedef(mc), img -> TekrarDosyasi.arkaPlanda(() -> kapakYaz(img, hedef)));
		} catch (Throwable t) {
			KczClient.LOG.warn("KCZ Tekrar: kapak alınamadı: {}", t.toString());
		}
	}

	/** Ekran görüntüsünü 16:9 kırpıp 256x144'e küçültür (alttaki eşya çubuğu dışarıda kalır) */
	private static void kapakYaz(NativeImage img, Path hedef) {
		try (img; NativeImage k = new NativeImage(KAPAK_G, KAPAK_Y, false)) {
			int w = img.getWidth(), h = (int) (img.getHeight() * 0.86f);
			int kw = w, kh = kw * 9 / 16;
			if (kh > h) {
				kh = h;
				kw = kh * 16 / 9;
			}
			int x0 = (w - kw) / 2, y0 = (h - kh) / 2;
			for (int y = 0; y < KAPAK_Y; y++) {
				int sy0 = y0 + y * kh / KAPAK_Y, sy1 = Math.max(sy0 + 1, y0 + (y + 1) * kh / KAPAK_Y);
				int ady = Math.max(1, (sy1 - sy0) / 3);
				for (int x = 0; x < KAPAK_G; x++) {
					int sx0 = x0 + x * kw / KAPAK_G, sx1 = Math.max(sx0 + 1, x0 + (x + 1) * kw / KAPAK_G);
					int adx = Math.max(1, (sx1 - sx0) / 3);
					long r = 0, gg = 0, b = 0;
					int n = 0;
					for (int sy = sy0; sy < sy1; sy += ady) {
						for (int sx = sx0; sx < sx1; sx += adx) {
							int c = img.getPixel(sx, sy);
							r += c >> 16 & 0xFF;
							gg += c >> 8 & 0xFF;
							b += c & 0xFF;
							n++;
						}
					}
					k.setPixel(x, y, 0xFF000000 | (int) (r / n) << 16 | (int) (gg / n) << 8 | (int) (b / n));
				}
			}
			Files.createDirectories(hedef.getParent());
			k.writeToFile(hedef);
		} catch (Throwable t) {
			KczClient.LOG.warn("KCZ Tekrar: kapak yazılamadı: {}", t.toString());
		}
	}

	/* ---------- Otomatik kayıtların disk sınırı ---------- */

	/** Otomatik kayıtlar sınırı aştıysa en eskileri silinir (arka planda; o an yazılan kayda dokunulmaz) */
	static void sinirTemizle() {
		Path k = klasor();
		if (!Files.isDirectory(k)) return;
		long sinir = Math.max(1, Tekrar.ayar().tekrarSinirGb) * 1024L * 1024L * 1024L;
		Path acik = elleYol();
		List<Path> l = new ArrayList<>();
		long toplam = 0;
		try (Stream<Path> s = Files.list(k)) {
			for (Path p : s.toList()) {
				String ad = p.getFileName().toString();
				if (!ad.startsWith(OTO_ONEK) || !ad.endsWith(TekrarDosyasi.UZANTI)) continue;
				try {
					toplam += Files.size(p);
				} catch (IOException ignored) {
					continue;
				}
				if (!p.equals(acik)) l.add(p);
			}
		} catch (IOException e) {
			return;
		}
		if (toplam <= sinir) return;
		l.sort(Comparator.comparingLong(p -> {
			try {
				return Files.getLastModifiedTime(p).toMillis();
			} catch (IOException e) {
				return 0L;
			}
		}));
		for (Path p : l) {
			if (toplam <= sinir) break;
			try {
				long b = Files.size(p);
				Files.deleteIfExists(p);
				Files.deleteIfExists(kapakYolu(p));
				Files.deleteIfExists(KameraYolu.dosyasi(p));
				toplam -= b;
				KczClient.LOG.info("KCZ Tekrar: sınır ({} GB) aşıldı, eski otomatik kayıt silindi: {}", Tekrar.ayar().tekrarSinirGb, p.getFileName());
			} catch (IOException ignored) {
			}
		}
	}

	/** Otomatik kayıtların diskte kapladığı toplam (bayt) */
	static long otomatikToplam() {
		Path k = klasor();
		if (!Files.isDirectory(k)) return 0;
		long t = 0;
		try (Stream<Path> s = Files.list(k)) {
			for (Path p : s.toList()) {
				String ad = p.getFileName().toString();
				if (ad.startsWith(OTO_ONEK) && ad.endsWith(TekrarDosyasi.UZANTI)) {
					try {
						t += Files.size(p);
					} catch (IOException ignored) {
					}
				}
			}
		} catch (IOException ignored) {
		}
		return t;
	}
}
