package com.kcz.client.tekrar;

import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kcz.client.KczClient;
import com.kcz.client.tekrar.TekrarDosyasi.Girdi;
import com.kcz.client.tekrar.mixin.CozucuErisim;
import com.mojang.authlib.GameProfile;

import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.UnconfiguredPipelineHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.ClientboundStoreCookiePacket;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.network.protocol.configuration.ClientboundCodeOfConductPacket;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.ServerLinks;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.GameType;

/**
 * Tekrarı izler: kayıttaki paketler sahte bir bağlantıdan oyuna, sunucudan geliyormuş gibi verilir.
 * Oyun kendini bir sunucuya bağlı sanır; sen seyirci modunda bir kamerasın ("ikinci kişi"), kaydı yapan
 * karakter başka bir oyuncu gibi görünür. Zamanı sen yönetirsin: durdur, hızlandır, ileri / geri sar.
 */
public final class Oynatici {
	/** Kameranın varlık numarası (sunucudaki numaralarla çakışmaz) */
	static final int KAMERA_ID = -2026;
	private static final String SUZGEC = "kcz_suzgec", COP = "kcz_cop";
	private static Oynatici aktif;

	public static Oynatici aktif() {
		return aktif;
	}

	/** Zaman çizelgesindeki işaret (ms, tür) */
	public record Olay(long zaman, String tur) {
	}

	final Path dosya;
	final TekrarDosyasi.Icerik icerik;
	private final List<Girdi> girdiler;
	/** İzlemenin başı ve sonu (kaydın zaman tabanında, ms) */
	public final long bas, son;
	public final List<Olay> olaylar = new ArrayList<>();
	public final JsonObject bilgi;

	private Connection baglanti;
	private EmbeddedChannel kanal;
	private int sira;
	/** Şu anki zaman (ms) */
	private long zaman;
	private boolean durdu;
	private float hiz = 1f;
	/** İleri sarma hedefi (-1: yok) */
	private long hedef = -1;
	/** Bu ana kadarki paketler hızlıca veriliyor (ses ve parçacık yok) */
	private boolean sariliyor;
	private long girdiZamani;
	private boolean oyunda, bitti, bozukCozucu, ilkKonum;
	private final GameProfile kamera = new GameProfile(UUID.randomUUID(), "Kamera");
	private int hatalar;
	/** Geri sarınca kamera eski yerinde kalsın: x, y, z, yRot, xRot */
	private double[] kameraGeri;
	private boolean tikDurumuGonderildi, sarildi;

	private Oynatici(Path dosya, TekrarDosyasi.Icerik icerik) {
		this.dosya = dosya;
		this.icerik = icerik;
		this.girdiler = icerik.girdiler();
		this.bas = icerik.baslangic();
		this.son = Math.max(icerik.son(), bas);
		this.bilgi = icerik.bilgi();
		for (Girdi g : girdiler) {
			if (g.tur() != TekrarDosyasi.OLAY || g.zaman() < bas) continue;
			try {
				JsonObject j = JsonParser.parseString(new String(g.veri(), StandardCharsets.UTF_8)).getAsJsonObject();
				olaylar.add(new Olay(g.zaman(), j.has("tur") ? j.get("tur").getAsString() : "isaret"));
			} catch (Exception ignored) {
			}
		}
	}

	/* ---------- Aç / kapat ---------- */

	/** Tekrarı aç (dünyadaysan önce çıkılır); hata varsa sebebini döndürür */
	public static String ac(Path p) {
		Minecraft mc = Minecraft.getInstance();
		if (aktif != null) return "Zaten bir tekrar açık";
		if (Kaydedici.kayitta()) return "Önce kaydı bitir";
		TekrarDosyasi.Icerik ic;
		try {
			ic = TekrarDosyasi.oku(p);
		} catch (Exception e) {
			return "Dosya okunamadı: " + e.getMessage();
		}
		if (ic.girdiler().isEmpty()) return "Kayıt boş";
		if (mc.level != null) {
			boolean yerel = mc.isLocalServer();
			mc.level.disconnect(Component.literal("KCZ Tekrar"));
			if (yerel) mc.disconnectWithSavingScreen();
			else mc.disconnectWithProgressScreen();
		}
		Oynatici o = new Oynatici(p, ic);
		mc.gui.setScreen(new GenericMessageScreen(Component.literal(Tekrar.t("Tekrar açılıyor…"))));
		aktif = o;
		try {
			o.kur();
		} catch (Throwable t) {
			aktif = null;
			KczClient.LOG.warn("KCZ Tekrar açılamadı", t);
			return "Açılamadı: " + t;
		}
		Kamera.sifirla();
		return null;
	}

	/** Sahte bağlantıyı kur: kanal (Netty, bellekte) + oyunun kendi ayar aşaması dinleyicisi */
	private void kur() {
		Minecraft mc = Minecraft.getInstance();
		// Tekrar bağlantısı "sunucu" sayılır: oyun ilk sunucu bildirimi (Sosyal Etkileşimler) göstermesin (dosyaya yazılmaz)
		mc.options.joinedFirstServer = true;
		Connection c = new Connection(PacketFlow.CLIENTBOUND);
		baglanti = c;
		kanal = new EmbeddedChannel(new ChannelInitializer<Channel>() {
			@Override
			protected void initChannel(Channel ch) {
				ChannelPipeline p = ch.pipeline();
				p.addLast("inbound_config", new UnconfiguredPipelineHandler.Inbound());
				p.addLast("outbound_config", new UnconfiguredPipelineHandler.Outbound());
				p.addLast(SUZGEC, new Suzgec());
				c.configurePacketHandler(p);
				// Oyunun gönderdikleri (hareket, cevaplar) hiçbir yere gitmez
				p.addLast(COP, new Cop());
			}
		});
		CommonListenerCookie cerez = new CommonListenerCookie(new LevelLoadTracker(), kamera,
				mc.getTelemetryManager().createWorldSessionManager(false, null, null, UUID.randomUUID()),
				ClientRegistryLayer.createRegistryAccess().compositeAccess(), FeatureFlags.DEFAULT_FLAGS, null, null, null, new HashMap<>(), null,
				Map.of(), ServerLinks.EMPTY, new HashMap<>(), false);
		c.setupInboundProtocol(ConfigurationProtocols.CLIENTBOUND, new ClientConfigurationPacketListenerImpl(mc, c, cerez));
		c.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
	}

	/** Bu bağlantı tekrarın mı (kayıt ve diğer olaylar onu görmezden gelir) */
	public static boolean tekrarBaglantisi(Connection c) {
		Oynatici o = aktif;
		return o != null && c != null && o.baglanti == c;
	}

	/** Tekrardan çık */
	public void kapat(Screen sonra) {
		if (aktif == this) aktif = null;
		Kamera.sifirla();
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null || mc.getConnection() != null) mc.disconnect(sonra, false);
		else mc.gui.setScreen(sonra);
		sokKanal();
	}

	private void sokKanal() {
		try {
			if (kanal != null) {
				kanal.close();
				kanal.finishAndReleaseAll();
			}
		} catch (Throwable ignored) {
		}
	}

	/* ---------- Kanal parçaları ---------- */

	/** Çözülen her paket buradan geçer: kameraya dokunanlar ayıklanır, kalanı oyuna verilir */
	private final class Suzgec extends ChannelInboundHandlerAdapter {
		@Override
		public void channelRead(ChannelHandlerContext ctx, Object msg) {
			if (!(msg instanceof Packet<?> p)) {
				ReferenceCountUtil.release(msg);
				return;
			}
			PacketListener l = baglanti.getPacketListener();
			if (l == null) return;
			try {
				isle(p, l);
			} catch (Throwable t) {
				if (++hatalar <= 20) KczClient.LOG.warn("KCZ Tekrar: {} işlenemedi: {}", p.getClass().getSimpleName(), t.toString());
			}
		}

		@Override
		public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
			// Çözülemeyen paket: atlanır, çözücü temizlenir (bağlantı kopmaz)
			bozukCozucu = true;
			if (++hatalar <= 20) KczClient.LOG.warn("KCZ Tekrar: paket çözülemedi: {}", cause.toString());
		}
	}

	private static final class Cop extends ChannelOutboundHandlerAdapter {
		@Override
		public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
			if (msg instanceof Packet<?>) {
				promise.trySuccess();
				return;
			}
			ctx.write(msg, promise);
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static void ver(Packet p, PacketListener l) {
		p.handle(l);
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static ChannelHandler yeniCozucu(ProtocolInfo info) {
		return new PacketDecoder(info);
	}

	private void cozucuyuTemizle() {
		bozukCozucu = false;
		try {
			ChannelHandler h = kanal.pipeline().get("decoder");
			if (h instanceof PacketDecoder<?> pd) kanal.pipeline().replace("decoder", "decoder", yeniCozucu(((CozucuErisim) (Object) pd).kcz$protokol()));
		} catch (Throwable t) {
			KczClient.LOG.warn("KCZ Tekrar: çözücü yenilenemedi: {}", t.toString());
		}
	}

	/* ---------- Paket süzgeci ---------- */

	private void isle(Packet<?> p, PacketListener l) {
		// Kamerayı oyuncu gibi etkileyecek ya da bir şey soracak paketler: hiç verilmez
		if (atla(p)) return;
		Minecraft mc = Minecraft.getInstance();
		if (p instanceof ClientboundLoginPacket g) {
			ilkKonum = true;
			tikDurumuGonderildi = false;
			ver(new ClientboundLoginPacket(KAMERA_ID, g.hardcore(), g.levels(), g.maxPlayers(), g.chunkRadius(), g.simulationDistance(), false, false,
					g.doLimitedCrafting(), seyirci(g.commonPlayerSpawnInfo()), false, false), l);
			if (l instanceof ClientPacketListener c) {
				// Kamera da bir "oyuncu": seyirci modunda, listede görünmez
				ver(AnlikGoruntu.kameraBilgisi(c, kamera), c);
				tikDurumu();
			}
			return;
		}
		if (p instanceof ClientboundRespawnPacket r) {
			ilkKonum = true;
			ver(new ClientboundRespawnPacket(seyirci(r.commonPlayerSpawnInfo()), r.dataToKeep()), l);
			return;
		}
		if (p instanceof ClientboundPlayerPositionPacket) {
			// Sadece girişte / boyut değişince: kamera karakterin yanında başlar. Sonrası karakterin ışınlanmasıdır.
			if (!ilkKonum) return;
			ilkKonum = false;
			if (kameraGeri != null) return;
		}
		if (p instanceof ClientboundExplodePacket x) {
			if (sariliyor) return;
			// Patlamanın itmesi kayıttaki karaktere aitti, kameraya değil
			ClientboundExplodePacket itmesiz = TekrarSurum.itmesiz(x);
			if (itmesiz != null) {
				ver(itmesiz, l);
				return;
			}
		}
		if (p instanceof ClientboundPlayerChatPacket s) {
			// İmza doğrulaması olmadan göster (kayıtta oyuncuların sohbet oturumu yok)
			if (sariliyor && girdiZamani < hedefVeyaBas() - 10_000) return;
			Component icerik = TekrarSurum.sohbetIcerik(s);
			mc.gui.hud.getChat().addClientSystemMessage(s.chatType().decorate(icerik));
			return;
		}
		if (p instanceof ClientboundSystemChatPacket || p instanceof ClientboundDisguisedChatPacket) {
			if (sariliyor && girdiZamani < hedefVeyaBas() - 10_000) return;
		}
		if (p instanceof ClientboundResourcePackPushPacket r) {
			// Sunucunun doku paketi sormadan uygulanır (daha önce indirildiyse önbellekten)
			try {
				URL url = new URI(r.url()).toURL();
				mc.getDownloadedPackSource().pushPack(r.id(), url, r.hash());
			} catch (Exception e) {
				KczClient.LOG.debug("KCZ Tekrar: doku paketi atlandı: {}", e.toString());
			}
			return;
		}
		ver(p, l);
	}

	private long hedefVeyaBas() {
		return hedef >= 0 ? hedef : bas;
	}

	private boolean atla(Packet<?> p) {
		if (p instanceof ClientboundSetHealthPacket || p instanceof ClientboundSetExperiencePacket || p instanceof ClientboundPlayerAbilitiesPacket
				|| p instanceof ClientboundSetHeldSlotPacket || p instanceof ClientboundContainerClosePacket
				|| p instanceof ClientboundContainerSetContentPacket || p instanceof ClientboundContainerSetDataPacket
				|| p instanceof ClientboundContainerSetSlotPacket || p instanceof ClientboundOpenScreenPacket || p instanceof ClientboundOpenBookPacket
				|| p instanceof ClientboundOpenSignEditorPacket || p instanceof ClientboundMountScreenOpenPacket || p instanceof ClientboundMerchantOffersPacket
				|| p instanceof ClientboundSetCursorItemPacket || p instanceof ClientboundSetPlayerInventoryPacket
				|| p instanceof ClientboundPlaceGhostRecipePacket || p instanceof ClientboundRecipeBookAddPacket
				|| p instanceof ClientboundRecipeBookRemovePacket || p instanceof ClientboundRecipeBookSettingsPacket
				|| p instanceof ClientboundCooldownPacket || p instanceof ClientboundAwardStatsPacket || p instanceof ClientboundUpdateAdvancementsPacket
				|| p instanceof ClientboundSelectAdvancementsTabPacket || p instanceof ClientboundSetCameraPacket
				|| p instanceof ClientboundPlayerLookAtPacket || p instanceof ClientboundPlayerCombatEndPacket
				|| p instanceof ClientboundPlayerCombatEnterPacket || p instanceof ClientboundPlayerCombatKillPacket
				|| p instanceof ClientboundPlayerRotationPacket || p instanceof ClientboundMoveVehiclePacket || p instanceof ClientboundTickingStatePacket
				|| p instanceof ClientboundTickingStepPacket || p instanceof ClientboundCommandSuggestionsPacket
				|| p instanceof ClientboundLowDiskSpaceWarningPacket || p instanceof ClientboundTagQueryPacket || p instanceof ClientboundBlockChangedAckPacket
				|| p instanceof ClientboundDebugSamplePacket)
			return true;
		// Ortak (ayar ve oyun aşaması)
		if (p instanceof ClientboundDisconnectPacket || p instanceof ClientboundKeepAlivePacket || p instanceof ClientboundPingPacket
				|| p instanceof ClientboundCustomPayloadPacket || p instanceof ClientboundShowDialogPacket || p instanceof ClientboundClearDialogPacket
				|| p instanceof ClientboundTransferPacket || p instanceof ClientboundCookieRequestPacket || p instanceof ClientboundStoreCookiePacket
				|| p instanceof ClientboundCodeOfConductPacket || TekrarSurum.surumeOzelAt(p))
			return true;
		if (p instanceof ClientboundGameEventPacket e) {
			ClientboundGameEventPacket.Type t = e.getEvent();
			return t == ClientboundGameEventPacket.CHANGE_GAME_MODE || t == ClientboundGameEventPacket.WIN_GAME
					|| t == ClientboundGameEventPacket.DEMO_EVENT || t == ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT
					|| t == ClientboundGameEventPacket.IMMEDIATE_RESPAWN || t == ClientboundGameEventPacket.LIMITED_CRAFTING
					|| t == ClientboundGameEventPacket.NO_RESPAWN_BLOCK_AVAILABLE || t == ClientboundGameEventPacket.PUFFER_FISH_STING
					|| t == ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND;
		}
		if (sariliyor) {
			// Hızlı sararken ses ve parçacık yok
			return p instanceof ClientboundSoundPacket || p instanceof ClientboundSoundEntityPacket || p instanceof ClientboundLevelParticlesPacket
					|| p instanceof ClientboundLevelEventPacket || p instanceof ClientboundSetTitleTextPacket
					|| p instanceof ClientboundSetSubtitleTextPacket || p instanceof ClientboundSetActionBarTextPacket;
		}
		return false;
	}

	private static CommonPlayerSpawnInfo seyirci(CommonPlayerSpawnInfo s) {
		return TekrarSurum.dogus(s.dimensionType(), s.dimension(), s.seed(), GameType.SPECTATOR, GameType.SPECTATOR, s.isDebug(), s.isFlat(), Optional.empty(), 0,
				s.seaLevel());
	}

	/** Durdurma ve ağır çekim oyunun kendi "tick" hızıyla: kamera her zaman serbest kalır */
	private void tikDurumu() {
		ClientPacketListener c = Minecraft.getInstance().getConnection();
		if (c == null || Minecraft.getInstance().level == null) return;
		float oran = hiz < 1f ? 20f * hiz : 20f;
		ver(new ClientboundTickingStatePacket(oran, (durdu || bitti) && hedef < 0), c);
		tikDurumuGonderildi = true;
	}

	/* ---------- Zaman ---------- */

	public long zaman() {
		return zaman;
	}

	public long sure() {
		return son - bas;
	}

	/** Baştan bu yana geçen (ms) */
	public long gecen() {
		return Math.max(0, Math.min(sure(), zaman - bas));
	}

	/**
	 * Kare başına zaman (ms, baştan): dünyadaki varlıklar son iki tik arasında çizildiği için kamera yolu da
	 * aynı aralıkta (bir önceki tik + kısmi) hesaplanır, böylece kamera ile varlıklar birlikte akar.
	 */
	public double kareGecen(float kismi) {
		if (durdu() || yukleniyor()) return gecen();
		long adim = hiz <= 1f ? 50L : (long) (50L * hiz);
		return Math.max(0, Math.min(sure(), gecen() - adim + kismi * (double) adim));
	}

	public boolean durdu() {
		return durdu || bitti;
	}

	public boolean bitti() {
		return bitti;
	}

	public float hiz() {
		return hiz;
	}

	public boolean yukleniyor() {
		return !oyunda || hedef >= 0;
	}

	/** Sarma ilerlemesi (0-1) */
	public float sarmaIlerleme() {
		long h = !oyunda ? (hedef >= 0 ? hedef : bas) : hedef;
		if (h < 0) return 1f;
		long ilk = girdiler.isEmpty() ? 0 : girdiler.get(0).zaman();
		long simdi = sira < girdiler.size() ? girdiler.get(sira).zaman() : h;
		return h <= ilk ? 1f : Math.max(0f, Math.min(1f, (simdi - ilk) / (float) (h - ilk)));
	}

	public void durdurDevam() {
		if (bitti) {
			// Sona geldiyse baştan (geri sarma yeni oynatıcıya "durdu"yu taşır: önce aç)
			durdu = false;
			git(0);
			return;
		}
		durdu = !durdu;
		tikDurumu();
	}

	public void durdur(boolean d) {
		if (durdu != d) {
			durdu = d;
			tikDurumu();
		}
	}

	static final float[] HIZLAR = { 0.25f, 0.5f, 1f, 2f, 4f, 8f };

	public void hizDegistir(int yon) {
		int i = 2;
		for (int k = 0; k < HIZLAR.length; k++) if (Math.abs(HIZLAR[k] - hiz) < 0.01f) i = k;
		hiz = HIZLAR[Math.max(0, Math.min(HIZLAR.length - 1, i + yon))];
		tikDurumu();
	}

	public void hizAyarla(float h) {
		hiz = h;
		tikDurumu();
	}

	/** Baştan şu kadar ms sonrasına git (ileri: hızlı sarma, geri: baştan kurup sarma) */
	public void git(long gecenMs) {
		long t = bas + Math.max(0, Math.min(sure(), gecenMs));
		if (!oyunda) return;
		bitti = false;
		if (t >= zaman) {
			hedef = t;
			return;
		}
		geriSar(t);
	}

	public void sar(long ms) {
		git(gecen() + ms);
	}

	/** Geri sarma: bağlantı baştan kurulur, hedefe kadar hızla sarılır; kamera yerinde kalır */
	private void geriSar(long t) {
		Minecraft mc = Minecraft.getInstance();
		Oynatici y = new Oynatici(dosya, icerik);
		y.hedef = t;
		y.hiz = hiz;
		y.durdu = durdu;
		if (mc.player != null) y.kameraGeri = new double[] { mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot() };
		Kamera.yenidenKurulacak();
		aktif = null;
		mc.disconnect(new GenericMessageScreen(Component.literal(Tekrar.t("Geri sarılıyor…"))), true);
		sokKanal();
		aktif = y;
		try {
			y.kur();
		} catch (Throwable e) {
			aktif = null;
			KczClient.LOG.warn("KCZ Tekrar: geri sarılamadı", e);
		}
	}

	/* ---------- Her tik ---------- */

	static void tik(Minecraft mc) {
		Oynatici o = aktif;
		if (o != null) o.tik0(mc);
	}

	private void tik0(Minecraft mc) {
		if (kanal == null) return;
		kanal.runPendingTasks();
		// Ayar aşamasında (dünya yokken) bağlantıyı biz tikleriz; sunucu değişimi ekranı kendisi tikler
		if (mc.level == null && baglanti.isConnected() && !(mc.gui.screen() instanceof ServerReconfigScreen)) baglanti.tick();
		if (!baglanti.isConnected()) {
			KczClient.LOG.warn("KCZ Tekrar: bağlantı kapandı");
			kapat(new TekrarlarEkrani(null));
			return;
		}
		if (bozukCozucu) cozucuyuTemizle();
		int n = girdiler.size();
		if (!oyunda || hedef >= 0) {
			// Hızlı sarma: her tikte bir süre (yükleme ekranındayken daha uzun)
			long butceMs = mc.level == null || mc.gui.screen() != null ? 120 : 45;
			long t0 = System.nanoTime();
			long son0 = !oyunda ? (hedef >= 0 ? Math.max(hedef, bas) : bas) : hedef;
			sariliyor = true;
			try {
				while (sira < n && girdiler.get(sira).zaman() <= son0) {
					besle(girdiler.get(sira++));
					if (bozukCozucu) cozucuyuTemizle();
					if ((System.nanoTime() - t0) / 1_000_000L > butceMs) return;
				}
			} finally {
				sariliyor = false;
			}
			if (mc.level == null || mc.player == null) return;
			zaman = son0;
			hedef = -1;
			oyunda = true;
			tikDurumu();
			boolean ilk = kameraGeri == null && !sarildi;
			if (kameraGeri != null && mc.player != null) {
				mc.player.snapTo(kameraGeri[0], kameraGeri[1], kameraGeri[2], (float) kameraGeri[3], (float) kameraGeri[4]);
				mc.player.setOldPosAndRot();
				kameraGeri = null;
			}
			sarildi = true;
			Kamera.kurulduktan(mc, ilk);
			return;
		}
		// Yükleme ekranı açıkken zaman ilerlemez
		if (mc.gui.screen() instanceof LevelLoadingScreen) return;
		if (durdu || bitti) return;
		long adim = hiz <= 1f ? 50L : (long) (50L * hiz);
		zaman = Math.min(son, zaman + adim);
		while (sira < n && girdiler.get(sira).zaman() <= zaman) {
			besle(girdiler.get(sira++));
			if (bozukCozucu) cozucuyuTemizle();
		}
		if (zaman >= son && sira >= n) {
			bitti = true;
			tikDurumu();
		}
	}

	private void besle(Girdi g) {
		if (g.tur() != TekrarDosyasi.AYAR && g.tur() != TekrarDosyasi.OYUN) return;
		girdiZamani = g.zaman();
		try {
			kanal.writeInbound(Unpooled.wrappedBuffer(g.veri()));
		} catch (Throwable t) {
			bozukCozucu = true;
			if (++hatalar <= 20) KczClient.LOG.warn("KCZ Tekrar: girdi verilemedi: {}", t.toString());
		}
	}

	/** Kayıttaki karakterin varlık numarası (ilk anlık görüntüdeki giriş paketinden) */
	public String kaydedenAdi() {
		return bilgi.has("oyuncu") ? bilgi.get("oyuncu").getAsString() : "";
	}
}
