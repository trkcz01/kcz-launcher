package com.kcz.client.tekrar;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.kcz.client.KczClient;
import com.kcz.client.tekrar.mixin.BiyomErisim;
import com.kcz.client.tekrar.mixin.BossErisim;
import com.kcz.client.tekrar.mixin.DinleyiciErisim;
import com.kcz.client.tekrar.mixin.SaatErisim;
import com.kcz.client.tekrar.mixin.TabErisim;
import com.mojang.datafixers.util.Pair;

import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * O anki dünyayı paketlere çevirir: kayıt ortadan başlayınca izleyicinin dünyayı kurabilmesi için.
 * Ana iş parçacığında, paket kuyruğu boşaltılırken (tam o andaki durumla) çalışır.
 */
final class AnlikGoruntu {
	private AnlikGoruntu() {
	}

	static List<Packet<? super ClientGamePacketListener>> olustur(Minecraft mc) {
		List<Packet<? super ClientGamePacketListener>> l = new ArrayList<>();
		ClientPacketListener c = mc.getConnection();
		ClientLevel dunya = mc.level;
		LocalPlayer p = mc.player;
		if (c == null || dunya == null || p == null || mc.gameMode == null) return l;
		DinleyiciErisim de = (DinleyiciErisim) c;
		int yaricap = de.kcz$chunkYaricap();

		// 1) Giriş: dünya, boyut, oyun modu (izleyicide kamera seyirciye çevrilir)
		GameType onceki = mc.gameMode.getPreviousPlayerMode();
		CommonPlayerSpawnInfo dogus = TekrarSurum.dogus(dunya.dimensionTypeRegistration(), dunya.dimension(),
				((BiyomErisim) dunya.getBiomeManager()).kcz$tohum(), mc.gameMode.getPlayerMode(), onceki,
				dunya.isDebug(), dunya.getLevelData().getHorizonHeight(dunya) == dunya.getMinY(), p.getLastDeathLocation(), p.getPortalCooldown(), dunya.getSeaLevel());
		l.add(new ClientboundLoginPacket(p.getId(), dunya.getLevelData().isHardcore(), c.levels(), 0, yaricap, de.kcz$simulasyon(),
				p.isReducedDebugInfo(), true, p.getDoLimitedCrafting(), dogus, false, false));
		ChunkPos merkez = p.chunkPosition();
		l.add(new ClientboundSetChunkCacheRadiusPacket(yaricap));
		l.add(new ClientboundSetChunkCacheCenterPacket(merkez.x(), merkez.z()));

		// 2) Gün saati ve hava
		guvenli("saat", () -> {
			Map<Holder<WorldClock>, ClockNetworkState> saatler = new HashMap<>();
			for (var e : ((SaatErisim) (Object) c.clockManager()).kcz$saatler().entrySet()) {
				// İç sınıfın adı 26.2 ile 26.3'te farklı, alanları aynı
				Object s = e.getValue();
				saatler.put(e.getKey(), new ClockNetworkState(((Number) alan(s, "totalTicks")).longValue(), ((Number) alan(s, "partialTick")).floatValue(),
						((Number) alan(s, "rate")).floatValue()));
			}
			l.add(new ClientboundSetTimePacket(dunya.getGameTime(), saatler));
		});
		if (dunya.isRaining()) {
			l.add(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0f));
			l.add(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, dunya.getRainLevel(1f)));
			l.add(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, dunya.getThunderLevel(1f)));
		}
		guvenli("sinir", () -> l.add(new ClientboundInitializeBorderPacket(dunya.getWorldBorder())));

		// 3) Oyuncu listesi (skinler için; varlıklardan önce gelmeli)
		guvenli("oyuncular", () -> {
			Packet<? super ClientGamePacketListener> b = oyuncuBilgisi(c, c.getOnlinePlayers(), c.getListedOnlinePlayers());
			if (b != null) l.add(b);
		});

		// 4) Takımlar, skor tablosu, tab yazısı, boss çubukları
		guvenli("skor", () -> skorTablosu(dunya.getScoreboard(), l));
		guvenli("tab", () -> {
			TabErisim t = (TabErisim) mc.gui.hud.getTabList();
			if (t.kcz$ust() != null || t.kcz$alt() != null)
				l.add(new ClientboundTabListPacket(t.kcz$ust() == null ? Component.empty() : t.kcz$ust(), t.kcz$alt() == null ? Component.empty() : t.kcz$alt()));
		});
		guvenli("boss", () -> {
			for (var b : ((BossErisim) mc.gui.hud.getBossOverlay()).kcz$cubuklar().values()) l.add(ClientboundBossEventPacket.createAddPacket(b));
		});

		// 5) Chunk'lar (ışıkla birlikte)
		int r = yaricap + 1, sayi = 0;
		for (int x = merkez.x() - r; x <= merkez.x() + r; x++) {
			for (int z = merkez.z() - r; z <= merkez.z() + r; z++) {
				LevelChunk ch = dunya.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
				if (ch == null || ch.isEmpty()) continue;
				try {
					l.add(new ClientboundLevelChunkWithLightPacket(ch, dunya.getLightEngine(), null, null));
					sayi++;
				} catch (Throwable t) {
					KczClient.LOG.debug("Tekrar: chunk {} {} yazılamadı: {}", x, z, t.toString());
				}
			}
		}
		l.add(new ClientboundGameEventPacket(ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0f));

		// 6) Varlıklar (yaratıklar, eşyalar, diğer oyuncular, hologramlar) ve kendi karakterin
		List<Entity> binekler = new ArrayList<>();
		for (Entity e : dunya.entitiesForRendering()) {
			if (e == p) continue;
			guvenli("varlık", () -> varlik(e, l));
			if (!e.getPassengers().isEmpty()) binekler.add(e);
		}
		kendin(p, l);
		if (!p.getPassengers().isEmpty()) binekler.add(p);
		for (Entity b : binekler) guvenli("binek", () -> l.add(new ClientboundSetPassengersPacket(b)));
		// Kameranın başlayacağı yer: karakterin olduğu yer
		l.add(ClientboundPlayerPositionPacket.of(p.getId(), PositionMoveRotation.of(p), Set.of()));
		KczClient.LOG.info("KCZ Tekrar: anlık görüntü {} paket, {} chunk", l.size(), sayi);
		return l;
	}

	/** Kendi karakterin: izleyicide başka bir oyuncu gibi görünür (kamera ayrı) */
	static void kendin(LocalPlayer p, List<Packet<? super ClientGamePacketListener>> l) {
		l.add(new ClientboundAddEntityPacket(p.getId(), p.getUUID(), p.getX(), p.getY(), p.getZ(), p.getXRot(), p.getYRot(), p.getType(), 0,
				p.getDeltaMovement(), p.getYHeadRot()));
		var d = p.getEntityData().getNonDefaultValues();
		if (d != null && !d.isEmpty()) l.add(new ClientboundSetEntityDataPacket(p.getId(), d));
		Packet<? super ClientGamePacketListener> e = esyalar(p);
		if (e != null) l.add(e);
	}

	private static void varlik(Entity e, List<Packet<? super ClientGamePacketListener>> l) {
		int veri = 0;
		double x = e.getX(), y = e.getY(), z = e.getZ();
		if (e instanceof FallingBlockEntity f) veri = Block.getId(f.getBlockState());
		else if (e instanceof Projectile pr) veri = pr.getOwner() == null ? 0 : pr.getOwner().getId();
		if (e instanceof BlockAttachedEntity b) {
			x = b.getPos().getX();
			y = b.getPos().getY();
			z = b.getPos().getZ();
			if (e instanceof HangingEntity h) veri = h.getDirection().get3DDataValue();
		}
		l.add(new ClientboundAddEntityPacket(e.getId(), e.getUUID(), x, y, z, e.getXRot(), e.getYRot(), e.getType(), veri, e.getDeltaMovement(),
				e.getYHeadRot()));
		var d = e.getEntityData().getNonDefaultValues();
		if (d != null && !d.isEmpty()) l.add(new ClientboundSetEntityDataPacket(e.getId(), d));
		if (e instanceof LivingEntity le) {
			Packet<? super ClientGamePacketListener> es = esyalar(le);
			if (es != null) l.add(es);
		}
	}

	/** Eldeki eşyalar ve zırh (boşsa null) */
	static ClientboundSetEquipmentPacket esyalar(LivingEntity le) {
		List<Pair<EquipmentSlot, ItemStack>> s = new ArrayList<>();
		for (EquipmentSlot yuva : EquipmentSlot.values()) {
			ItemStack i = le.getItemBySlot(yuva);
			if (!i.isEmpty()) s.add(Pair.of(yuva, i.copy()));
		}
		return s.isEmpty() ? null : new ClientboundSetEquipmentPacket(le.getId(), s);
	}

	private static void skorTablosu(Scoreboard s, List<Packet<? super ClientGamePacketListener>> l) {
		for (PlayerTeam t : s.getPlayerTeams()) l.add(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(t, true));
		for (Objective o : s.getObjectives()) {
			l.add(new ClientboundSetObjectivePacket(o, ClientboundSetObjectivePacket.METHOD_ADD));
			for (PlayerScoreEntry e : s.listPlayerScores(o)) {
				l.add(new ClientboundSetScorePacket(e.owner(), o.getName(), e.value(), Optional.ofNullable(e.display()),
						Optional.ofNullable(e.numberFormatOverride())));
			}
		}
		for (DisplaySlot y : DisplaySlot.values()) {
			Objective o = s.getDisplayObjective(y);
			if (o != null) l.add(new ClientboundSetDisplayObjectivePacket(y, o));
		}
	}

	/**
	 * Oyuncu listesi paketi: oyunun kendi kurucusu sunucu oyuncusu istediği için paket verisi elle yazılıp
	 * oyunun çözücüsüyle okunur (ADD_PLAYER, oyun modu, listede mi, gecikme, görünen ad, sıra, şapka).
	 */
	static ClientboundPlayerInfoUpdatePacket oyuncuBilgisi(ClientPacketListener c, java.util.Collection<PlayerInfo> hepsi,
			java.util.Collection<PlayerInfo> listede) {
		if (hepsi.isEmpty()) return null;
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), c.registryAccess());
		try {
			EnumSet<ClientboundPlayerInfoUpdatePacket.Action> eylem = EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
					ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
					ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
					ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT);
			b.writeEnumSet(eylem, ClientboundPlayerInfoUpdatePacket.Action.class);
			b.writeVarInt(hepsi.size());
			for (PlayerInfo i : hepsi) {
				var profil = i.getProfile();
				b.writeUUID(profil.id());
				ByteBufCodecs.PLAYER_NAME.encode(b, profil.name());
				ByteBufCodecs.GAME_PROFILE_PROPERTIES.encode(b, profil.properties());
				GameType.STREAM_CODEC.encode(b, i.getGameMode());
				b.writeBoolean(listede.contains(i));
				b.writeVarInt(i.getLatency());
				b.writeNullable(i.getTabListDisplayName(), (o, v) -> ComponentSerialization.TRUSTED_STREAM_CODEC.encode((RegistryFriendlyByteBuf) o, v));
				b.writeVarInt(i.getTabListOrder());
				b.writeBoolean(i.showHat());
			}
			return ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(b);
		} finally {
			b.release();
		}
	}

	/** İzleyicideki kamera için oyuncu bilgisi: seyirci modunda, listede görünmez */
	static ClientboundPlayerInfoUpdatePacket kameraBilgisi(ClientPacketListener c, com.mojang.authlib.GameProfile profil) {
		RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), c.registryAccess());
		try {
			EnumSet<ClientboundPlayerInfoUpdatePacket.Action> eylem = EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
					ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED);
			b.writeEnumSet(eylem, ClientboundPlayerInfoUpdatePacket.Action.class);
			b.writeVarInt(1);
			b.writeUUID(profil.id());
			ByteBufCodecs.PLAYER_NAME.encode(b, profil.name());
			ByteBufCodecs.GAME_PROFILE_PROPERTIES.encode(b, profil.properties());
			GameType.STREAM_CODEC.encode(b, GameType.SPECTATOR);
			b.writeBoolean(false);
			return ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(b);
		} finally {
			b.release();
		}
	}

	private static void guvenli(String ad, Runnable r) {
		try {
			r.run();
		} catch (Throwable t) {
			KczClient.LOG.warn("KCZ Tekrar: anlık görüntüde {} atlandı: {}", ad, t.toString());
		}
	}

	/** Özel bir alanı adıyla oku (sürüme göre sınıfı değişen iç sınıflar için) */
	private static Object alan(Object o, String ad) {
		try {
			for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
				try {
					java.lang.reflect.Field f = c.getDeclaredField(ad);
					f.setAccessible(true);
					return f.get(o);
				} catch (NoSuchFieldException ignored) {
				}
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
		throw new IllegalStateException("alan yok: " + ad);
	}
}
