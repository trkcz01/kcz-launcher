package com.kcz.client.tekrar;

import java.nio.file.Path;
import java.util.Optional;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/** 3D tekrarın Minecraft 26.3'e özel parçaları (26.2'de aynı adlı sınıf src/mc26.2'de) */
final class TekrarSurum {
	private TekrarSurum() {
	}

	static CommonPlayerSpawnInfo dogus(Holder<DimensionType> tur, ResourceKey<Level> boyut, long tohum, GameType mod, GameType onceki, boolean debug,
			boolean duz, Optional<GlobalPos> olum, int portal, int deniz) {
		return new CommonPlayerSpawnInfo(tur, boyut, tohum, mod, Optional.ofNullable(onceki), debug, duz, olum, portal, deniz);
	}

	/** Patlamanın itmesi kayıttaki karaktere aitti: itmesiz kopya (itme yoksa null) */
	static ClientboundExplodePacket itmesiz(ClientboundExplodePacket x) {
		if (x.playerKnockback().isEmpty()) return null;
		return new ClientboundExplodePacket(x.center(), x.radius(), x.blockCount(), Optional.empty(), x.explosionParticle(), x.explosionSound(),
				x.blockParticles(), x.playSound());
	}

	static Component sohbetIcerik(ClientboundPlayerChatPacket s) {
		return s.unsignedContent().orElse(Component.literal(s.body().content()));
	}

	/** İzleyicide hiç işlenmeyecek, sadece bu sürümde olan paketler */
	static boolean surumeOzelAt(Packet<?> p) {
		return p instanceof ClientboundPostEffectsPacket;
	}

	static boolean shift() {
		return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT) || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
	}

	static boolean alt() {
		return InputConstants.isKeyDown(InputConstants.KEY_LALT) || InputConstants.isKeyDown(InputConstants.KEY_RALT);
	}

	static void klasorAc(Path p) {
		Blaze3D.openPath(p);
	}

	/** Kol sallama durumu (her tik karşılaştırılır) */
	static Object sallama(LivingEntity p) {
		return p.getCurrentSwing();
	}

	/** Yeni bir kol sallama başladıysa izleyiciye giden paket, yoksa null */
	static Packet<? super ClientGamePacketListener> sallamaPaketi(LivingEntity p, Object onceki, Object simdi) {
		if (simdi instanceof LivingEntity.SwingDescription s && simdi != onceki) return new ClientboundSwingAnimationPacket(p, s.hand(), s.animation());
		return null;
	}
}
