package com.kcz.client.mixin;

import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.google.common.hash.HashCode;

/** Tek bir sunucu paketinin bilgisi (oyunda gizli iç sınıf). */
@Mixin(targets = "net.minecraft.client.resources.server.ServerPackManager$ServerPackData")
public interface PaketVerisiErisim {
	@Accessor("id")
	UUID kcz$kimlik();

	/** Sunucunun bildirdiği SHA-1; bildirmediyse null */
	@Accessor("hash")
	HashCode kcz$sha1();

	/** Oyuncu (ya da sunucu ayarı) paketi kabul etti mi */
	@Accessor("promptAccepted")
	boolean kcz$kabul();

	/** Sunucu kaldırdı / yenisiyle değiştirdi / indirilemedi */
	@Invoker("isRemoved")
	boolean kcz$kaldirildi();
}
