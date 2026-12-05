package com.kcz.client.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;

/** Oyun içinde hesap değiştirme: Minecraft'ın hesaba bağlı (final) alanları. 1.21.1 katmanı. */
@Mixin(Minecraft.class)
public interface MinecraftHesapErisim {
	@Mutable
	@Accessor("user")
	void kcz$kullaniciYaz(User u);

	@Mutable
	@Accessor("userApiService")
	void kcz$kullaniciApiYaz(UserApiService s);

	@Mutable
	@Accessor("userPropertiesFuture")
	void kcz$ozelliklerYaz(CompletableFuture<UserApiService.UserProperties> f);

	@Mutable
	@Accessor("profileFuture")
	void kcz$profilYaz(CompletableFuture<?> f);

	@Mutable
	@Accessor("playerSocialManager")
	void kcz$sosyalYaz(PlayerSocialManager m);

	@Mutable
	@Accessor("telemetryManager")
	void kcz$telemetriYaz(ClientTelemetryManager t);

	@Mutable
	@Accessor("profileKeyPairManager")
	void kcz$anahtarlarYaz(ProfileKeyPairManager p);

	@Accessor("reportingContext")
	void kcz$raporlamaYaz(ReportingContext r);

	@Accessor("authenticationService")
	YggdrasilAuthenticationService kcz$kimlikServisi();

	@Accessor("minecraftSessionService")
	MinecraftSessionService kcz$oturumServisi();
}
