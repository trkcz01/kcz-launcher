package com.kcz.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.kcz.client.surum.Uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

/** Petler ara sıra hayvan sesi çıkarır (oyunun kendi sesleri; sadece bu bilgisayarda). Kahramanlarda yok. */
public final class PetSesleri {
	private PetSesleri() {
	}

	private static final Random R = new Random();
	private static final Map<Integer, Long> sonSes = new HashMap<>();

	private static String ses(String pet) {
		return switch (pet) {
			case "pamuk" -> "minecraft:entity.cat.ambient|minecraft:entity.cat.purreow";
			case "karabas" -> "minecraft:entity.wolf.ambient|minecraft:entity.wolf.pant";
			case "tavsan", "sincap" -> "minecraft:entity.rabbit.ambient";
			case "marti", "muhabbet", "papagan", "baykus", "penguen" -> "minecraft:entity.parrot.ambient";
			case "panda" -> "minecraft:entity.panda.ambient";
			case "tilkicik" -> "minecraft:entity.fox.ambient";
			case "kaplumbaga" -> "minecraft:entity.turtle.ambient_land";
			case "komur", "kor2" -> "minecraft:entity.blaze.ambient";
			case "tik", "celik" -> "minecraft:block.note_block.bit";
			case "boncuk" -> "minecraft:block.amethyst_block.chime";
			default -> null;
		};
	}

	private static float perde(String pet) {
		return switch (pet) {
			case "marti" -> 0.8f;
			case "muhabbet", "sincap" -> 1.5f;
			case "baykus" -> 0.6f;
			case "penguen" -> 0.75f;
			case "komur", "kor2" -> 1.7f;
			case "tik", "celik" -> 1.6f;
			default -> 0.95f + R.nextFloat() * 0.15f;
		};
	}

	/** Her pet 30-80 saniyede bir */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.isPaused() || !Ayar.get().petSes) return;
		long simdi = System.currentTimeMillis();
		for (AbstractClientPlayer o : Petler.yakindakiler()) {
			Dolap d = Petler.dolapAl(o);
			if (d == null || d.pet() == null || d.pet().isEmpty()) continue;
			long son = sonSes.computeIfAbsent(o.getId(), k -> simdi - R.nextInt(20000));
			if (simdi - son < 30000 + (o.getId() * 7919L & 0xFFFF) % 50000) continue;
			sonSes.put(o.getId(), simdi);
			String s = ses(d.pet());
			double[] p = Petler.sesYeri.get(o.getId());
			if (s != null && p != null) Uyum.sesCal(s, p[0], p[1], p[2], o == mc.player ? 0.35f : 0.2f, perde(d.pet()));
		}
	}
}
