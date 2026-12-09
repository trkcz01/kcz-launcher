package com.kcz.client.tekrar;

import java.nio.file.Path;
import java.util.Optional;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/** 3D tekrarın Minecraft 26.2'ye özel parçaları (26.3'te aynı adlı sınıf src/mc26.3'te) */
final class TekrarSurum {
	private TekrarSurum() {
	}

	static CommonPlayerSpawnInfo dogus(Holder<DimensionType> tur, ResourceKey<Level> boyut, long tohum, GameType mod, GameType onceki, boolean debug,
			boolean duz, Optional<GlobalPos> olum, int portal, int deniz) {
		return new CommonPlayerSpawnInfo(tur, boyut, tohum, mod, onceki, debug, duz, olum, portal, deniz);
	}

	/** Patlamanın itmesi kayıttaki karaktere aitti: itmesiz kopya (itme yoksa null) */
	static ClientboundExplodePacket itmesiz(ClientboundExplodePacket x) {
		if (x.playerKnockback().isEmpty()) return null;
		return new ClientboundExplodePacket(x.center(), x.radius(), x.blockCount(), Optional.empty(), x.explosionParticle(), x.explosionSound(),
				x.blockParticles());
	}

	static Component sohbetIcerik(ClientboundPlayerChatPacket s) {
		Component c = s.unsignedContent();
		return c != null ? c : Component.literal(s.body().content());
	}

	/** İzleyicide hiç işlenmeyecek, sadece bu sürümde olan paketler */
	static boolean surumeOzelAt(Packet<?> p) {
		return false;
	}

	static boolean shift() {
		var w = Minecraft.getInstance().getWindow();
		return InputConstants.isKeyDown(w, InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(w, InputConstants.KEY_RSHIFT);
	}

	static boolean alt() {
		var w = Minecraft.getInstance().getWindow();
		return InputConstants.isKeyDown(w, InputConstants.KEY_LALT) || InputConstants.isKeyDown(w, InputConstants.KEY_RALT);
	}

	static void klasorAc(Path p) {
		Util.getPlatform().openPath(p);
	}

	/** 26.2'de kol sallama: sallanıyor mu + sallama süresi; süre geri dönünce yeni sallama */
	private record Sallama(boolean var, int sure, InteractionHand el) {
	}

	static Object sallama(LivingEntity p) {
		return new Sallama(p.swinging, p.swingTime, p.swingingArm);
	}

	static Packet<? super ClientGamePacketListener> sallamaPaketi(LivingEntity p, Object onceki, Object simdi) {
		if (!(simdi instanceof Sallama s) || !s.var()) return null;
		Sallama o = onceki instanceof Sallama x ? x : null;
		if (o != null && o.var() && s.sure() >= o.sure()) return null;
		return new ClientboundAnimatePacket(p, s.el() == InteractionHand.OFF_HAND ? ClientboundAnimatePacket.SWING_OFF_HAND : ClientboundAnimatePacket.SWING_MAIN_HAND);
	}
}
