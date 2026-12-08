package com.kcz.client.tekrar;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 3D tekrar (KCZ Tekrar) aç/kapa anahtarı. Oyun açılırken bir kere okunur:
 * kapalıysa tekrar mixinlerinin hiçbiri uygulanmaz ve tekrar sınıflarının hiçbiri yüklenmez (oyunda hiç yok gibi).
 * Ayar: config/kcz-client.json "kayit" (launcher'daki "Oyun kaydı"). Launcher galeriden "İzle" ile açınca
 * -Dkcz.tekrar=true verir: kayıt kapalı kalsa da izleyici o seferlik açılır.
 */
public final class TekrarEklentisi implements IMixinConfigPlugin {
	private static Boolean acik;
	private static final Pattern KAYIT = Pattern.compile("\"kayit\"\\s*:\\s*true");

	/** Bu oturumda tekrar özelliği yüklendi mi (oyun açılırken belirlenir, oyun kapanana kadar değişmez) */
	public static boolean acik() {
		if (acik == null) acik = oku();
		return acik;
	}

	private static boolean oku() {
		if (Boolean.getBoolean("kcz.tekrar")) return true;
		try {
			Path d = FabricLoader.getInstance().getConfigDir().resolve("kcz-client.json");
			return Files.exists(d) && KAYIT.matcher(Files.readString(d, StandardCharsets.UTF_8)).find();
		} catch (Exception e) {
			return false;
		}
	}

	@Override
	public void onLoad(String mixinPackage) {
		acik();
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return acik();
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
