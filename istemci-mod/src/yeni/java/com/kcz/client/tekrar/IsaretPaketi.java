package com.kcz.client.tekrar;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.Identifier;

/**
 * Ağdan gelmez: kayıt başlarken Netty'de ana iş parçacığının paket kuyruğuna konur. Kuyrukta sırası
 * gelince (önceki bütün paketler işlenmiş, sonrakiler henüz değil) anlık görüntü yazılır.
 */
final class IsaretPaketi implements Packet<ClientGamePacketListener> {
	private static final PacketType<IsaretPaketi> TUR = new PacketType<>(PacketFlow.CLIENTBOUND,
			Identifier.fromNamespaceAndPath("kcz-client", "tekrar_isaret"));
	private final Kaydedici.Oturum oturum;

	IsaretPaketi(Kaydedici.Oturum oturum) {
		this.oturum = oturum;
	}

	@Override
	public PacketType<IsaretPaketi> type() {
		return TUR;
	}

	@Override
	public void handle(ClientGamePacketListener listener) {
		// Hata oyuna gitmesin (oyun paket hatasında sunucudan çıkarır): kayıt atlanır, oyun sürer
		try {
			Kaydedici.isaretGeldi(oturum);
		} catch (Throwable t) {
			com.kcz.client.KczClient.LOG.warn("KCZ Tekrar: anlık görüntü alınamadı", t);
		}
	}
}
